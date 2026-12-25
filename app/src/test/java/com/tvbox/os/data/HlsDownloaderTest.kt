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
        HlsDownloader.clearKeyCache()
        runCatching { server.shutdown() }
    }

    @Test
    fun `AES128 多个分片只请求一次密钥`() = runBlocking {
        HlsDownloader.clearKeyCache()
        val keyBytes = ByteArray(16) { it.toByte() }
        val iv = ByteArray(16)
        val cipher = javax.crypto.Cipher.getInstance("AES/CBC/PKCS5Padding")
        cipher.init(
            javax.crypto.Cipher.ENCRYPT_MODE,
            javax.crypto.spec.SecretKeySpec(keyBytes, "AES"),
            javax.crypto.spec.IvParameterSpec(iv)
        )
        val encrypted = cipher.doFinal("FRAME".toByteArray())

        val base = server.url("/v/index.m3u8")
        server.enqueue(
            fb(
                """
                #EXTM3U
                #EXT-X-VERSION:3
                #EXT-X-TARGETDURATION:4
                #EXT-X-MEDIA-SEQUENCE:0
                #EXT-X-KEY:METHOD=AES-128,URI="key.bin",IV=0x00000000000000000000000000000000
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
        // 分片是边下边解密：seg0 下载后立即取 key，后续分片复用缓存
        server.enqueue(MockResponse().setBody(okio.Buffer().write(encrypted))) // seg0
        server.enqueue(MockResponse().setBody(okio.Buffer().write(keyBytes)))   // key（仅一次）
        server.enqueue(MockResponse().setBody(okio.Buffer().write(encrypted))) // seg1
        server.enqueue(MockResponse().setBody(okio.Buffer().write(encrypted))) // seg2

        val out = File.createTempFile("hls_keycache_", ".ts")
        try {
            HlsDownloader.download(client, base.toString(), out, ua) { _, _ -> }
            // 1 播放列表 + 3 分片 + 1 密钥 = 5；若未缓存密钥会是 7
            assertEquals("密钥应只请求一次", 5, server.requestCount)
        } finally {
            out.delete()
        }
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

    @Test
    fun `AES128 相对密钥 URI 能正确解密分片`() = runBlocking {
        // 16 字节密钥 + 全零 IV，验证相对路径密钥按媒体播放列表地址解析，且密文被真正解密
        val keyBytes = ByteArray(16) { it.toByte() }
        val iv = ByteArray(16)
        val plain = "SECRET-FRAME".toByteArray()
        val cipher = javax.crypto.Cipher.getInstance("AES/CBC/PKCS5Padding")
        cipher.init(
            javax.crypto.Cipher.ENCRYPT_MODE,
            javax.crypto.spec.SecretKeySpec(keyBytes, "AES"),
            javax.crypto.spec.IvParameterSpec(iv)
        )
        val encrypted = cipher.doFinal(plain)

        val base = server.url("/v/index.m3u8")
        // 播放列表用相对密钥 URI（key.bin）与相对分片（seg0.ts），IV 用媒体序列号
        server.enqueue(
            fb(
                """
                #EXTM3U
                #EXT-X-VERSION:3
                #EXT-X-TARGETDURATION:4
                #EXT-X-MEDIA-SEQUENCE:0
                #EXT-X-KEY:METHOD=AES-128,URI="key.bin",IV=0x00000000000000000000000000000000
                #EXTINF:4.0,
                seg0.ts
                #EXT-X-ENDLIST
                """.trimIndent()
            )
        )
        // 请求顺序：master 播放列表 → 先取分片 seg0，解密时才取 key.bin
        server.enqueue(MockResponse().setBody(okio.Buffer().write(encrypted)))
        // 关键：密钥请求的路径应是 /v/key.bin（相对播放列表目录），而不是错误地以 key 自身为 base
        server.enqueue(MockResponse().setBody(okio.Buffer().write(keyBytes)))

        val out = File.createTempFile("hls_aes_", ".ts")
        try {
            HlsDownloader.download(client, base.toString(), out, ua) { _, _ -> }
            assertEquals("分片应被 AES 解密成明文", "SECRET-FRAME", out.readText())
            server.takeRequest(1, java.util.concurrent.TimeUnit.SECONDS) // master
            server.takeRequest(1, java.util.concurrent.TimeUnit.SECONDS) // seg0.ts
            val keyPath = server.takeRequest(1, java.util.concurrent.TimeUnit.SECONDS)?.path
            assertEquals("相对密钥 URI 必须按播放列表目录解析", "/v/key.bin", keyPath)
        } finally {
            out.delete()
        }
    }

    @Test
    fun `索引残留但成品文件不在时从头下载且进度与已写分片一致`() = runBlocking {
        // 复现：有 .segidx（旧进度 2）但成品文件已不存在 → 只能从头下；
        // 第 1 个分片写完时进度必须记成 1，而不是 2+1=3（否则下次续传会整段漏分片）
        val base = server.url("/v/index.m3u8")
        server.enqueue(
            fb(
                """
                #EXTM3U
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
        server.enqueue(fb("AA"))
        server.enqueue(fb("BB"))
        server.enqueue(fb("CC"))

        val out = File.createTempFile("hls_segidx_", ".ts")
        out.delete()
        val idx = File(out.parentFile, out.name + ".segidx")
        idx.writeText("2")
        var calls = 0
        try {
            try {
                HlsDownloader.download(client, base.toString(), out, ua) { _, _ ->
                    calls++
                    // 第 1 次是开头的 onProgress(0, total)，第 2 次才是第 1 个分片写完
                    if (calls == 2) throw kotlinx.coroutines.CancellationException("测试中断")
                }
                throw AssertionError("应当在第 1 个分片后中断")
            } catch (e: kotlinx.coroutines.CancellationException) {
                // 预期中断
            }
            assertEquals("中断时索引必须等于真实已写分片数", "1", idx.readText().trim())
        } finally {
            out.delete()
            idx.delete()
        }
    }
}
