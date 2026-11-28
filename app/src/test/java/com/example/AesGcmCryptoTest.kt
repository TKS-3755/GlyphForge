package com.example

import com.example.ai.AesGcmCrypto
import com.example.ai.AiServiceProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import javax.crypto.AEADBadTagException
import javax.crypto.KeyGenerator

class AesGcmCryptoTest {

    @Test
    fun `AES-256-GCM encrypts and decrypts API secrets with unique random IVs`() {
        val keyGen = KeyGenerator.getInstance("AES")
        keyGen.init(256)
        val secretKey = keyGen.generateKey()

        val rawSecret = "sk-test-1234567890abcdef"
        val encrypted1 = AesGcmCrypto.encrypt(rawSecret, secretKey)
        val encrypted2 = AesGcmCrypto.encrypt(rawSecret, secretKey)

        assertTrue(encrypted1.startsWith("v1:"))
        assertNotEquals(rawSecret, encrypted1)
        assertNotEquals(encrypted1, encrypted2)
        assertEquals(rawSecret, AesGcmCrypto.decrypt(encrypted1, secretKey))
        assertEquals(rawSecret, AesGcmCrypto.decrypt(encrypted2, secretKey))
    }

    @Test(expected = AEADBadTagException::class)
    fun `AES-256-GCM rejects tampered ciphertext`() {
        val keyGen = KeyGenerator.getInstance("AES")
        keyGen.init(256)
        val secretKey = keyGen.generateKey()

        val encrypted = AesGcmCrypto.encrypt("AIzaSyFakeTestKey123", secretKey)
        val parts = encrypted.split(":").toMutableList()
        val lastChar = parts[2].last()
        val flipped = if (lastChar == '0') '1' else '0'
        parts[2] = parts[2].dropLast(1) + flipped

        AesGcmCrypto.decrypt(parts.joinToString(":"), secretKey)
    }

    @Test
    fun `maskSecret and AiServiceProvider lookup behave safely`() {
        assertEquals("••••cdef", AesGcmCrypto.maskSecret("sk-proj-abcdef"))
        assertEquals("••••", AesGcmCrypto.maskSecret("abc"))
        assertEquals(AiServiceProvider.OPENAI_API, AiServiceProvider.fromId("openai_api"))
        assertEquals(AiServiceProvider.FIREBASE_AI, AiServiceProvider.fromId("unknown_id"))
    }
}
