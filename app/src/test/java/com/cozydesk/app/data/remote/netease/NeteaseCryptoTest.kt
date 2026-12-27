package com.cozydesk.app.data.remote.netease

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

class NeteaseCryptoTest {

    @Test
    fun generateSecretKey_returns16AlphanumericCharacters() {
        val key = NeteaseCrypto.generateSecretKey()
        assertEquals(16, key.length)
        assertTrue(
            "Secret key should contain only [a-zA-Z0-9], got: $key",
            key.matches(Regex("^[a-zA-Z0-9]{16}$"))
        )
    }

    @Test
    fun encryptWeapi_producesValidBase64ParamsAnd256CharLowercaseHexEncSecKey() {
        val payload = NeteaseCrypto.encryptWeapi("""{"type":1,"csrf_token":""}""")

        assertTrue("params must be non-empty", payload.params.isNotBlank())
        val decodedBytes = Base64.getDecoder().decode(payload.params)
        assertTrue("decoded params must be non-empty", decodedBytes.isNotEmpty())

        assertEquals(256, payload.encSecKey.length)
        assertTrue(
            "encSecKey must be 256 lowercase hex chars, got: ${payload.encSecKey}",
            payload.encSecKey.matches(Regex("^[0-9a-f]{256}$"))
        )
    }

    @Test
    fun encryptWeapi_distinctSecretKeysProduceDistinctOutputs() {
        val plainJson = """{"uid":123456,"limit":100,"offset":0,"csrf_token":"abc"}"""
        val first = NeteaseCrypto.encryptWeapi(plainJson, "aaaaaaaaaaaaaaaa")
        val second = NeteaseCrypto.encryptWeapi(plainJson, "bbbbbbbbbbbbbbbb")

        assertNotEquals(first.params, second.params)
        assertNotEquals(first.encSecKey, second.encSecKey)
    }

    @Test
    fun encryptWeapi_doubleAesDecryptMatchesOriginalPlaintext() {
        val plainJson = """{"id":186016,"name":"晴天 / CozyDesk","csrf_token":"token_123"}"""
        val knownSecretKey = "CozyDesk12345678"

        val payload = NeteaseCrypto.encryptWeapi(plainJson, knownSecretKey)

        // Independent double AES-128-CBC-PKCS5 decryption to verify standard weapi structure
        val firstLayer = aesDecryptBase64(payload.params, knownSecretKey)
        val recoveredPlaintext = aesDecryptBase64(firstLayer, NeteaseCrypto.PRESET_KEY)

        assertEquals(plainJson, recoveredPlaintext)
        assertEquals(
            NeteaseCrypto.rsaEncryptHex(knownSecretKey.reversed()),
            payload.encSecKey
        )
    }

    @Test
    fun encryptWeapi_sameInputsAreDeterministic() {
        val plainJson = """{"ids":"[186016]","level":"higher","encodeType":"aac"}"""
        val key = "0123456789abcdef"

        val a = NeteaseCrypto.encryptWeapi(plainJson, key)
        val b = NeteaseCrypto.encryptWeapi(plainJson, key)

        assertEquals(a, b)
    }

    @Test(expected = IllegalArgumentException::class)
    fun encryptWeapi_rejectsInvalidSecretKeyLength() {
        NeteaseCrypto.encryptWeapi("{}", "short")
    }

    private fun aesDecryptBase64(base64Cipher: String, key: String): String {
        val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
        val keySpec = SecretKeySpec(key.toByteArray(Charsets.UTF_8), "AES")
        val ivSpec = IvParameterSpec(NeteaseCrypto.IV.toByteArray(Charsets.UTF_8))
        cipher.init(Cipher.DECRYPT_MODE, keySpec, ivSpec)
        val rawBytes = Base64.getDecoder().decode(base64Cipher)
        return String(cipher.doFinal(rawBytes), Charsets.UTF_8)
    }
}
