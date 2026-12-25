package com.tvbox.os.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CmsParserTest {

    private val xmlSite = Site("x", "XML站", 0, "http://x/api.php")
    private val jsonSite = Site("j", "JSON站", 1, "http://j/api.php")

    private val listXml = """
        <?xml version="1.0" encoding="utf-8"?>
        <rss version="5.1"><list page="1" pagecount="3" pagesize="20" recordcount="55">
          <video>
            <id>1001</id><tid>1</tid><name><![CDATA[测试电影 & 花絮]]></name>
            <type>动作片</type><pic>//img.example.com/1.jpg</pic>
            <lang>国语</lang><area>大陆</area><year>2024</year>
            <note><![CDATA[HD全集]]></note>
          </video>
          <video>
            <id>1002</id><name>第二部</name><pic>https://img.example.com/2.jpg</pic>
            <note>更新至 12 集</note><year>2023</year><area>美国</area><type>美剧</type>
          </video>
        </list></rss>
    """.trimIndent()

    private val detailXml = """
        <?xml version="1.0" encoding="utf-8"?>
        <rss version="5.1"><list page="1" pagecount="1" recordcount="1">
          <video>
            <id>1001</id><name><![CDATA[测试电影]]></name><pic>http://img.example.com/1.jpg</pic>
            <des><![CDATA[<p>第一段剧情</p><br/>第二段 &amp; 结尾</des>
            <director>张三</director><actor>李四,王五</actor>
            <vod_play_from>${'$'}${'$'}${'$'}ffm3u8${'$'}${'$'}${'$'}hls${'$'}${'$'}${'$'}</vod_play_from>
            <dd flag="ffm3u8"><![CDATA[第01集${'$'}http://a.example.com/1.m3u8#第02集${'$'}http://a.example.com/2.m3u8#]]></dd>
            <dd flag="hls"><![CDATA[正片${'$'}http://b.example.com/0.m3u8]]></dd>
          </video>
        </list></rss>
    """.trimIndent()

    private val listJson = """
        {"code":1,"msg":"ok","page":1,"pagecount":5,"limit":"20","total":97,
         "class":[{"type_id":1,"type_name":"电影"},{"type_id":2,"type_name":"电视剧"}],
         "list":[
           {"vod_id":1,"vod_name":"JSON 电影","vod_pic":"//img.example.com/j1.jpg","vod_remarks":"BD","vod_year":"2024","vod_area":"大陆","vod_class":"动作"},
           {"vod_id":2,"vod_name":"JSON 剧集","vod_pic":"https://img.example.com/j2.jpg","vod_remarks":"更新至8集"}
         ]}
    """.trimIndent()

    private val detailJson = """
        {"code":1,"list":[{"vod_id":1,"vod_name":"JSON 电影","vod_pic":"http://img.example.com/j1.jpg",
         "vod_content":"<p>简介一</p>","vod_director":"导演A","vod_actor":"演员B",
         "vod_play_from":"ffm3u8$$${'$'}hls","vod_play_url":"第1集${'$'}http://c/1.m3u8#第2集${'$'}http://c/2.m3u8$$${'$'}正片${'$'}http://d/0.m3u8"}]}
    """.trimIndent()

    @Test
    fun `xml 列表分页与字段`() {
        val page = CmsParser.xmlList(listXml, xmlSite, 1)
        assertEquals(2, page.items.size)
        assertEquals(3, page.pageCount)
        val first = page.items[0]
        assertEquals("1001", first.id)
        assertEquals("测试电影 & 花絮", first.name)
        assertEquals("https://img.example.com/1.jpg", first.pic)
        assertEquals("HD全集", first.remarks)
        assertEquals("2024", first.year)
        assertEquals("动作片", first.typeName)
    }

    @Test
    fun `xml 详情多线路与选集`() {
        val d = CmsParser.xmlDetail(detailXml, xmlSite, "1001")
        assertNotNull(d)
        d!!
        assertEquals("测试电影", d.vod.name)
        assertEquals(2, d.lines.size)
        assertEquals("ffm3u8", d.lines[0].name)
        assertEquals(2, d.lines[0].episodes.size)
        assertEquals("第01集", d.lines[0].episodes[0].name)
        assertEquals("http://a.example.com/1.m3u8", d.lines[0].episodes[0].url)
        assertTrue(d.content.contains("第一段剧情"))
        assertTrue(d.content.contains("第二段 & 结尾"))
        assertEquals("张三", d.director)
    }

    @Test
    fun `json 列表与详情`() {
        val page = CmsParser.jsonList(listJson, jsonSite, 1)
        assertEquals(2, page.items.size)
        assertEquals(5, page.pageCount)
        assertEquals("https://img.example.com/j1.jpg", page.items[0].pic)

        val cats = CmsParser.jsonCategories(listJson)
        assertEquals(2, cats.size)
        assertEquals("电影", cats[0].second)

        val d = CmsParser.jsonDetail(detailJson, jsonSite)
        assertNotNull(d)
        d!!
        assertEquals(2, d.lines.size)
        assertEquals("ffm3u8", d.lines[0].name)
        assertEquals(2, d.lines[0].episodes.size)
        assertTrue(d.content.contains("简介一"))
        assertEquals("导演A", d.director)
    }

    @Test
    fun `json 搜索结果`() {
        val items = CmsParser.jsonSearch(listJson, jsonSite)
        assertEquals(2, items.size)
    }

    @Test
    fun `选集兼容纯地址与异常分隔`() {
        val solid = CmsParser.parseEpisodes("http://only.example.com/a.mp4")
        assertEquals(1, solid.size)
        assertEquals("正片", solid[0].name)

        val messy = CmsParser.parseEpisodes(" 第1集\$http://x/1.m3u8 , # #第2集\$  ,")
        assertEquals(1, messy.size)

        val empty = CmsParser.parseEpisodes("")
        assertTrue(empty.isEmpty())
    }

    @Test
    fun `html 清理与实体反转义`() {
        assertEquals("第一行\n第二行", CmsParser.cleanHtml("<p>第一行</p><br/>第二行"))
        assertEquals("A & B", CmsParser.cleanHtml("A &amp; B"))
        assertEquals("中", CmsParser.cleanHtml("&#x4E2D;"))
        assertEquals("", CmsParser.cleanHtml("   "))
    }

    @Test
    fun `坏数据不抛异常`() {
        assertEquals(0, CmsParser.xmlList("not xml", xmlSite, 1).items.size)
        assertEquals(null, CmsParser.xmlDetail("", xmlSite, "1"))
        assertEquals(0, CmsParser.jsonList("{bad json", jsonSite, 1).items.size)
        assertEquals(null, CmsParser.jsonDetail("{\"list\":[]}", jsonSite))
    }

    @Test
    fun `相对封面拼接保留接口端口`() {
        val portSite = Site("p", "端口站", 1, "http://127.0.0.1:8080/api.php/provide/vod/")
        val json = """{"list":[{"vod_id":"1","vod_name":"片名","vod_pic":"upload/1.jpg"},{"vod_id":"2","vod_name":"第二部","vod_pic":"/img/2.jpg"}]}"""
        val page = CmsParser.jsonList(json, portSite, 1)
        assertEquals(2, page.items.size)
        assertEquals("http://127.0.0.1:8080/upload/1.jpg", page.items[0].pic)
        assertEquals("http://127.0.0.1:8080/img/2.jpg", page.items[1].pic)
    }
}
