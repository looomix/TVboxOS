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
    fun `时间轴裁剪跨界节目`() {
        val list = Epg.parse(xmltv)["cctv1"]!!
        val from = list[0].start + 30 * 60_000L
        val to = list[1].start + 30 * 60_000L
        val cut = Epg.slice(list, from, to)
        assertEquals(2, cut.size)
        assertEquals(from, cut[0].start)
        assertEquals(list[0].stop, cut[0].stop)
        assertEquals(to, cut[1].stop)
        assertTrue(Epg.slice(list, list[1].stop, list[1].stop + 60_000).isEmpty())
    }

    @Test
    fun `坏节目单不崩溃`() {
        assertTrue(Epg.parse("").isEmpty())
        assertTrue(Epg.parse("<tv><programme>乱码</programme></tv>").isEmpty())
    }

    @Test
    fun `数字型 channel id 也能映射到 display-name 台名`() {
        // epg.pw 这类源的 channel id 是数字编号，台名只在 <channel><display-name> 里
        val xml = """
            <tv>
              <channel id="539631"><display-name lang="CN">CCTV-1</display-name></channel>
              <programme start="20241208180000 +0800" stop="20241208190000 +0800" channel="539631">
                <title>新闻联播</title>
              </programme>
            </tv>
        """.trimIndent()
        val table = Epg.parse(xml)
        assertEquals(1, table.size)
        assertTrue("节目应挂到台名下，而不是数字 id", table.containsKey("CCTV-1"))
        assertEquals("新闻联播", table["CCTV-1"]?.firstOrNull()?.title)
    }

    @Test
    fun `时区带冒号与不带冒号解析结果一致`() {
        val noColon = """
            <tv><programme start="20241208180000 +0800" stop="20241208190000 +0800" channel="c1">
            <title>A</title></programme></tv>
        """.trimIndent()
        val withColon = """
            <tv><programme start="20241208180000 +08:00" stop="20241208190000 +08:00" channel="c1">
            <title>A</title></programme></tv>
        """.trimIndent()
        val a = Epg.parse(noColon)["c1"]!!.first().start
        val b = Epg.parse(withColon)["c1"]!!.first().start
        assertEquals("+08:00 与 +0800 必须解析为同一时刻，否则节目整体偏移 8 小时", a, b)
    }
}
