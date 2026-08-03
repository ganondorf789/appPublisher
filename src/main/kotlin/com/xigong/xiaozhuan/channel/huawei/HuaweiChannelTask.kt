package com.xigong.xiaozhuan.channel.huawei

import com.xigong.xiaozhuan.channel.MarketInfo
import com.xigong.xiaozhuan.channel.ChannelTask
import com.xigong.xiaozhuan.channel.VersionParams
import com.xigong.xiaozhuan.log.AppLogger
import com.xigong.xiaozhuan.util.ApkInfo
import java.io.File
import kotlin.math.roundToInt

class HuaweiChannelTask : ChannelTask() {

    override val channelName: String = "华为"

    override val fileNameIdentify: String = "HUAWEI"

    override val paramDefine: List<Param> = listOf(SERVICE_ACCOUNT_JSON, CLIENT_ID, CLIENT_SECRET)

    private val connectClient = HuaweiConnectClient()

    private var auth: HuaweiAuth? = null

    override fun init(params: Map<Param, String?>) {
        val serviceAccountJson = params[SERVICE_ACCOUNT_JSON].orEmpty()
        auth = if (serviceAccountJson.isNotBlank()) {
            HuaweiAuth.ServiceAccount(HuaweiServiceAccountCredential.fromJson(serviceAccountJson))
        } else {
            HuaweiAuth.ApiClient(
                clientId = params[CLIENT_ID].orEmpty(),
                clientSecret = params[CLIENT_SECRET].orEmpty()
            )
        }
    }

    override fun validateParams(params: Map<String, String>): String? {
        val serviceAccountJson = params[SERVICE_ACCOUNT_JSON.name].orEmpty()
        if (serviceAccountJson.isNotBlank()) {
            return runCatching {
                HuaweiServiceAccountCredential.fromJson(serviceAccountJson)
            }.exceptionOrNull()?.let { "Service Account JSON 无效：${it.message}" }
        }
        if (params[CLIENT_ID.name].isNullOrBlank() || params[CLIENT_SECRET.name].isNullOrBlank()) {
            return "请选择 Service Account JSON 文件；旧版兼容模式则需要同时填写客户端ID和密钥"
        }
        return super.validateParams(params)
    }

    override suspend fun performUpload(file: File, apkInfo: ApkInfo, versionParams: VersionParams, progress: (Int) -> Unit) {
        connectClient.uploadApk(file, apkInfo, requireNotNull(auth), versionParams) {
            progress((it * 100).roundToInt())
        }
    }

    override suspend fun getMarketState(applicationId: String): MarketInfo {
        val appInfo = connectClient.getAppInfo(requireNotNull(auth), applicationId)
        AppLogger.info(channelName, "应用市场状态:${appInfo}")
        return appInfo.toAppState()
    }


    companion object {
        private val SERVICE_ACCOUNT_JSON = Param(
            "service_account_json",
            desc = "推荐：选择华为创建 Service Account 时自动下载的 private.json 凭证文件",
            type = ParmaType.TextFile("json", sensitive = true),
            required = false
        )
        private val CLIENT_ID = Param(
            "client_id",
            desc = "旧版兼容：API客户端的客户端ID（使用 Service Account 时留空）",
            required = false
        )
        private val CLIENT_SECRET = Param(
            "client_secret",
            desc = "旧版兼容：API客户端的密钥（使用 Service Account 时留空）",
            required = false
        )
    }

}
