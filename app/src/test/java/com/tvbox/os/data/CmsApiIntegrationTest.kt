package com.tvbox.os.data

import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** 用本地假站点跑完整链路：URL 拼装 → HTTP → 解析，覆盖 XML / JSON 两种 CMS */
class CmsApiIntegrationTest {

    private lateinit var server: MockWebServer
    private var lastWd: String? = null

    private val xmlList = """
        <rss version="5.1"><list page="1" pagecount="2" recordcount="40">
          <video><id>1</id><name>XML 一</name><pic>http://img/1.jpg</pic></video>
          <video><id>2</id><name>XML 二</name></video>
        </list></rss>
    """.trimIndent()

    private val jsonList = """
        {"page":1,"pagecount":4,"total":80,"list":[
          {"vod_id":11,"vod_name":"JSON 一","vod_pic":"http://img/j1.jpg"},
          {"vod_id":12,"vod_name":"JSON 二"}]}
    """.trimIndent()

    private val xmlDetail = """
        <rss><list><video><id>1</id><name>XML 一</name>
        <des><![CDATA[简介]]></des>
        <dd flag="m3u8"><![CDATA[第1集${'$'}http://cdn/1.m3u8#第2集${'$'}http://cdn/2.m3u8]]></dd>
        </video></list></rss>
    """.trimIndent()

    private val jsonDetail = """
        {"list":[{"vod_id":11,"vod_name":"JSON 一","vod_play_from":"m3u8","vod_play_url":"第1集${'$'}http://cdn/j1.m3u8"}]}
    """.trimIndent()

    @Before
    fun setUp() {
        server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val q = request.requestUrl!!
                q.queryParameter("wd")?.let { lastWd = it }
                return when {
                    q.queryParameter("wd") != null && q.encodedPath.startsWith("/xml") -> MockResponse().setBody(xmlList)
                    // ac=detail 带 ids 才是单条详情；带 pg 的是"详情列表"（苹果 CMS 常见，含封面与分页）
                    q.queryParameter("ac") == "detail" && q.queryParameter("ids") != null -> MockResponse().setBody(
                        if (q.encodedPath.startsWith("/xml")) xmlDetail else jsonDetail
                    )
                    q.queryParameter("ac") == "detail" -> MockResponse().setBody(
                        if (q.encodedPath.startsWith("/xml")) xmlList else jsonList
                    )
                    q.queryParameter("ac") == "list" && q.encodedPath.startsWith("/xml") -> MockResponse().setBody(xmlList)
                    q.queryParameter("ac") == "list" -> MockResponse().setBody(jsonList)
                    else -> MockResponse().setResponseCode(404)
                }
            }
        }
        server.start()
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    private fun net() = Net { "test-agent" }

    @Test
    fun `xml 站点列表详情搜索`() = runBlocking {
        val site = Site("x", "XML", 0, server.url("/xml/api.php").toString())
        val page = CmsApi.list(site, "1", 1, net())
        assertEquals(2, page.items.size)
        assertEquals(2, page.pageCount)

        val detail = CmsApi.detail(site, "1", net())
        assertTrue(detail != null && detail.lines[0].episodes.size == 2)

        val found = CmsApi.search(site, "测试", net())
        assertEquals(2, found.size)
        assertEquals("测试", lastWd)
    }

    @Test
    fun `json 站点列表详情`() = runBlocking {
        val site = Site("j", "JSON", 1, server.url("/json/api.php").toString())
        val page = CmsApi.list(site, "1", 1, net())
        assertEquals(2, page.items.size)
        assertEquals(4, page.pageCount)
        // JSON 站点走 ac=detail 列表，封面必须带回来，避免列表页空海报
        assertTrue(page.items.first().pic.isNotBlank())

        val detail = CmsApi.detail(site, "11", net())
        assertEquals(1, detail!!.lines.size)
    }

    @Test
    fun `站点不可达时列表给出可读异常，详情返回 null`() = runBlocking {
        val site = Site("dead", "死站", 0, "http://127.0.0.1:1/api.php")
        val e = try { runBlocking { CmsApi.list(site, "1", 1, net()) }; null } catch (t: CmsSiteException) { t }
        assertTrue(e!!.message!!.isNotBlank())
        assertEquals(null, CmsApi.detail(site, "1", net()))
    }
}
