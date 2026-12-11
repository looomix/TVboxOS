package com.tvbox.os.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/**
 * 下载内容校验的单测：源站用 HTTP 200 返回网页/错误页/播放列表是常态，
 * 若不拦住就会出现「显示已完成、点了播不了」的假成功。
 */
class DownloadValidationTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private fun fileOf(bytes: ByteArray): File = tmp.newFile().apply { writeBytes(bytes) }

    private fun fakeMp4(size: Int = 4096): ByteArray {
        val b = ByteArray(size)
        byteArrayOf(0x00, 0x00, 0x00, 0x20).copyInto(b, 0)
        "ftypisom".toByteArray().copyInto(b, 4)
        return b
    }

    @Test
    fun `网页内容即使再大也判为不可用`() {
        val html = "<!DOCTYPE html><html><head><title>404</title></head><body>not found</body></html>"
            .toByteArray()
        val reason = Downloads.mediaRejectReason(fileOf(html), "text/html; charset=utf-8")
        assertNotNull(reason)
        assertEquals(true, reason!!.contains("网页"))
    }

    @Test
    fun `content-type 是 html 时直接拒绝`() {
        // 即使首字节不是 '<'，只要服务端声明是 html 也不能收
        val reason = Downloads.mediaRejectReason(fileOf(fakeMp4()), "text/html")
        assertNotNull(reason)
    }

    @Test
    fun `首字节是尖括号的假 mp4 被拒绝`() {
        val html = "<html><body>expired</body></html>".toByteArray()
        val reason = Downloads.mediaRejectReason(fileOf(html), null)
        assertNotNull(reason)
    }

    @Test
    fun `只有 m3u8 索引文本被拒绝`() {
        val m3u8 = "#EXTM3U\n#EXT-X-VERSION:3\n#EXTINF:9.0,\nseg1.ts\n".toByteArray()
        val reason = Downloads.mediaRejectReason(fileOf(m3u8), null)
        assertNotNull(reason)
    }

    @Test
    fun `空文件与超小文件被拒绝`() {
        assertNotNull(Downloads.mediaRejectReason(fileOf(ByteArray(0)), null))
        assertNotNull(Downloads.mediaRejectReason(fileOf(ByteArray(100)), null))
    }

    @Test
    fun `真实 mp4 头部通过校验`() {
        assertNull(Downloads.mediaRejectReason(fileOf(fakeMp4()), "video/mp4"))
    }

    @Test
    fun `无 content-type 的 TS 分片合并结果通过校验`() {
        val ts = ByteArray(4096) { i -> if (i % 188 == 0) 0x47 else 0x11 }
        assertNull(Downloads.mediaRejectReason(fileOf(ts), null))
    }
}
