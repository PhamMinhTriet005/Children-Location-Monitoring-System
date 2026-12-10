package com.example.clms.data.local

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Encrypts and decrypts sensitive tokens (`deviceToken`, `accessToken`, `mqttPassword`)
 * using an Android Keystore AES-256-GCM key.
 */
class SecureTokenCipher(
    private val keyAlias: String = DEFAULT_KEY_ALIAS
) {
    /**
     * Encrypts [plaintext] into `base64(iv):base64(ciphertext)`.
     */
    fun encrypt(plaintext: String): String {
        if (plaintext.isEmpty()) {
            return ""
        }
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateSecretKey())
        val ivEncoded = Base64.encodeToString(cipher.iv, Base64.NO_WRAP)
        val encrypted = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        val cipherEncoded = Base64.encodeToString(encrypted, Base64.NO_WRAP)
        return "$ivEncoded:$cipherEncoded"
    }

    /**
     * Decrypts a value previously produced by [encrypt], or returns null if corrupted/unreadable.
     */
    fun decrypt(payload: String?): String? {
        if (payload.isNullOrBlank()) {
            return null
        }
        val parts = payload.split(":")
        if (parts.size != 2) {
            return null
        }
        return runCatching {
            val iv = Base64.decode(parts[0], Base64.NO_WRAP)
            val ciphertext = Base64.decode(parts[1], Base64.NO_WRAP)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(
                Cipher.DECRYPT_MODE,
                getOrCreateSecretKey(),
                GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv)
            )
            String(cipher.doFinal(ciphertext), Charsets.UTF_8)
        }.getOrNull()
    }

    private fun getOrCreateSecretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(keyAlias, null) as? SecretKey
        if (existing != null) {
            return existing
        }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            keyAlias,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(AES_KEY_SIZE_BITS)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val DEFAULT_KEY_ALIAS = "clms_session_aes_key"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val AES_KEY_SIZE_BITS = 256
        private const val GCM_TAG_LENGTH_BITS = 128
    }
}
