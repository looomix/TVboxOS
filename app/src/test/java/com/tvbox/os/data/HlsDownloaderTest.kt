package com.tvbox.os.data

import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.util.concurrent.TimeUnit

class HlsDownloaderTest {

    private lateinit var server: MockWebServer
    private lateinit var client: OkHttpClient
    private val ua = "TVboxOS-Test"

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        client = OkHttpClient.Builder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(5, TimeUnit.SECONDS)
            .build()
    }

    @After
    fun tearDown() {
        runCatching { server.shutdown() }
    }

    private fun fb(body: String) = MockResponse().setBody(body)

    @Test
    fun `解析媒体播放列表并合并分片`() = runBlocking {
        val base = server.url("/v/index.m3u8")
        server.enqueue(
            fb(
                """
                #EXTM3U
                #EXT-X-VERSION:3
                #EXT-X-TARGETDURATION:4
                #EXT-X-MEDIA-SEQUENCE:0
                #EXTINF:4.0,
                seg0.ts
                #EXTINF:4.0,
                seg1.ts
                #EXTINF:4.0,
                seg2.ts
                #EXT-X-ENDLIST
                """.trimIndent()
            )
        )
        server.enqueue(fb("AAAA"))
        server.enqueue(fb("BBBB"))
        server.enqueue(fb("CCCC"))

        val out = File.createTempFile("hls_test_", ".ts")
        try {
            var lastDone = -1L
            var lastTotal = -1L
            HlsDownloader.download(client, base.toString(), out, ua) { done, total ->
                lastDone = done; lastTotal = total
            }
            val content = out.readText()
            assertEquals("分片应按顺序拼接", "AAAABBBBCCCC", content)
            assertEquals("总片数应为 3", 3L, lastTotal)
            assertEquals("最终完成片数应为 3", 3L, lastDone)
            // 请求顺序：m3u8 + 3 个分片
            assertEquals(4, server.requestCount)
        } finally {
            out.delete()
        }
    }

    @Test
    fun `主播放列表挑选最高码率子流`() = runBlocking {
        val base = server.url("/v/master.m3u8")
        server.enqueue(
            fb(
                """
                #EXTM3U
                #EXT-X-STREAM-INF:BANDWIDTH=800000,RESOLUTION=1280x720
                low/index.m3u8
                #EXT-X-STREAM-INF:BANDWIDTH=2500000,RESOLUTION=1920x1080
                high/index.m3u8
                """.trimIndent()
            )
        )
        // high/index.m3u8 被选中后的媒体播放列表
        server.enqueue(
            fb(
                """
                #EXTM3U
                #EXTINF:4.0,
                part0.ts
                #EXT-X-ENDLIST
                """.trimIndent()
            )
        )
        server.enqueue(fb("HIGH"))

        val out = File.createTempFile("hls_master_", ".ts")
        try {
            HlsDownloader.download(client, base.toString(), out, ua) { _, _ -> }
            assertEquals("应下载高码率子流的分片", "HIGH", out.readText())
            // 第一个请求是 master
            val first = server.takeRequest()
            assertTrue(first.path!!.endsWith("master.m3u8"))
        } finally {
            out.delete()
        }
    }

    @Test
    fun `识别 m3u8 地址`() = runBlocking {
        assertTrue(HlsDownloader.looksLikeHls(client, "https://x/y/index.m3u8?token=1", ua))
        assertTrue(HlsDownloader.looksLikeHls(client, "https://x/y/INDEX.M3U8", ua))
    }
}
