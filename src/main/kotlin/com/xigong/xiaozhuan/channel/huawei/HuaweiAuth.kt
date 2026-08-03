package com.xigong.xiaozhuan.channel.huawei

internal sealed interface HuaweiAuth {

    data class ServiceAccount(
        val credential: HuaweiServiceAccountCredential
    ) : HuaweiAuth

    data class ApiClient(
        val clientId: String,
        val clientSecret: String
    ) : HuaweiAuth
}

internal data class HuaweiRequestAuth(
    val clientId: String?,
    val authorization: String
)
