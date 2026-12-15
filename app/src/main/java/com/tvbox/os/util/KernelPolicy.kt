package com.tvbox.os.util

/**
 * 特殊协议的内核路由策略（纯 Kotlin，便于单测）。
 *
 * - ExoPlayer 只内置 HTTP/本地文件等数据源；RTSP 工程未引入对应模块，必然无法播放，
 *   而 mpv/ffmpeg 内置 RTSP，因此只要 mpv 可用就直接路由过去。
 * - RTMP 在普通 4KB 页设备上由 media3-rtmp 自带的 librtmp-jni 提供（DefaultDataSource
 *   反射加载）；该 .so 未做 16KB 对齐，在 16KB 页内核或已记录加载失败的设备上，
 *   Exo 路径会抛 UnsatisfiedLinkError，此时改走自带 ffmpeg RTMP 协议且已 16KB
 *   对齐的 mpv 内核。普通设备保持原 Exo 路径，避免无谓改变既有行为。
 */
object KernelPolicy {

    private val RTSP_SCHEMES = setOf("rtsp", "rtspu")
    private val RTMP_SCHEMES = setOf("rtmp", "rtmpe", "rtmps", "rtmpt", "rtmpte", "rtmpts")

    /** 提取小写协议名；无协议头（如本地路径）返回 null */
    fun schemeOf(url: String?): String? {
        if (url.isNullOrBlank()) return null
        val idx = url.indexOf("://")
        if (idx <= 0) return null
        return url.substring(0, idx).trim().lowercase()
    }

    fun isRtmp(url: String?): Boolean = schemeOf(url) in RTMP_SCHEMES

    fun isRtsp(url: String?): Boolean = schemeOf(url) in RTSP_SCHEMES

    /**
     * 是否应在 Exo 起播前自动改走 mpv。
     *
     * @param is16KPage 当前系统页大小是否为 16KB（由 Android 层读取后传入）
     * @param rtmpBroken 历史上是否已确认 Exo 的 RTMP 原生库加载失败
     * @param mpvAvailable 本机 mpv 是否可用（系统版本 + 原生库未标记损坏）
     * @param alreadyAutoSwitched 本轮是否已自动切过内核，防止 Exo↔mpv 来回跳
     */
    fun shouldRouteToMpv(
        url: String?,
        is16KPage: Boolean,
        rtmpBroken: Boolean,
        mpvAvailable: Boolean,
        alreadyAutoSwitched: Boolean
    ): Boolean {
        if (!mpvAvailable || alreadyAutoSwitched) return false
        val scheme = schemeOf(url) ?: return false
        if (scheme in RTSP_SCHEMES) return true
        if (scheme in RTMP_SCHEMES) return is16KPage || rtmpBroken
        return false
    }

    /** 判断异常链里是否为 RTMP 原生库加载/链接失败 */
    fun isRtmpLinkError(throwable: Throwable?): Boolean {
        var t = throwable
        var depth = 0
        while (t != null && depth < 8) {
            if (t is UnsatisfiedLinkError) return true
            val msg = t.message.orEmpty().lowercase()
            if ((msg.contains("librtmp") || msg.contains("rtmp-jni") || msg.contains("rtmpclient")) &&
                (msg.contains("dlopen") || msg.contains("link") || msg.contains("library") ||
                    msg.contains("load") || msg.contains("align") || msg.contains("page"))
            ) {
                return true
            }
            t = t.cause
            depth++
        }
        return false
    }
}
