package com.tvbox.os.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SubtitleTest {

    private val srt = """
        1
        00:00:01,000 --> 00:00:03,500
        <i>第一句</i>

        2
        00:00:04,000 --> 00:00:06,000
        第二句
        换行

        3
        00:00:06,000 --> 00:00:08,000
        {\an8}顶部字幕
    """.trimIndent()

    @Test
    fun `解析 SRT`() {
        val cues = Subtitle.parse(srt)
        assertEquals(3, cues.size)
        assertEquals(1000L, cues[0].start)
        assertEquals(3500L, cues[0].end)
        assertEquals("第一句", cues[0].text)
        assertEquals("第二句\n换行", cues[1].text)
        assertEquals("顶部字幕", cues[2].text)
    }

    @Test
    fun `解析 ASS`() {
        val ass = """
            [Events]
            Format: Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text
            Dialogue: 0,0:00:02.50,0:00:05.00,Default,,0,0,0,,{\an8}你好\N世界
        """.trimIndent()
        val cues = Subtitle.parse(ass)
        assertEquals(1, cues.size)
        assertEquals(2500L, cues[0].start)
        assertEquals("你好\n世界", cues[0].text)
    }

    @Test
    fun `WebVTT 也能读`() {
        val vtt = """
            WEBVTT

            00:01.000 --> 00:03.000
            短格式
        """.trimIndent()
        val cues = Subtitle.parse(vtt)
        assertEquals(1, cues.size)
        assertEquals(1000L, cues[0].start)
    }

    @Test
    fun `按时间取字幕`() {
        val cues = Subtitle.parse(srt)
        assertEquals("第一句", Subtitle.cueAt(cues, 2000))
        assertEquals("", Subtitle.cueAt(cues, 3900))
        assertEquals("第二句\n换行", Subtitle.cueAt(cues, 5000))
        assertEquals("", Subtitle.cueAt(cues, 9000))
    }

    @Test
    fun `GBK 字幕能解码`() {
        val text = "中文字幕"
        val bytes = text.toByteArray(charset("GBK"))
        assertEquals(text, Subtitle.decode(bytes))
        assertEquals(text, Subtitle.decode(text.toByteArray(Charsets.UTF_8)))
    }

    @Test
    fun `推断同目录字幕`() {
        val list = Subtitle.sidecars("https://a.com/x/EP01.mp4?token=1")
        assertEquals(listOf("https://a.com/x/EP01.srt", "https://a.com/x/EP01.ass", "https://a.com/x/EP01.vtt"), list)
        assertTrue(Subtitle.sidecars("https://a.com/live").isEmpty())
    }

    @Test
    fun `乱文本不抛异常`() {
        assertTrue(Subtitle.parse("随便写点什么").isEmpty())
        assertEquals("", Subtitle.cueAt(emptyList(), 0))
    }
}
