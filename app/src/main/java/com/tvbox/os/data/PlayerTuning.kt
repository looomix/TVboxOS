package com.tvbox.os.data

/**
 * 播放器缓冲参数。
 *
 * ExoPlayer 的约束：minBufferMs 必须 >= bufferForPlaybackMs 与
 * bufferForPlaybackAfterRebufferMs，否则构建时直接抛 IllegalArgumentException。
 * 之前稳定档用了 5000/3000/6000，正好踩中这条，点播放就闪退。
 */
object PlayerTuning {

    fun bufferDurations(lowLatency: Boolean): IntArray = if (lowLatency) {
        intArrayOf(1_500, 10_000, 800, 1_200)
    } else {
        intArrayOf(15_000, 30_000, 3_000, 6_000)
    }

    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    fun loadControl(lowLatency: Boolean): androidx.media3.exoplayer.DefaultLoadControl {
        val d = bufferDurations(lowLatency)
        return androidx.media3.exoplayer.DefaultLoadControl.Builder()
            .setBufferDurationsMs(d[0], d[1], d[2], d[3])
            .build()
    }
}
