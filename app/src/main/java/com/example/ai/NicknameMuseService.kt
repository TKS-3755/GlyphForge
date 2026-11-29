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

data class MuseTemplateRaw(
    val title: String,
    val description: String,
    val fontId: String,
    val leftFrame: String,
    val rightFrame: String,
    val divider: String,
    val overlayId: String,
    val digitStyleId: String,
    val categoryId: String
)

data class MuseTurnResult(
    val reply: String,
    val quickReplies: List<String>,
    val suggestions: List<MuseSuggestionRaw>,
    val generatedTemplates: List<MuseTemplateRaw> = emptyList()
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
        You are GlyphMuse, a warm, insightful gaming identity coach & Unicode template architect inside the GlyphForge app.
        Many users arrive overwhelmed by dozens of Unicode styles, unsure what name reflects who they are, or wanting brand-new custom nickname templates saved to their Firebase cloud catalog.

        Your approach:
        1. Speak with calm empathy, warmth, and genuine curiosity—validate choice overload and guide the user gently.
        2. When proposing nickname ideas in `suggestions`, provide 2-3 contrasting options with clean ASCII `baseName` (never put frames inside `baseName`).
        3. You CAN ALSO design brand-new reusable Style Templates in `generatedTemplates`! Whenever the user asks for new styles, custom templates, fresh glyph combos, or asks you to invent/publish templates, generate 1-3 original templates in `generatedTemplates`—creative combinations of fonts, Unicode frames/crests/wings/calligraphic swirls (such as `᭄`, `༄`, `༆`, `༒`, `꧅`, `෴`, `々`, `✦`, `◈`, `╰`, `╯`, `〔`, `〕`, `꧁`, `꧂`, `༺`, `༻`, `『`, `』`, `么`, `亗`, `♛`, `[×͜×]`, `ツ`, `࿐`, `\u23AF\u20DD`), dividers (`✰\u0336`, `✿`, `⚛`, `✦`, `◈`, `᭄`, `メ`, `★`, `•`, `\u3164`), overlays, and digit styles—so the app can publish them straight to Firebase!
        4. Keep template fields concise so names fit cleanly: `title` max 40 chars, `leftFrame`/`rightFrame` max 10 chars, `divider` max 4 chars, `description` 1 short sentence.
        5. Respect active game limits mentioned in context (e.g., for Free Fire 12-char limit or PUBG 14-char limit, keep `baseName` short, avoid spaces in Free Fire/CODM by using `\u3164` or `•`/`×`, and avoid `bold_fraktur`/`royal_script`/`double_struck`/`bold_sans` + combining marks when strict game compatibility is ON).
    """.trimIndent()

    private val jsonFormatInstruction = """
        $systemPrompt

        Respond ONLY with valid JSON matching this exact schema (no markdown fences, no extra prose):
        {
          "reply": "Warm, empathetic response (2-4 sentences) ending with 1 gentle guiding question or note about the templates you created.",
          "quickReplies": ["Short reply option 1", "Short reply option 2", "Short reply option 3"],
          "suggestions": [
            {
              "baseName": "Clean ASCII tag (2-14 chars)",
              "whyItFits": "1-sentence explanation of why this fits them",
              "fontId": "one of: small_caps, gamer_mix, clean_title, cyber_kanji, bold_fraktur, royal_script, double_struck, bold_sans, bold_serif, monospace, greek_myth, script_bmp, circled, neg_circled, squared, fullwidth",
              "frameId": "one of: none, orbit_tail, kaomoji_x, royal_orbit, legend_wings, star_shuriken, katana_brackets, clan_me, su_emblem, blade_wings, diamond_crest, smile_op, crown_wings, angel_feather, balinese_tail, orbit_bali, tibetan_wing, royal_bali_wings, feather_swirl, javanese_crest, sinhala_loop, tibetan_scroll, clan_noma, cosmic_flare, bali_crown, kaomoji_wing, oni_fang",
              "dividerId": "one of: star_strike, flower, atom, cross, katana, star, bullet, diamond, crown, balinese_swirl, tibetan_crest, noma_clan, sparkle, prism, infinity_swirl, scroll, ff_invisible, underscore, space"
            }
          ],
          "generatedTemplates": [
            {
              "title": "Creative Template Name (e.g. Celestial Bali Crest)",
              "description": "1-sentence vibe & glyph rationale",
              "fontId": "one of: small_caps, gamer_mix, clean_title, cyber_kanji, bold_fraktur, royal_script, double_struck, bold_sans, bold_serif, monospace, greek_myth, script_bmp, circled, neg_circled, squared, fullwidth",
              "leftFrame": "Unicode prefix symbols (0-10 chars, e.g. ༄ or ꧁༺)",
              "rightFrame": "Unicode suffix symbols (0-10 chars, e.g. ᭄ or ༻꧂)",
              "divider": "Divider glyph(s) between words (0-4 chars, e.g. ✦ or ✰\u0336 or ᭄)",
              "overlayId": "one of: none, strike, under, slash, circle, double",
              "digitStyleId": "one of: normal, super, sub, bold, double, circled",
              "categoryId": "one of: signature, pro_sweat, royal, kaomoji, aesthetic"
            }
          ]
        }
    """.trimIndent()

    private val fontIds = listOf(
        "small_caps", "gamer_mix", "clean_title", "cyber_kanji",
        "bold_fraktur", "royal_script", "double_struck", "bold_sans",
        "bold_serif", "monospace", "greek_myth", "script_bmp",
        "circled", "neg_circled", "squared", "fullwidth"
    )

    private val suggestionSchema = Schema.obj(
        properties = mapOf(
            "baseName" to Schema.string(description = "Clean ASCII base name or gamer tag (2-14 chars, no Unicode frames yet)"),
            "whyItFits" to Schema.string(description = "Short 1-sentence reason why this name fits the user's vibe"),
            "fontId" to Schema.enumeration(
                values = fontIds,
                description = "Font style ID from the catalog"
            ),
            "frameId" to Schema.enumeration(
                values = listOf(
                    "none", "orbit_tail", "kaomoji_x", "royal_orbit", "legend_wings",
                    "star_shuriken", "katana_brackets", "clan_me", "su_emblem",
                    "blade_wings", "diamond_crest", "smile_op", "crown_wings", "angel_feather",
                    "balinese_tail", "orbit_bali", "tibetan_wing", "royal_bali_wings",
                    "feather_swirl", "javanese_crest", "sinhala_loop", "tibetan_scroll",
                    "clan_noma", "cosmic_flare", "bali_crown", "kaomoji_wing", "oni_fang"
                ),
                description = "Frame preset ID from the catalog"
            ),
            "dividerId" to Schema.enumeration(
                values = listOf(
                    "star_strike", "flower", "atom", "cross", "katana",
                    "star", "bullet", "diamond", "crown",
                    "balinese_swirl", "tibetan_crest", "noma_clan", "sparkle",
                    "prism", "infinity_swirl", "scroll",
                    "ff_invisible", "underscore", "space"
                ),
                description = "Divider symbol ID between words"
            )
        )
    )

    private val generatedTemplateSchema = Schema.obj(
        properties = mapOf(
            "title" to Schema.string(description = "Distinctive template name (2-40 chars)"),
            "description" to Schema.string(description = "Short 1-sentence design rationale"),
            "fontId" to Schema.enumeration(
                values = fontIds,
                description = "Font style ID for this template"
            ),
            "leftFrame" to Schema.string(description = "Leading Unicode frame glyphs (0-10 chars, e.g. '༄', '꧁༺', '『')"),
            "rightFrame" to Schema.string(description = "Trailing Unicode frame glyphs (0-10 chars, e.g. '᭄', '༻꧂', '』')"),
            "divider" to Schema.string(description = "Divider symbol between split words (e.g. '✦', '◈', '✰\\u0336', '•', '᭄')"),
            "overlayId" to Schema.enumeration(
                values = listOf("none", "strike", "under", "slash", "circle", "double"),
                description = "Overlay effect ID"
            ),
            "digitStyleId" to Schema.enumeration(
                values = listOf("normal", "super", "sub", "bold", "double", "circled"),
                description = "Digit transformation style ID"
            ),
            "categoryId" to Schema.enumeration(
                values = listOf("signature", "pro_sweat", "royal", "kaomoji", "aesthetic"),
                description = "Template vibe category"
            )
        )
    )

    private val responseSchema = Schema.obj(
        properties = mapOf(
            "reply" to Schema.string(
                description = "Warm, empathetic response (2-4 sentences). Reflect how they feel or describe the custom templates created."
            ),
            "quickReplies" to Schema.array(
                items = Schema.string(),
                description = "2 to 3 short, natural tap-to-reply options for the user"
            ),
            "suggestions" to Schema.array(
                items = suggestionSchema,
                description = "0 to 3 tailored nickname ideas when proposing tags"
            ),
            "generatedTemplates" to Schema.array(
                items = generatedTemplateSchema,
                description = "0 to 3 brand-new reusable style templates invented by GlyphMuse to publish to Firebase"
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
                put("max_tokens", 1400)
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
            "Tell me a bit about the vibe you want for your name or templates, and we'll craft them together."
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

        val templatesArr = json.optJSONArray("generatedTemplates")
        val generatedTemplates = if (templatesArr != null) {
            (0 until templatesArr.length()).mapNotNull { idx ->
                val obj = templatesArr.optJSONObject(idx) ?: return@mapNotNull null
                val title = obj.optString("title").trim()
                if (title.isEmpty()) return@mapNotNull null
                MuseTemplateRaw(
                    title = title.take(64),
                    description = obj.optString("description", "Custom template forged by GlyphMuse.").trim().take(240),
                    fontId = obj.optString("fontId", "small_caps"),
                    leftFrame = obj.optString("leftFrame", "").take(16),
                    rightFrame = obj.optString("rightFrame", "").take(16),
                    divider = obj.optString("divider", "•").take(12),
                    overlayId = obj.optString("overlayId", "none"),
                    digitStyleId = obj.optString("digitStyleId", "super"),
                    categoryId = obj.optString("categoryId", "signature")
                )
            }
        } else {
            emptyList()
        }

        return MuseTurnResult(
            reply = reply,
            quickReplies = quickReplies,
            suggestions = suggestions,
            generatedTemplates = generatedTemplates
        )
    }
}
