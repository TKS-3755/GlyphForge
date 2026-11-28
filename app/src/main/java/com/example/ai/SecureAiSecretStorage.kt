package com.example.ai

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Log
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private const val TAG = "SecureAiSecretStorage"
private const val ANDROID_KEYSTORE = "AndroidKeyStore"
private const val KEY_ALIAS = "glyphforge_ai_secret_aes256_key"
private const val PREFS_NAME = "glyphforge_encrypted_ai_secrets"
private const val KEY_SELECTED_PROVIDER = "selected_provider_id"
private const val KEY_SETUP_COMPLETED = "ai_setup_completed"
private const val PREFIX_ENC_KEY = "enc_secret_"
private const val PREFIX_HINT_KEY = "secret_hint_"

enum class AiServiceProvider(
    val id: String,
    val displayName: String,
    val subtitle: String,
    val requiresApiKey: Boolean,
    val keyHint: String,
    val modelLabel: String
) {
    FIREBASE_AI(
        id = "firebase_ai",
        displayName = "Firebase AI Logic",
        subtitle = "Built-in Gemini • No API key needed",
        requiresApiKey = false,
        keyHint = "",
        modelLabel = "gemini-3.8-flash"
    ),
    GEMINI_API(
        id = "gemini_api",
        displayName = "Google Gemini API",
        subtitle = "Direct Gemini API with your own key",
        requiresApiKey = true,
        keyHint = "AIza...",
        modelLabel = "gemini-2.5-flash"
    ),
    OPENAI_API(
        id = "openai_api",
        displayName = "OpenAI API",
        subtitle = "Direct OpenAI chat API with your own key",
        requiresApiKey = true,
        keyHint = "sk-...",
        modelLabel = "gpt-4o-mini"
    ),
    ANTHROPIC_API(
        id = "anthropic_api",
        displayName = "Anthropic Claude API",
        subtitle = "Direct Claude Messages API with your own key",
        requiresApiKey = true,
        keyHint = "sk-ant-...",
        modelLabel = "claude-3-5-haiku-latest"
    ),
    OPENROUTER_API(
        id = "openrouter_api",
        displayName = "OpenRouter API",
        subtitle = "Multi-model gateway with your own key",
        requiresApiKey = true,
        keyHint = "sk-or-...",
        modelLabel = "google/gemini-2.5-flash"
    );

    companion object {
        fun fromId(id: String?): AiServiceProvider {
            return entries.firstOrNull { it.id == id } ?: FIREBASE_AI
        }
    }
}

object AesGcmCrypto {
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val GCM_TAG_BITS = 128
    private const val PAYLOAD_VERSION = "v1"

    fun encrypt(plaintext: String, secretKey: SecretKey): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, secretKey)
        val iv = cipher.iv
        require(iv.isNotEmpty()) { "Cipher did not generate a valid IV" }
        val cipherBytes = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        return "$PAYLOAD_VERSION:${toHex(iv)}:${toHex(cipherBytes)}"
    }

    fun decrypt(payload: String, secretKey: SecretKey): String {
        val parts = payload.split(":")
        require(parts.size == 3 && parts[0] == PAYLOAD_VERSION) {
            "Invalid encrypted secret payload format"
        }
        val iv = fromHex(parts[1])
        val cipherBytes = fromHex(parts[2])
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_BITS, iv))
        val plainBytes = cipher.doFinal(cipherBytes)
        return String(plainBytes, Charsets.UTF_8)
    }

    fun maskSecret(secret: String): String {
        val trimmed = secret.trim()
        if (trimmed.length <= 4) return "••••"
        return "••••${trimmed.takeLast(4)}"
    }

    private fun toHex(bytes: ByteArray): String {
        val hexChars = CharArray(bytes.size * 2)
        val digits = "0123456789abcdef"
        for (i in bytes.indices) {
            val v = bytes[i].toInt() and 0xFF
            hexChars[i * 2] = digits[v ushr 4]
            hexChars[i * 2 + 1] = digits[v and 0x0F]
        }
        return String(hexChars)
    }

    private fun fromHex(hex: String): ByteArray {
        require(hex.length % 2 == 0) { "Hex string must have even length" }
        val result = ByteArray(hex.length / 2)
        for (i in result.indices) {
            val hi = Character.digit(hex[i * 2], 16)
            val lo = Character.digit(hex[i * 2 + 1], 16)
            require(hi >= 0 && lo >= 0) { "Invalid hex character in encrypted payload" }
            result[i] = ((hi shl 4) or lo).toByte()
        }
        return result
    }
}

class SecureAiSecretStorage(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun isSetupCompleted(): Boolean = prefs.getBoolean(KEY_SETUP_COMPLETED, false)

    fun getSelectedProvider(): AiServiceProvider {
        return AiServiceProvider.fromId(prefs.getString(KEY_SELECTED_PROVIDER, null))
    }

    fun getAllMaskedHints(): Map<AiServiceProvider, String?> {
        return AiServiceProvider.entries.associateWith { provider ->
            if (!provider.requiresApiKey) {
                null
            } else {
                val hasCiphertext = !prefs.getString("$PREFIX_ENC_KEY${provider.id}", null).isNullOrBlank()
                if (hasCiphertext) {
                    prefs.getString("$PREFIX_HINT_KEY${provider.id}", "••••")
                } else {
                    null
                }
            }
        }
    }

    fun hasSecretFor(provider: AiServiceProvider): Boolean {
        if (!provider.requiresApiKey) return true
        return !prefs.getString("$PREFIX_ENC_KEY${provider.id}", null).isNullOrBlank()
    }

    fun saveProviderConfig(provider: AiServiceProvider, rawApiKey: String?) {
        val editor = prefs.edit()
        editor.putString(KEY_SELECTED_PROVIDER, provider.id)
        editor.putBoolean(KEY_SETUP_COMPLETED, true)

        val trimmedKey = rawApiKey?.trim().orEmpty()
        if (provider.requiresApiKey && trimmedKey.isNotEmpty()) {
            val key = getOrCreateAesKey()
            val encryptedPayload = AesGcmCrypto.encrypt(trimmedKey, key)
            editor.putString("$PREFIX_ENC_KEY${provider.id}", encryptedPayload)
            editor.putString("$PREFIX_HINT_KEY${provider.id}", AesGcmCrypto.maskSecret(trimmedKey))
        }
        editor.apply()
    }

    fun getDecryptedApiKey(provider: AiServiceProvider): String? {
        if (!provider.requiresApiKey) return null
        val encryptedPayload = prefs.getString("$PREFIX_ENC_KEY${provider.id}", null) ?: return null
        return try {
            val key = getExistingAesKey() ?: return null
            AesGcmCrypto.decrypt(encryptedPayload, key)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to decrypt local secret for ${provider.id}", e)
            null
        }
    }

    fun clearSecretFor(provider: AiServiceProvider) {
        prefs.edit()
            .remove("$PREFIX_ENC_KEY${provider.id}")
            .remove("$PREFIX_HINT_KEY${provider.id}")
            .apply()
    }

    private fun getExistingAesKey(): SecretKey? {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val entry = keyStore.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry
        return entry?.secretKey
    }

    private fun getOrCreateAesKey(): SecretKey {
        getExistingAesKey()?.let { return it }
        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setRandomizedEncryptionRequired(true)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }
}
