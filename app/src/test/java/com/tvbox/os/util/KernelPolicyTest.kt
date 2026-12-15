package com.tvbox.os.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KernelPolicyTest {

    @Test
    fun schemeOf_handlesCaseAndMissingScheme() {
        assertEquals("rtmp", KernelPolicy.schemeOf("RTMP://1.2.3.4/live/x"))
        assertEquals("rtsp", KernelPolicy.schemeOf("rtsp://h:554/s"))
        assertEquals(null, KernelPolicy.schemeOf("/sdcard/a.mp4"))
        assertEquals(null, KernelPolicy.schemeOf(null))
    }

    @Test
    fun rtsp_alwaysRoutesToMpvWhenAvailable() {
        // Exo 未引入 RTSP 模块：即使 4KB 页、RTMP 库正常，也应交给 mpv
        assertTrue(
            KernelPolicy.shouldRouteToMpv(
                "rtsp://host/live", false, false, mpvAvailable = true, alreadyAutoSwitched = false
            )
        )
        // 已自动切过一次：不能再来回跳
        assertFalse(
            KernelPolicy.shouldRouteToMpv(
                "rtsp://host/live", false, false, mpvAvailable = true, alreadyAutoSwitched = true
            )
        )
        // mpv 不可用（老系统/原生库损坏）：留在 Exo 走友好报错，而不是循环跳转
        assertFalse(
            KernelPolicy.shouldRouteToMpv(
                "rtsp://host/live", false, false, mpvAvailable = false, alreadyAutoSwitched = false
            )
        )
    }

    @Test
    fun rtmp_routesOnlyWhenNativePathUnavailable() {
        val url = "rtmp://host/app/stream"
        // 普通 4KB 页且库正常：保持 Exo 既有路径
        assertFalse(
            KernelPolicy.shouldRouteToMpv(url, false, false, true, false)
        )
        // 16KB 页：librtmp-jni 无法加载，提前走 mpv
        assertTrue(
            KernelPolicy.shouldRouteToMpv(url, true, false, true, false)
        )
        // 历史已记录加载失败：同样走 mpv
        assertTrue(
            KernelPolicy.shouldRouteToMpv(url, false, true, true, false)
        )
        // 已自动切过：防循环
        assertFalse(
            KernelPolicy.shouldRouteToMpv(url, true, true, true, true)
        )
    }

    @Test
    fun httpSources_neverRoutedByPolicy() {
        assertFalse(
            KernelPolicy.shouldRouteToMpv(
                "https://host/a.m3u8", true, true, true, false
            )
        )
    }

    @Test
    fun rtmpLinkError_detectsDirectAndWrappedLinkFailures() {
        assertTrue(KernelPolicy.isRtmpLinkError(UnsatisfiedLinkError("dlopen failed: librtmp-jni.so")))

        val wrapped = RuntimeException(
            "open failed",
            UnsatisfiedLinkError("couldn't load library \"rtmp-jni\"")
        )
        assertTrue(KernelPolicy.isRtmpLinkError(wrapped))

        // 与 RTMP 无关的网络错误不能误判
        assertFalse(
            KernelPolicy.isRtmpLinkError(java.io.IOException("Connection refused"))
        )
        assertFalse(KernelPolicy.isRtmpLinkError(null))
    }
}
