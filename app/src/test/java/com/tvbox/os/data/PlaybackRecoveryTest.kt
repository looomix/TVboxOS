package com.tvbox.os.data

import androidx.media3.common.PlaybackException
import org.junit.Assert.assertEquals
import org.junit.Test

class PlaybackRecoveryTest {

    private fun decide(
        code: Int,
        retries: Int = 0,
        maxRetries: Int = 1,
        kernel: Boolean = false,
        otherSource: Boolean = true
    ) = PlaybackRecovery.decide(
        PlaybackRecovery.kindOf(code), retries, maxRetries, kernel, otherSource
    )

    @Test
    fun `网络错误先原地重试再换源`() {
        val code = PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED
        assertEquals(PlaybackRecovery.Kind.NETWORK, PlaybackRecovery.kindOf(code))
        assertEquals(PlaybackRecovery.Action.RETRY_SAME, decide(code, retries = 0))
        assertEquals(PlaybackRecovery.Action.SWITCH_SOURCE, decide(code, retries = 1))
    }

    @Test
    fun `没有其它线路时网络错误最终交给用户`() {
        assertEquals(
            PlaybackRecovery.Action.FATAL,
            decide(
                PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
                retries = 1,
                otherSource = false
            )
        )
    }

    @Test
    fun `解码失败优先切内核`() {
        val code = PlaybackException.ERROR_CODE_DECODING_FAILED
        assertEquals(PlaybackRecovery.Kind.DECODER, PlaybackRecovery.kindOf(code))
        assertEquals(PlaybackRecovery.Action.SWITCH_KERNEL, decide(code, kernel = true))
        assertEquals(PlaybackRecovery.Action.SWITCH_SOURCE, decide(code, kernel = false))
    }

    @Test
    fun `解析失败直接换源且不原地重连`() {
        val code = PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED
        assertEquals(PlaybackRecovery.Kind.PARSING, PlaybackRecovery.kindOf(code))
        assertEquals(PlaybackRecovery.Action.SWITCH_SOURCE, decide(code))
        assertEquals(false, PlaybackRecovery.canRetrySameSource(PlaybackRecovery.Kind.PARSING))
        assertEquals(true, PlaybackRecovery.canRetrySameSource(PlaybackRecovery.Kind.NETWORK))
    }

    @Test
    fun `DRM 与输出错误不重试`() {
        assertEquals(
            PlaybackRecovery.Action.FATAL,
            decide(PlaybackException.ERROR_CODE_DRM_SCHEME_UNSUPPORTED)
        )
        assertEquals(
            PlaybackRecovery.Kind.DRM,
            PlaybackRecovery.kindOf(PlaybackException.ERROR_CODE_DRM_SCHEME_UNSUPPORTED)
        )
        assertEquals(PlaybackRecovery.Kind.OUTPUT, PlaybackRecovery.kindOf(5001))
        assertEquals(PlaybackRecovery.Action.FATAL, decide(5001))
    }

    @Test
    fun `HTTP 状态码按本地源处理`() {
        assertEquals(
            PlaybackRecovery.Kind.LOCAL,
            PlaybackRecovery.kindOf(PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS)
        )
    }
}
