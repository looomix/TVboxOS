package com.tvbox.os.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EpgTest {

    private val xmltv = """
        <?xml version="1.0" encoding="UTF-8"?>
        <tv>
          <programme start="20241208180000 +0800" stop="20241208190000 +0800" channel="cctv1">
            <title lang="zh">新闻联播</title>
          </programme>
          <programme start="20241208190000 +0800" stop="20241208200000 +0800" channel="cctv1">
            <title>焦点访谈</title>
          </programme>
          <programme start="20241208180000 +0800" stop="20241208190000 +0800" channel="hunan">
            <title>快乐大本营</title>
          </programme>
          <programme channel="broken"><title>缺时间</title></programme>
        </tv>
    """.trimIndent()

    @Test
    fun `解析节目单并排序`() {
        val map = Epg.parse(xmltv)
        assertEquals(2, map.size)
        assertEquals(2, map["cctv1"]!!.size)
        assertEquals("新闻联播", map["cctv1"]!![0].title)
        assertEquals("焦点访谈", map["cctv1"]!![1].title)
        assertTrue(map["cctv1"]!![0].stop > map["cctv1"]!![0].start)
    }

    @Test
    fun `按时间取正在播`() {
        val list = Epg.parse(xmltv)["cctv1"]!!
        val t0 = list[0].start + 60_000
        assertEquals("新闻联播", Epg.currentTitle(list, t0))
        val t1 = list[1].start + 60_000
        assertEquals("焦点访谈", Epg.currentTitle(list, t1))
        assertEquals("", Epg.currentTitle(list, list[1].stop + 60_000))
    }

    @Test
    fun `坏节目单不崩溃`() {
        assertTrue(Epg.parse("").isEmpty())
        assertTrue(Epg.parse("<tv><programme>乱码</programme></tv>").isEmpty())
    }
}
