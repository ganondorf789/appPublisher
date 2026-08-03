package com.xigong.xiaozhuan.channel.huawei

import com.xigong.xiaozhuan.MoshiFactory
import com.xigong.xiaozhuan.channel.MarketInfo
import com.xigong.xiaozhuan.channel.ReviewState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class HWAppInfoRespTest {

    private val adapter = MoshiFactory.getAdapter<HWAppInfoResp>()

    @Test
    fun parsesCurrentHuaweiResponseWithOnlyOnShelfVersion() {
        val response = requireNotNull(
            adapter.fromJson(
                """{
                    "ret":{"code":0,"msg":"success"},
                    "appInfo":{
                        "releaseState":0,
                        "onShelfVersionCode":102,
                        "onShelfVersionNumber":"1.0.2"
                    }
                }""".trimIndent()
            )
        )

        assertEquals(
            MarketInfo(ReviewState.Online, lastVersion = MarketInfo.Version(102, "1.0.2")),
            response.appInfo.toAppState()
        )
    }

    @Test
    fun prefersCurrentVersionWhileReviewing() {
        val response = requireNotNull(
            adapter.fromJson(
                """{
                    "ret":{"code":0,"msg":"success"},
                    "appInfo":{
                        "releaseState":4,
                        "versionCode":103,
                        "versionNumber":"1.0.3",
                        "onShelfVersionCode":102,
                        "onShelfVersionNumber":"1.0.2"
                    }
                }""".trimIndent()
            )
        )

        assertEquals(
            MarketInfo(ReviewState.UnderReview, lastVersion = MarketInfo.Version(103, "1.0.3")),
            response.appInfo.toAppState()
        )
    }

    @Test
    fun acceptsResponseWithoutAnyVersion() {
        val response = requireNotNull(
            adapter.fromJson(
                """{
                    "ret":{"code":0,"msg":"success"},
                    "appInfo":{"releaseState":7}
                }""".trimIndent()
            )
        )

        assertNull(response.appInfo.toAppState().lastVersion)
    }
}
