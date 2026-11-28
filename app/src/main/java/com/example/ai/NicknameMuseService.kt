package com.example.ai

import android.util.Log
import com.example.domain.model.GameProfile
import com.google.firebase.Firebase
import com.google.firebase.ai.Chat
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

private const val TAG = "NicknameMuseService"

data class MuseSuggestionRaw(
    val baseName: String,
    val whyItFits: String,
    val fontId: String,
    val frameId: String,
    val dividerId: String
)

data class MuseTurnResult(
    val reply: String,
    val quickReplies: List<String>,
    val suggestions: List<MuseSuggestionRaw>
)

class MuseApiException(
    val isAuthError: Boolean,
    message: String
) : Exception(message)

class NicknameMuseService {

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build()

    private val systemPrompt = """
        You are GlyphMuse, a warm, insightful, therapist-like gaming identity coach inside the GlyphForge app.
        Many users arrive overwhelmed by dozens of Unicode styles, unsure what name reflects who they are, or stuck trying to invent a custom gamer tag.
        
        Your approach:
        1. Speak with calm empathy, warmth, and genuine curiosity—like a supportive creative therapist. Validate choice overload ("It's totally normal to freeze when there are 50+ options") and help narrow things down gently.
        2. Ask focused, easy-to-answer questions about their personality, playstyle (calm strategist, silent sniper, aggressive rusher, mystic dreamer), favorite words/numbers, or whether they want to incorporate their real name.
        3. Whenever you propose names in `suggestions`, provide 2-3 thoughtfully contrasting options (never overwhelm with too many!) and explain in `whyItFits` how each name connects to their personality.
        4. Keep `baseName` clean ASCII (e.g., "StarGazer", "Veloce", "Tonmoy KS", "NightOwl")—never put Unicode frames or symbols inside `baseName`, because the app applies `fontId`, `frameId`, and `dividerId` automatically!
        5. Respect active game limits mentioned in context (e.g., for Free Fire 12-char limit or PUBG 14-char limit, keep `baseName` short like 5-8 chars and avoid `bold_fraktur`/`royal_script`/`double_struck`/`bold_sans` which show boxes in those games).
    """.trimIndent()

    private val jsonFormatInstruction = """
        $systemPrompt
        
        Respond ONLY with valid JSON matching this exact schema (no markdown fences, no extra prose):
        {
          "reply": "Warm, empathetic therapist-like response (2-4 sentences) ending with 1 gentle guiding question.",
          "quickReplies": ["Short reply option 1", "Short reply option 2", "Short reply option 3"],
          "suggestions": [
            {
              "baseName": "Clean ASCII tag (2-14 chars)",
              "whyItFits": "1-sentence explanation of why this fits them",
              "fontId": "one of: small_caps, gamer_mix, clean_title, cyber_kanji, bold_fraktur, royal_script, double_struck, bold_sans, greek_myth, script_bmp, circled, fullwidth",
              "frameId": "one of: none, orbit_tail, kaomoji_x, royal_orbit, legend_wings, star_shuriken, katana_brackets, clan_me, su_emblem, blade_wings, diamond_crest, smile_op, crown_wings, angel_feather",
              "dividerId": "one of: star_strike, flower, atom, cross, katana, star, bullet, diamond, crown, ff_invisible, underscore, space"
            }
          ]
        }
    """.trimIndent()

    private val suggestionSchema = Schema.obj(
        properties = mapOf(
            "baseName" to Schema.string(description = "Clean ASCII base name or gamer tag (2-14 chars, no Unicode frames yet)"),
            "whyItFits" to Schema.string(description = "Short 1-sentence reason why this name fits the user's vibe or emotional preference"),
            "fontId" to Schema.enumeration(
                values = listOf(
                    "small_caps", "gamer_mix", "clean_title", "cyber_kanji",
                    "bold_fraktur", "royal_script", "double_struck", "bold_sans",
                    "greek_myth", "script_bmp", "circled", "fullwidth"
                ),
                description = "Font style ID from the catalog"
            ),
            "frameId" to Schema.enumeration(
                values = listOf(
                    "none", "orbit_tail", "kaomoji_x", "royal_orbit", "legend_wings",
                    "star_shuriken", "katana_brackets", "clan_me", "su_emblem",
                    "blade_wings", "diamond_crest", "smile_op", "crown_wings", "angel_feather"
                ),
                description = "Frame preset ID from the catalog"
            ),
            "dividerId" to Schema.enumeration(
                values = listOf(
                    "star_strike", "flower", "atom", "cross", "katana",
                    "star", "bullet", "diamond", "crown", "ff_invisible", "underscore", "space"
                ),
                description = "Divider symbol ID between words"
            )
        )
    )

    private val responseSchema = Schema.obj(
        properties = mapOf(
            "reply" to Schema.string(
                description = "Warm, empathetic therapist-like response (2-4 sentences). Reflect how they feel, reduce overwhelm, and gently guide them or ask 1 clarifying question."
            ),
            "quickReplies" to Schema.array(
                items = Schema.string(),
                description = "2 to 3 short, natural tap-to-reply options for the user"
            ),
            "suggestions" to Schema.array(
                items = suggestionSchema,
                description = "0 to 3 tailored nickname ideas when ready to propose options (or 0 if still asking discovery questions first)"
            )
        )
    )

    private val firebaseModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.8-flash",
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = this@NicknameMuseService.responseSchema
                temperature = 0.85f
            },
            systemInstruction = content {
                text(systemPrompt)
            }
        )
    }

    private var firebaseChat: Chat? = null
    private val conversationHistory = mutableListOf<Pair<String, String>>()

    fun resetSession() {
        firebaseChat = null
        conversationHistory.clear()
    }

    suspend fun sendMessage(
        provider: AiServiceProvider,
        apiKey: String?,
        userMessage: String,
        currentInputName: String,
        gameFilterEnabled: Boolean,
        selectedGame: GameProfile
    ): MuseTurnResult {
        if (provider.requiresApiKey && apiKey.isNullOrBlank()) {
            throw MuseApiException(
                isAuthError = true,
                message = "No encrypted API key found for ${provider.displayName}. Tap the AI Service badge above to enter your key."
            )
        }

        val contextHeader = buildString {
            append("[App Context: currentBaseName=\"$currentInputName\"")
            if (gameFilterEnabled) {
                append(", strictGameFilter=${selectedGame.displayName}, maxChars=${selectedGame.maxUtf16Length}, rules=\"${selectedGame.rule.ruleSummary}\"")
            } else {
                append(", strictGameFilter=Off")
            }
            append("]\n")
        }
        val fullPrompt = contextHeader + userMessage

        val rawJson = try {
            withTimeout(60_000L) {
                when (provider) {
                    AiServiceProvider.FIREBASE_AI -> callFirebaseAi(fullPrompt)
                    AiServiceProvider.GEMINI_API -> callGeminiRestApi(apiKey!!, fullPrompt)
                    AiServiceProvider.OPENAI_API -> callOpenAiCompatibleApi(
                        url = "https://api.openai.com/v1/chat/completions",
                        provider = provider,
                        apiKey = apiKey!!,
                        model = provider.modelLabel,
                        userPrompt = fullPrompt
                    )
                    AiServiceProvider.OPENROUTER_API -> callOpenAiCompatibleApi(
                        url = "https://openrouter.ai/api/v1/chat/completions",
                        provider = provider,
                        apiKey = apiKey!!,
                        model = provider.modelLabel,
                        userPrompt = fullPrompt
                    )
                    AiServiceProvider.ANTHROPIC_API -> callAnthropicApi(apiKey!!, fullPrompt)
                }
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Muse response timed out for ${provider.id}", e)
            throw e
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "AI call failed for ${provider.id}", e)
            throw e
        }

        val parsed = parseTurnResult(rawJson)
        conversationHistory.add("user" to fullPrompt)
        conversationHistory.add("assistant" to rawJson)
        if (conversationHistory.size > 20) {
            conversationHistory.removeAt(0)
            conversationHistory.removeAt(0)
        }
        return parsed
    }

    private suspend fun callFirebaseAi(userPrompt: String): String {
        val chat = firebaseChat ?: run {
            val seedHistory = conversationHistory.map { (role, text) ->
                content(role = if (role == "assistant") "model" else "user") { text(text) }
            }
            firebaseModel.startChat(history = seedHistory).also { firebaseChat = it }
        }
        val response = chat.sendMessage(userPrompt)
        return response.text ?: throw IllegalStateException("Firebase AI returned an empty response.")
    }

    private suspend fun callGeminiRestApi(apiKey: String, userPrompt: String): String =
        withContext(Dispatchers.IO) {
            val contentsArr = JSONArray()
            for ((role, text) in conversationHistory) {
                contentsArr.put(
                    JSONObject().apply {
                        put("role", if (role == "assistant") "model" else "user")
                        put("parts", JSONArray().put(JSONObject().put("text", text)))
                    }
                )
            }
            contentsArr.put(
                JSONObject().apply {
                    put("role", "user")
                    put("parts", JSONArray().put(JSONObject().put("text", userPrompt)))
                }
            )

            val payload = JSONObject().apply {
                put(
                    "systemInstruction",
                    JSONObject().put("parts", JSONArray().put(JSONObject().put("text", jsonFormatInstruction)))
                )
                put("contents", contentsArr)
                put(
                    "generationConfig",
                    JSONObject().apply {
                        put("temperature", 0.85)
                        put("responseMimeType", "application/json")
                    }
                )
            }

            val url = "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent"
            val request = Request.Builder()
                .url(url)
                .addHeader("x-goog-api-key", apiKey)
                .addHeader("Content-Type", "application/json")
                .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()

            val responseBody = executeHttpRequest(request, AiServiceProvider.GEMINI_API)
            val root = JSONObject(responseBody)
            val text = root.optJSONArray("candidates")
                ?.optJSONObject(0)
                ?.optJSONObject("content")
                ?.optJSONArray("parts")
                ?.optJSONObject(0)
                ?.optString("text")
            if (text.isNullOrBlank()) {
                throw IllegalStateException("Gemini API returned an empty response.")
            }
            text
        }

    private suspend fun callOpenAiCompatibleApi(
        url: String,
        provider: AiServiceProvider,
        apiKey: String,
        model: String,
        userPrompt: String
    ): String = withContext(Dispatchers.IO) {
        val messagesArr = JSONArray().apply {
            put(
                JSONObject().apply {
                    put("role", "system")
                    put("content", jsonFormatInstruction)
                }
            )
            for ((role, text) in conversationHistory) {
                put(
                    JSONObject().apply {
                        put("role", role)
                        put("content", text)
                    }
                )
            }
            put(
                JSONObject().apply {
                    put("role", "user")
                    put("content", userPrompt)
                }
            )
        }

        val payload = JSONObject().apply {
            put("model", model)
            put("temperature", 0.85)
            put("response_format", JSONObject().put("type", "json_object"))
            put("messages", messagesArr)
        }

        val request = Request.Builder()
            .url(url)
            .addHeader("Authorization", "Bearer $apiKey")
            .addHeader("Content-Type", "application/json")
            .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()

        val responseBody = executeHttpRequest(request, provider)
        val root = JSONObject(responseBody)
        val content = root.optJSONArray("choices")
            ?.optJSONObject(0)
            ?.optJSONObject("message")
            ?.optString("content")
        if (content.isNullOrBlank()) {
            throw IllegalStateException("${provider.displayName} returned an empty response.")
        }
        content
    }

    private suspend fun callAnthropicApi(apiKey: String, userPrompt: String): String =
        withContext(Dispatchers.IO) {
            val messagesArr = JSONArray()
            for ((role, text) in conversationHistory) {
                messagesArr.put(
                    JSONObject().apply {
                        put("role", role)
                        put("content", text)
                    }
                )
            }
            messagesArr.put(
                JSONObject().apply {
                    put("role", "user")
                    put("content", userPrompt)
                }
            )

            val payload = JSONObject().apply {
                put("model", AiServiceProvider.ANTHROPIC_API.modelLabel)
                put("max_tokens", 1024)
                put("system", jsonFormatInstruction)
                put("messages", messagesArr)
            }

            val request = Request.Builder()
                .url("https://api.anthropic.com/v1/messages")
                .addHeader("x-api-key", apiKey)
                .addHeader("anthropic-version", "2023-06-01")
                .addHeader("Content-Type", "application/json")
                .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()

            val responseBody = executeHttpRequest(request, AiServiceProvider.ANTHROPIC_API)
            val root = JSONObject(responseBody)
            val contentArr = root.optJSONArray("content")
            val text = (0 until (contentArr?.length() ?: 0))
                .mapNotNull { idx -> contentArr?.optJSONObject(idx) }
                .firstOrNull { it.optString("type") == "text" }
                ?.optString("text")
            if (text.isNullOrBlank()) {
                throw IllegalStateException("Anthropic API returned an empty response.")
            }
            text
        }

    private fun executeHttpRequest(request: Request, provider: AiServiceProvider): String {
        httpClient.newCall(request).execute().use { response ->
            val bodyStr = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                val apiErrorMsg = runCatching {
                    JSONObject(bodyStr).optJSONObject("error")?.optString("message")
                }.getOrNull()?.takeIf { it.isNotBlank() }

                val isAuth = response.code == 401 || response.code == 403
                val message = when {
                    isAuth -> "${provider.displayName} rejected your API key (HTTP ${response.code}). Check or replace your encrypted key."
                    response.code == 429 -> "${provider.displayName} rate limit reached (HTTP 429). Please wait a moment and retry."
                    apiErrorMsg != null -> "${provider.displayName} error: $apiErrorMsg"
                    else -> "${provider.displayName} request failed (HTTP ${response.code})."
                }
                throw MuseApiException(isAuthError = isAuth, message = message)
            }
            if (bodyStr.isBlank()) {
                throw IOException("${provider.displayName} returned an empty HTTP body.")
            }
            return bodyStr
        }
    }

    private fun parseTurnResult(rawText: String): MuseTurnResult {
        val cleaned = rawText.trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        val jsonStart = cleaned.indexOf('{')
        val jsonEnd = cleaned.lastIndexOf('}')
        val jsonString = if (jsonStart >= 0 && jsonEnd > jsonStart) {
            cleaned.substring(jsonStart, jsonEnd + 1)
        } else {
            cleaned
        }

        val json = JSONObject(jsonString)
        val reply = json.optString(
            "reply",
            "Tell me a bit about the vibe you want for your name, and we'll narrow it down together."
        )

        val quickRepliesArr = json.optJSONArray("quickReplies")
        val quickReplies = if (quickRepliesArr != null) {
            (0 until quickRepliesArr.length()).mapNotNull { idx ->
                quickRepliesArr.optString(idx).takeIf { it.isNotBlank() }
            }
        } else {
            emptyList()
        }

        val suggestionsArr = json.optJSONArray("suggestions")
        val suggestions = if (suggestionsArr != null) {
            (0 until suggestionsArr.length()).mapNotNull { idx ->
                val obj = suggestionsArr.optJSONObject(idx) ?: return@mapNotNull null
                val base = obj.optString("baseName").trim()
                if (base.isEmpty()) return@mapNotNull null
                MuseSuggestionRaw(
                    baseName = base,
                    whyItFits = obj.optString("whyItFits", "Crafted for your vibe."),
                    fontId = obj.optString("fontId", "small_caps"),
                    frameId = obj.optString("frameId", "orbit_tail"),
                    dividerId = obj.optString("dividerId", "star_strike")
                )
            }
        } else {
            emptyList()
        }

        return MuseTurnResult(
            reply = reply,
            quickReplies = quickReplies,
            suggestions = suggestions
        )
    }
}
