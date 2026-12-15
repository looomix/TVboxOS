package com.tvbox.os.data

/**
 * 观看链路的两个超时阈值（纯逻辑，方便单测）。
 *
 * - 起播：prepare 之后迟迟进不到 READY，多半是坏源/被墙/服务端不响应；
 * - 卡死：已经 READY 且显示在播，但播放位置和缓冲都不再前进（解码器或网络挂住）。
 */
object PlaybackWatchdog {

    /** 点播起播最长等待；超过就同源重连一次，再不行换源 */
    const val STARTUP_TIMEOUT_MS = 20_000L

    /**
     * 直播起播最长等待。
     * 直播源里死链很多，20s 会让用户在「正在连接」上干等，9s 足够正常源出画，
     * 超时后先同源重连一次，仍失败就换台/换备用地址。
     */
    const val LIVE_STARTUP_TIMEOUT_MS = 9_000L

    /** 位置与缓冲都不动超过这个时间，判定卡死 */
    const val STALL_WINDOW_MS = 10_000L

    fun startupTimedOut(
        elapsedMs: Long,
        ready: Boolean,
        timeoutMs: Long = STARTUP_TIMEOUT_MS
    ): Boolean = !ready && elapsedMs >= timeoutMs

    fun isStalled(unchangedMs: Long, ready: Boolean, playing: Boolean): Boolean =
        ready && playing && unchangedMs >= STALL_WINDOW_MS
}
