package com.xigong.xiaozhuan.channel.huawei

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.xigong.xiaozhuan.MoshiFactory
import java.lang.reflect.InvocationTargetException
import java.nio.charset.StandardCharsets
import java.security.KeyFactory
import java.security.PrivateKey
import java.security.Signature
import java.security.spec.MGF1ParameterSpec
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.PSSParameterSpec
import java.util.Base64

@JsonClass(generateAdapter = false)
internal data class HuaweiServiceAccountCredential(
    @Json(name = "key_id")
    val keyId: String,
    @Json(name = "private_key")
    val privateKey: String,
    @Json(name = "sub_account")
    val subAccount: String,
    @Json(name = "token_uri")
    val tokenUri: String? = null
) {
    init {
        require(keyId.isNotBlank()) { "Service Account 缺少 key_id" }
        require(privateKey.isNotBlank()) { "Service Account 缺少 private_key" }
        require(subAccount.isNotBlank()) { "Service Account 缺少 sub_account" }
        require(tokenUri == null || tokenUri == HuaweiServiceAccountJwt.AUDIENCE) {
            "Service Account token_uri 不是华为官方地址"
        }
    }

    companion object {
        private val adapter by lazy {
            MoshiFactory.getAdapter<HuaweiServiceAccountCredential>()
        }

        fun fromJson(json: String): HuaweiServiceAccountCredential {
            return try {
                checkNotNull(adapter.fromJson(json)) { "Service Account JSON 内容为空" }.also {
                    HuaweiServiceAccountJwt(it).validatePrivateKey()
                }
            } catch (error: InvocationTargetException) {
                throw error.targetException
            }
        }
    }
}

internal class HuaweiServiceAccountJwt(
    private val credential: HuaweiServiceAccountCredential,
    private val currentEpochSeconds: () -> Long = { System.currentTimeMillis() / 1000 }
) {

    fun validatePrivateKey() {
        readPrivateKey(credential.privateKey)
    }

    fun create(): String {
        val issuedAt = currentEpochSeconds()
        val expiresAt = issuedAt + TOKEN_LIFETIME_SECONDS
        val header = """{"kid":"${escapeJson(credential.keyId)}","typ":"JWT","alg":"PS256"}"""
        val payload = """{"aud":"$AUDIENCE","iss":"${escapeJson(credential.subAccount)}","exp":$expiresAt,"iat":$issuedAt}"""
        val headerAndPayload = "${encode(header)}.${encode(payload)}"
        val signature = createSignature(headerAndPayload)
        return "$headerAndPayload.${URL_ENCODER.encodeToString(signature)}"
    }

    private fun createSignature(content: String): ByteArray {
        val signature = Signature.getInstance("RSASSA-PSS")
        signature.initSign(readPrivateKey(credential.privateKey))
        signature.setParameter(PSS_SHA256)
        signature.update(content.toByteArray(StandardCharsets.UTF_8))
        return signature.sign()
    }

    private fun readPrivateKey(pem: String): PrivateKey {
        return try {
            val encodedKey = pem
                .replace("-----BEGIN PRIVATE KEY-----", "")
                .replace("-----END PRIVATE KEY-----", "")
                .filterNot(Char::isWhitespace)
            val keyBytes = Base64.getDecoder().decode(encodedKey)
            KeyFactory.getInstance("RSA").generatePrivate(PKCS8EncodedKeySpec(keyBytes))
        } catch (error: Exception) {
            throw IllegalArgumentException(
                "Service Account private_key 不是有效的 RSA PKCS#8 私钥",
                error
            )
        }
    }

    private fun encode(value: String): String {
        return URL_ENCODER.encodeToString(value.toByteArray(StandardCharsets.UTF_8))
    }

    private fun escapeJson(value: String): String {
        return buildString(value.length) {
            value.forEach { char ->
                when (char) {
                    '\\' -> append("\\\\")
                    '"' -> append("\\\"")
                    '\b' -> append("\\b")
                    '\u000C' -> append("\\f")
                    '\n' -> append("\\n")
                    '\r' -> append("\\r")
                    '\t' -> append("\\t")
                    else -> if (char.code < 0x20) {
                        append("\\u%04x".format(char.code))
                    } else {
                        append(char)
                    }
                }
            }
        }
    }

    companion object {
        const val AUDIENCE = "https://oauth-login.cloud.huawei.com/oauth2/v3/token"
        private const val TOKEN_LIFETIME_SECONDS = 3600L
        private val URL_ENCODER = Base64.getUrlEncoder().withoutPadding()
        private val PSS_SHA256 = PSSParameterSpec(
            "SHA-256",
            "MGF1",
            MGF1ParameterSpec.SHA256,
            32,
            1
        )
    }
}
