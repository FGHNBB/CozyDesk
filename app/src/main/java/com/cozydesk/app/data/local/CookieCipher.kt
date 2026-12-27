package com.cozydesk.app.data.local

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * 网易云 Cookie 持久化加解密契约。
 * 密文统一带 [ENCRYPTED_PREFIX] 前缀，用于区分 Phase 4 遗留明文 JSON 并支持无感自动迁移。
 */
interface CookieCipher {
    fun encrypt(plaintext: String): String?
    fun decrypt(ciphertext: String): String?
    fun isEncrypted(raw: String): Boolean = raw.startsWith(ENCRYPTED_PREFIX)

    companion object {
        const val ENCRYPTED_PREFIX = "enc_v1:"
    }
}

/**
 * 基于 Android Keystore（AES/GCM/NoPadding, 256-bit, 12-byte 随机 IV, 128-bit 认证标签）的 Cookie 加密器。
 */
class KeystoreCookieCipher(
    private val keyAlias: String = DEFAULT_KEY_ALIAS
) : CookieCipher {

    override fun encrypt(plaintext: String): String? {
        return runCatching {
            val secretKey = getOrCreateSecretKey() ?: return null
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, secretKey)
            val iv = cipher.iv
            val encryptedBytes = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
            val combined = ByteArray(iv.size + encryptedBytes.size)
            System.arraycopy(iv, 0, combined, 0, iv.size)
            System.arraycopy(encryptedBytes, 0, combined, iv.size, encryptedBytes.size)
            CookieCipher.ENCRYPTED_PREFIX + Base64.getEncoder().encodeToString(combined)
        }.getOrNull()
    }

    override fun decrypt(ciphertext: String): String? {
        if (!isEncrypted(ciphertext)) return null
        return runCatching {
            val payload = ciphertext.removePrefix(CookieCipher.ENCRYPTED_PREFIX)
            val combined = Base64.getDecoder().decode(payload)
            if (combined.size <= GCM_IV_LENGTH_BYTES) return null

            val iv = combined.copyOfRange(0, GCM_IV_LENGTH_BYTES)
            val encryptedBytes = combined.copyOfRange(GCM_IV_LENGTH_BYTES, combined.size)
            val secretKey = getOrCreateSecretKey() ?: return null
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv))
            String(cipher.doFinal(encryptedBytes), Charsets.UTF_8)
        }.getOrNull()
    }

    private fun getOrCreateSecretKey(): SecretKey? {
        return runCatching {
            val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            (keyStore.getKey(keyAlias, null) as? SecretKey)?.let { return it }

            val keyGenerator = KeyGenerator.getInstance(
                KeyProperties.KEY_ALGORITHM_AES,
                ANDROID_KEYSTORE
            )
            val spec = KeyGenParameterSpec.Builder(
                keyAlias,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(AES_KEY_SIZE_BITS)
                .setRandomizedEncryptionRequired(true)
                .build()
            keyGenerator.init(spec)
            keyGenerator.generateKey()
        }.getOrNull()
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val DEFAULT_KEY_ALIAS = "cozydesk_netease_cookie_aes_gcm_v1"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val AES_KEY_SIZE_BITS = 256
        private const val GCM_IV_LENGTH_BYTES = 12
        private const val GCM_TAG_LENGTH_BITS = 128
    }
}
