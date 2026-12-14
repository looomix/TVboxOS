package com.tvbox.os.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerTuningTest {

    private fun assertValid(profile: Int) {
        val d = PlayerTuning.bufferDurations(profile)
        assertEquals(4, d.size)
        assertTrue("minBuffer 必须不小于起播缓冲", d[0] >= d[2])
        assertTrue("minBuffer 必须不小于重缓冲起播", d[0] >= d[3])
        assertTrue("maxBuffer 必须不小于 minBuffer", d[1] >= d[0])
        // 真正触发过线上闪退的构造，必须不再抛异常
        PlayerTuning.loadControl(profile)
    }

    @Test
    fun `标准档缓冲参数满足 ExoPlayer 约束`() {
        assertValid(PlayerTuning.PROFILE_STANDARD)
    }

    @Test
    fun `低延迟档缓冲参数满足 ExoPlayer 约束`() {
        assertValid(PlayerTuning.PROFILE_LOW_LATENCY)
    }

    @Test
    fun `稳定档缓冲参数满足 ExoPlayer 约束`() {
        assertValid(PlayerTuning.PROFILE_STABLE)
    }

    @Test
    fun `未知档位回落到标准档`() {
        val fallback = PlayerTuning.bufferDurations(99)
        val standard = PlayerTuning.bufferDurations(PlayerTuning.PROFILE_STANDARD)
        assertEquals(standard.toList(), fallback.toList())
    }
}
