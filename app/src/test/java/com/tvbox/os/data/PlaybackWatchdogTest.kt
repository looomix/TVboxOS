package com.tvbox.os.data

import androidx.media3.common.C
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.net.ProtocolException

class PlaybackWatchdogTest {

    @Test
    fun `起播超过二十秒才判定超时`() {
        assertFalse(PlaybackWatchdog.startupTimedOut(19_000, ready = false))
        assertTrue(PlaybackWatchdog.startupTimedOut(20_000, ready = false))
        assertFalse(PlaybackWatchdog.startupTimedOut(60_000, ready = true))
    }

    @Test
    fun `直播起播九秒就判定超时`() {
        assertFalse(
            PlaybackWatchdog.startupTimedOut(
                8_000, ready = false, timeoutMs = PlaybackWatchdog.LIVE_STARTUP_TIMEOUT_MS
            )
        )
        assertTrue(
            PlaybackWatchdog.startupTimedOut(
                9_000, ready = false, timeoutMs = PlaybackWatchdog.LIVE_STARTUP_TIMEOUT_MS
            )
        )
        // 点播仍按 20s 判定，不被直播阈值带偏
        assertFalse(PlaybackWatchdog.startupTimedOut(9_000, ready = false))
    }

    @Test
    fun `位置十秒不动且仍在播才算卡死`() {
        assertFalse(PlaybackWatchdog.isStalled(9_000, ready = true, playing = true))
        assertTrue(PlaybackWatchdog.isStalled(10_000, ready = true, playing = true))
        assertFalse(PlaybackWatchdog.isStalled(30_000, ready = false, playing = true))
        assertFalse(PlaybackWatchdog.isStalled(30_000, ready = true, playing = false))
    }

    @Test
    fun `截断恢复只认 unexpected end of stream`() {
        val eof = ProtocolException("unexpected end of stream")
        assertTrue(HttpEofRecoveryDataSource.isRecoverableEof(eof))
        assertTrue(HttpEofRecoveryDataSource.isRecoverableEof(IOException(eof)))
        assertFalse(HttpEofRecoveryDataSource.isRecoverableEof(IOException("connection reset")))
        assertFalse(HttpEofRecoveryDataSource.isRecoverableEof(IOException()))
    }

    @Test
    fun `连续重连上限为三次`() {
        assertTrue(HttpEofRecoveryDataSource.canRecoverConsecutively(0))
        assertTrue(HttpEofRecoveryDataSource.canRecoverConsecutively(2))
        assertFalse(HttpEofRecoveryDataSource.canRecoverConsecutively(3))
    }

    @Test
    fun `剩余长度计算不会变成负数`() {
        assertEquals(C.LENGTH_UNSET.toLong(), HttpEofRecoveryDataSource.remainingLength(C.LENGTH_UNSET.toLong(), 10))
        assertEquals(90L, HttpEofRecoveryDataSource.remainingLength(100, 10))
        assertEquals(0L, HttpEofRecoveryDataSource.remainingLength(100, 120))
    }
}
