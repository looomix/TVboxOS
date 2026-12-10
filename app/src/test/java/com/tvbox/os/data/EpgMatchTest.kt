package com.tvbox.os.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.text.SimpleDateFormat
import java.util.Locale

/** EPG 频道匹配：iptv-org 的 tvg-id 带 .地区@清晰度 后缀，XMLTV 里往往只有 CCTV10 */
class EpgMatchTest {

    private val xml = """
        <tv>
          <channel id="CCTV10"><display-name>CCTV10</display-name></channel>
          <programme channel="CCTV10" start="20261210003600 +0800" stop="20261210010600 +0800">
            <title lang="zh">味道-2026-213</title>
          </programme>
          <programme channel="CCTV10" start="20261210010600 +0800" stop="20261210014600 +0800">
            <title lang="zh">探索·发现</title>
          </programme>
        </tv>
    """.trimIndent()

    private fun t(s: String) = SimpleDateFormat("yyyyMMddHHmmss Z", Locale.US).parse(s)!!.time

    @Test
    fun `带地区与清晰度后缀的 tvg-id 也能匹配到节目表`() {
        Epg.apply(Epg.parse(xml))
        val ch = LiveChannel("CCTV-10 (720p)", "http://cdn/x.m3u8", tvgId = "CCTV10.cn@SD")
        val list = Epg.programmes(ch)
        assertEquals(2, list.size)
        assertEquals("味道-2026-213", Epg.currentTitle(list, t("20261210005000 +0800")))
        assertEquals("探索·发现", Epg.currentTitle(list, t("20261210012000 +0800")))
    }

    @Test
    fun `英文台名通过别名映射命中中文节目表`() {
        val cn = """
            <tv>
              <channel id="湖南卫视"><display-name>湖南卫视</display-name></channel>
              <programme channel="湖南卫视" start="20261210120000 +0800" stop="20261210130000 +0800">
                <title lang="zh">天天向上</title>
              </programme>
            </tv>
        """.trimIndent()
        Epg.apply(Epg.parse(cn))
        assertEquals("湖南卫视", Epg.alias("hunantv"))
        val ch = LiveChannel("Hunan TV (2160p)", "http://cdn/z.m3u8", tvgId = "HunanTV.cn@SD")
        val list = Epg.programmes(ch)
        assertEquals(1, list.size)
        assertEquals("天天向上", Epg.currentTitle(list, t("20261210122000 +0800")))
    }

    @Test
    fun `tvg-id 缺失时按频道名归一化匹配`() {
        Epg.apply(Epg.parse(xml))
        val byName = LiveChannel("CCTV10 高清", "http://cdn/y.m3u8")
        assertTrue(Epg.programmes(byName).isNotEmpty())
    }
}
