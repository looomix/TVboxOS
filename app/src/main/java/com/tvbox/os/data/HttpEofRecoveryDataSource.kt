package com.tvbox.os.data

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener
import java.io.IOException
import java.net.ProtocolException
import java.util.Locale

/**
 * 固定长度 HTTP 响应被服务端提前掐断时，从「已读字节」处重开连接。
 *
 * 很多 CDN 对单个连接有 30/60 秒上限，长视频正好会在中途收到
 * ProtocolException: unexpected end of stream，Exo 会把它当致命错误。
 * 这里只限制「连续」重连次数：读到数据就清零，避免一次抖动耗光额度。
 */
@OptIn(UnstableApi::class)
class HttpEofRecoveryDataSource(private val upstream: DataSource) : DataSource {

    private var spec: DataSpec? = null
    private var bytesRead = 0L
    private var consecutiveReconnects = 0

    override fun addTransferListener(transferListener: TransferListener) {
        upstream.addTransferListener(transferListener)
    }

    override fun open(dataSpec: DataSpec): Long {
        spec = dataSpec
        bytesRead = 0
        consecutiveReconnects = 0
        return upstream.open(dataSpec)
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        while (true) {
            try {
                val read = upstream.read(buffer, offset, length)
                if (read > 0) {
                    bytesRead += read
                    consecutiveReconnects = 0
                }
                return read
            } catch (error: IOException) {
                if (!isRecoverableEof(error) || !canRecoverConsecutively(consecutiveReconnects) || spec == null) {
                    throw error
                }
                consecutiveReconnects++
                reconnectAtCurrentPosition()
            }
        }
    }

    override fun getUri(): Uri? = upstream.uri

    override fun getResponseHeaders(): Map<String, List<String>> = upstream.responseHeaders

    override fun close() {
        spec = null
        bytesRead = 0
        consecutiveReconnects = 0
        upstream.close()
    }

    private fun reconnectAtCurrentPosition() {
        runCatching { upstream.close() }
        val current = spec ?: return
        val remaining = remainingLength(current.length, bytesRead)
        val retrySpec = if (remaining == C.LENGTH_UNSET.toLong()) {
            current.subrange(bytesRead)
        } else {
            current.subrange(bytesRead, remaining)
        }
        upstream.open(retrySpec)
        PlaybackLog.log("eof", "响应被截断，已从 ${retrySpec.position} 字节重连（第 $consecutiveReconnects 次）")
    }

    class Factory(private val upstreamFactory: DataSource.Factory) : DataSource.Factory {
        override fun createDataSource(): DataSource =
            HttpEofRecoveryDataSource(upstreamFactory.createDataSource())
    }

    companion object {
        /** 只限制连续次数；有进展就清零，长片可以多次自愈 */
        const val MAX_CONSECUTIVE_RECONNECTS = 3

        fun remainingLength(requestedLength: Long, bytesRead: Long): Long {
            if (requestedLength == C.LENGTH_UNSET.toLong()) return C.LENGTH_UNSET.toLong()
            return (requestedLength - bytesRead.coerceAtLeast(0L)).coerceAtLeast(0L)
        }

        fun isRecoverableEof(error: Throwable): Boolean {
            var current: Throwable? = error
            while (current != null) {
                val message = current.message
                if (current is ProtocolException && message != null &&
                    message.lowercase(Locale.ROOT).contains("unexpected end of stream")
                ) return true
                current = current.cause
            }
            return false
        }

        fun canRecoverConsecutively(consecutiveReconnects: Int): Boolean =
            consecutiveReconnects >= 0 && consecutiveReconnects < MAX_CONSECUTIVE_RECONNECTS
    }
}
