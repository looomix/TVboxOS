package com.tvbox.os.data

/**
 * 观看链路的两个超时阈值（纯逻辑，方便单测）。
 *
 * - 起播：prepare 之后迟迟进不到 READY，多半是坏源/被墙/服务端不响应；
 * - 卡死：已经 READY 且显示在播，但播放位置和缓冲都不再前进（解码器或网络挂住）。
 */
object PlaybackWatchdog {

    /** 起播最长等待；超过就同源重连一次，再不行换源 */
    const val STARTUP_TIMEOUT_MS = 20_000L

    /** 位置与缓冲都不动超过这个时间，判定卡死 */
    const val STALL_WINDOW_MS = 10_000L

    fun startupTimedOut(elapsedMs: Long, ready: Boolean): Boolean =
        !ready && elapsedMs >= STARTUP_TIMEOUT_MS

    fun isStalled(unchangedMs: Long, ready: Boolean, playing: Boolean): Boolean =
        ready && playing && unchangedMs >= STALL_WINDOW_MS
}
