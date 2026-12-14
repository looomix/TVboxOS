package com.tvbox.os.data

/**
 * 播放器缓冲参数。
 *
 * ExoPlayer 的约束：minBufferMs 必须 >= bufferForPlaybackMs 与
 * bufferForPlaybackAfterRebufferMs，否则构建时直接抛 IllegalArgumentException。
 * 之前稳定档用了 5000/3000/6000，正好踩中这条，点播放就闪退。
 *
 * 现在分三档：省流（低延迟/流量敏感）、标准（默认）、稳定（弱网/老盒子）。
 */
object PlayerTuning {

    const val PROFILE_LOW_LATENCY = 0
    const val PROFILE_STANDARD = 1
    const val PROFILE_STABLE = 2

    fun bufferDurations(profile: Int): IntArray = when (profile) {
        PROFILE_LOW_LATENCY -> intArrayOf(2_000, 10_000, 1_000, 1_500)
        PROFILE_STABLE -> intArrayOf(30_000, 120_000, 5_000, 10_000)
        else -> intArrayOf(15_000, 30_000, 3_000, 6_000)
    }

    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    fun loadControl(profile: Int): androidx.media3.exoplayer.DefaultLoadControl {
        val d = bufferDurations(profile)
        return androidx.media3.exoplayer.DefaultLoadControl.Builder()
            .setBufferDurationsMs(d[0], d[1], d[2], d[3])
            .build()
    }
}
