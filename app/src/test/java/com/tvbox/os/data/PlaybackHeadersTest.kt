package com.tvbox.os.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackHeadersTest {

    @Test
    fun `管道参数拆出地址与请求头`() {
        val p = PlaybackHeaders.parse(
            "http://cdn.example.com/a.mp4|Referer=http://site.example/|User-Agent=Mozilla/5.0"
        )
        assertEquals("http://cdn.example.com/a.mp4", p.url)
        assertEquals("http://site.example/", p.headers["Referer"])
        assertEquals("Mozilla/5.0", p.headers["User-Agent"])
    }

    @Test
    fun `管道参数支持与号分隔`() {
        val p = PlaybackHeaders.parse(
            "https://cdn.example.com/a.m3u8|Referer=https://site.example/&User-Agent=okhttp"
        )
        assertEquals("https://cdn.example.com/a.m3u8", p.url)
        assertEquals("https://site.example/", p.headers["Referer"])
        assertEquals("okhttp", p.headers["User-Agent"])
    }

    @Test
    fun `EXTVLCOPT 头被抽出且不留在地址里`() {
        val p = PlaybackHeaders.parse(
            "#EXTVLCOPT:http-user-agent=Mozilla/5.0\n#EXTVLCOPT:http-referer=http://site.example/\nhttp://cdn.example.com/live.m3u8"
        )
        assertEquals("http://cdn.example.com/live.m3u8", p.url)
        assertEquals("Mozilla/5.0", p.headers["User-Agent"])
        assertEquals("http://site.example/", p.headers["Referer"])
    }

    @Test
    fun `普通地址没有请求头`() {
        val p = PlaybackHeaders.parse("http://cdn.example.com/b.mp4?token=abc")
        assertEquals("http://cdn.example.com/b.mp4?token=abc", p.url)
        assertTrue(p.headers.isEmpty())
    }

    @Test
    fun `频道头与地址头合并时地址优先`() {
        val channel = LiveChannel(
            "CCTV1", "http://a/live.m3u8", group = "", logo = "", tvgId = "",
            ua = "频道UA", referer = "http://channel/ref"
        )
        val p = PlaybackHeaders.forChannel(channel, "http://a/live.m3u8|User-Agent=地址UA")
        assertEquals("地址UA", p.headers["User-Agent"])
        assertEquals("http://channel/ref", p.headers["Referer"])
        assertFalse(p.headers.containsKey("Cookie"))
    }

    @Test
    fun `缺失字段不会抛异常`() {
        val p = PlaybackHeaders.parse("   ")
        assertEquals("", p.url)
        assertTrue(p.headers.isEmpty())
    }
}
