package com.xigong.xiaozhuan.channel.huawei

import org.json.JSONObject
import java.nio.charset.StandardCharsets
import java.security.KeyPairGenerator
import java.security.Signature
import java.security.spec.MGF1ParameterSpec
import java.security.spec.PSSParameterSpec
import java.util.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class HuaweiServiceAccountJwtTest {

    @Test
    fun createsHuaweiCompatiblePs256JwtFromCredentialJson() {
        val keyPair = KeyPairGenerator.getInstance("RSA").apply {
            initialize(2048)
        }.generateKeyPair()
        val privateKey = Base64.getMimeEncoder(64, "\n".toByteArray())
            .encodeToString(keyPair.private.encoded)
        val credentialJson = JSONObject()
            .put("project_id", "")
            .put("key_id", "test-key-id")
            .put(
                "private_key",
                "-----BEGIN PRIVATE KEY-----\n$privateKey\n-----END PRIVATE KEY-----\n"
            )
            .put("sub_account", "118511781")
            .put("token_uri", HuaweiServiceAccountJwt.AUDIENCE)
            .toString()
        val credential = HuaweiServiceAccountCredential.fromJson(credentialJson)

        val token = HuaweiServiceAccountJwt(credential) { 1_700_000_000L }.create()
        val parts = token.split('.')

        assertEquals(3, parts.size)
        val header = JSONObject(decode(parts[0]))
        assertEquals("test-key-id", header.getString("kid"))
        assertEquals("JWT", header.getString("typ"))
        assertEquals("PS256", header.getString("alg"))

        val payload = JSONObject(decode(parts[1]))
        assertEquals(HuaweiServiceAccountJwt.AUDIENCE, payload.getString("aud"))
        assertEquals("118511781", payload.getString("iss"))
        assertEquals(1_700_000_000L, payload.getLong("iat"))
        assertEquals(1_700_003_600L, payload.getLong("exp"))

        val verifier = Signature.getInstance("RSASSA-PSS")
        verifier.initVerify(keyPair.public)
        verifier.setParameter(PSS_SHA256)
        verifier.update("${parts[0]}.${parts[1]}".toByteArray(StandardCharsets.UTF_8))
        assertTrue(verifier.verify(URL_DECODER.decode(parts[2])))
    }

    @Test
    fun rejectsCredentialWithUnexpectedTokenUri() {
        val json = """{
            "key_id":"key",
            "private_key":"private",
            "sub_account":"account",
            "token_uri":"https://example.com/token"
        }""".trimIndent()

        val error = assertFailsWith<IllegalArgumentException> {
            HuaweiServiceAccountCredential.fromJson(json)
        }
        assertTrue(error.message.orEmpty().contains("token_uri"))
    }

    @Test
    fun rejectsCredentialWithMalformedPrivateKey() {
        val json = """{
            "key_id":"key",
            "private_key":"not-a-private-key",
            "sub_account":"account",
            "token_uri":"${HuaweiServiceAccountJwt.AUDIENCE}"
        }""".trimIndent()

        val error = assertFailsWith<IllegalArgumentException> {
            HuaweiServiceAccountCredential.fromJson(json)
        }
        assertTrue(error.message.orEmpty().contains("private_key"))
    }

    private fun decode(value: String): String {
        return String(URL_DECODER.decode(value), StandardCharsets.UTF_8)
    }

    companion object {
        private val URL_DECODER = Base64.getUrlDecoder()
        private val PSS_SHA256 = PSSParameterSpec(
            "SHA-256",
            "MGF1",
            MGF1ParameterSpec.SHA256,
            32,
            1
        )
    }
}
