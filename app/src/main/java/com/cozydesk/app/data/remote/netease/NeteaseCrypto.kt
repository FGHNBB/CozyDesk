package com.cozydesk.app.data.remote.netease

import java.math.BigInteger
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * 网易云音乐 `weapi` 加密后的表单载荷。
 */
data class WeapiPayload(
    val params: String,
    val encSecKey: String
)

/**
 * 网易云音乐标准 `weapi` 纯 JVM 加密实现（AES-128-CBC + 无填充 RSA）。
 * 仅依赖标准 JDK 类库（`java.util.Base64` / `javax.crypto` / `BigInteger`），
 * 可在纯 JVM JUnit 单元测试和 Android (minSdk 29) 中无差异运行。
 */
object NeteaseCrypto {
    internal const val PRESET_KEY: String = "0CoJUm6Qyw8W8jud"
    internal const val IV: String = "0102030405060708"
    internal const val RSA_MODULUS_HEX: String =
        "00e0b509f6259df8642dbc35662901477df22677ec152b5ff68ace615bb7b725" +
            "152b3ab17a876aea8a5aa76d2e417629ec4ee341f56135fccf695280104e0312" +
            "ecbda92557c93870114af6c9d05c4f7f0c3685b7a46bee255932575cce10b424" +
            "d813cfe4875d3e82047b97ddef52741d546b8e289dc6935b3ece0462db0a22b8e7"
    internal const val RSA_EXPONENT_HEX: String = "010001"

    private const val SECRET_KEY_CHARSET: String =
        "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789"
    private const val SECRET_KEY_LENGTH: Int = 16
    private const val ENC_SEC_KEY_HEX_LENGTH: Int = 256

    private val secureRandom = SecureRandom()
    private val rsaModulus = BigInteger(RSA_MODULUS_HEX, 16)
    private val rsaExponent = BigInteger(RSA_EXPONENT_HEX, 16)
    private val ivSpec = IvParameterSpec(IV.toByteArray(Charsets.UTF_8))

    /**
     * 生成 16 位随机字母数字密钥。
     */
    fun generateSecretKey(): String {
        val chars = CharArray(SECRET_KEY_LENGTH)
        for (i in chars.indices) {
            chars[i] = SECRET_KEY_CHARSET[secureRandom.nextInt(SECRET_KEY_CHARSET.length)]
        }
        return String(chars)
    }

    /**
     * 使用标准 `weapi` 双层 AES-CBC + 反转密钥 RSA 加密 JSON 文本。
     */
    fun encryptWeapi(
        plainJson: String,
        secretKey: String = generateSecretKey()
    ): WeapiPayload {
        require(secretKey.length == SECRET_KEY_LENGTH) {
            "secretKey length must be $SECRET_KEY_LENGTH, but was ${secretKey.length}"
        }
        val first = aesEncryptBase64(plainJson, PRESET_KEY)
        val params = aesEncryptBase64(first, secretKey)
        val encSecKey = rsaEncryptHex(secretKey.reversed())
        return WeapiPayload(params = params, encSecKey = encSecKey)
    }

    internal fun aesEncryptBase64(plainText: String, key: String): String {
        val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
        val keySpec = SecretKeySpec(key.toByteArray(Charsets.UTF_8), "AES")
        cipher.init(Cipher.ENCRYPT_MODE, keySpec, ivSpec)
        val encrypted = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
        return Base64.getEncoder().encodeToString(encrypted)
    }

    internal fun rsaEncryptHex(text: String): String {
        val message = BigInteger(1, text.toByteArray(Charsets.UTF_8))
        val encrypted = message.modPow(rsaExponent, rsaModulus)
        return encrypted.toString(16).lowercase().padStart(ENC_SEC_KEY_HEX_LENGTH, '0')
    }
}
