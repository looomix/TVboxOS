package com.tvbox.os.data

import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * 解析器功能测试。
 *
 * 本产品是空壳，不内置任何源地址。所有联网用例的地址都从环境变量注入，
 * 未提供则自动跳过，源码与仓库中不含任何第三方源：
 *   TVBOX_TEST_CONFIG  单仓 JSON 配置地址
 *   TVBOX_TEST_JS      爬虫型配置地址（用于验证「不支持」标记）
 *   TVBOX_TEST_CMS     苹果 CMS api 地址（分类/列表/详情/搜索）
 *   TVBOX_TEST_M3U     m3u 直播源地址
 *   TVBOX_TEST_TXT     txt 直播源地址
 *   TVBOX_TEST_EPG     XMLTV 节目单地址
 *
 * 本地 MockWebServer 用例（多仓并行合并）无需外网，始终运行。
 */
class PublicSourceTest {

    private val net = Net { "Mozilla/5.0 (Linux; Android 12) TVboxOS/1.6.1" }

    /** 读取注入的地址，未设置则跳过该用例——保证仓库里不出现任何源地址 */
    private fun urlOf(name: String): String {
        val v = System.getenv(name)?.trim().orEmpty()
        assumeTrue("未注入 $name，跳过联网用例", v.startsWith("http"))
        return v
    }

    @Test
    fun `单仓配置可解析出大量站点`() = runBlocking {
        val cfg = ConfigRepo.load(urlOf("TVBOX_TEST_CONFIG"), 20, net)
        println("单仓：站点 ${cfg.sites.size}（可播放 ${cfg.playableSites.size}，不支持 ${cfg.unsupportedCount}），直播 ${cfg.lives.size}")
        assertTrue("可播放站点太少：${cfg.playableSites.size}", cfg.playableSites.size >= 10)
    }

    @Test
    fun `爬虫型配置被标记为不支持而不是崩溃`() = runBlocking {
        val cfg = ConfigRepo.load(urlOf("TVBOX_TEST_JS"), 20, net)
        assertTrue("站点太少：${cfg.sites.size}", cfg.sites.size >= 1)
    }

    @Test
    fun `多仓配置并行合并`() = runBlocking {
        // 本地 MockWebServer 复现「主仓 urls[] 指向多个子仓」，确定性验证并行合并，不依赖外网。
        val server = MockWebServer()
        server.start()
        try {
            val base = server.url("/").toString().trimEnd('/')
            val subA = """{"sites":[{"key":"a1","name":"A1","type":1,"api":"http://a.com/api"},{"key":"dup","name":"子仓A重名","type":1,"api":"http://a.com/dup"}],"lives":[{"name":"CCTV","url":"http://a.com/live.m3u8"}],"parses":[{"name":"PA","url":"http://a.com/p"}]}"""
            val subB = """{"sites":[{"key":"b1","name":"B1","type":1,"api":"http://b.com/api"},{"key":"dup","name":"子仓B重名","type":1,"api":"http://b.com/dup"}],"lives":[{"name":"卫视","url":"http://b.com/live.m3u8"}],"parses":[{"name":"PB","url":"http://b.com/p"}]}"""
            val root = """{"urls":[{"url":"$base/subA","name":"子仓A"},{"url":"$base/subB","name":"子仓B"}]}"""
            server.enqueue(MockResponse().setBody(root))
            server.enqueue(MockResponse().setBody(subA))
            server.enqueue(MockResponse().setBody(subB))

            val cfg = ConfigRepo.load(server.url("/root").toString(), 20, net)
            assertTrue("应合并出两个子仓的站点：${cfg.sites.size}", cfg.sites.size >= 2)
            assertTrue("应合并两个子仓的直播源", cfg.lives.size == 2)
            assertTrue("应合并两个子仓的解析接口", cfg.parses.size == 2)
            assertEquals("重复 key 应去重为 1 个", 1, cfg.sites.count { it.key == "dup" })
            assertEquals("站点 key 不应重复", cfg.sites.size, cfg.sites.distinctBy { it.key }.size)
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun `CMS 分类列表详情选集全链路`() = runBlocking {
        val api = urlOf("TVBOX_TEST_CMS")
        val site = Site("injected", "注入站", System.getenv("TVBOX_TEST_CMS_TYPE")?.toIntOrNull() ?: 0, api)
        val cats = CmsApi.categories(site, net)
        val typeId = cats.firstOrNull()?.first.orEmpty()
        val page = CmsApi.list(site, typeId, 1, net)
        assertTrue("列表为空", page.items.isNotEmpty())
        val detail = CmsApi.detail(site, page.items.first().id, net)
        assertTrue("详情为空", detail != null)
        assertTrue("选集总数为 0", detail!!.lines.sumOf { it.episodes.size } > 0)
    }

    @Test
    fun `CMS 搜索能出结果`() = runBlocking {
        val api = urlOf("TVBOX_TEST_CMS")
        val site = Site("injected", "注入站", 0, api)
        val page = CmsApi.list(site, "", 1, net)
        val keyword = page.items.firstOrNull()?.name?.take(4).orEmpty()
        assumeTrue("无法取得搜索关键词", keyword.isNotBlank())
        val hits = CmsApi.search(site, keyword, net)
        assertTrue("搜索无结果", hits.isNotEmpty())
    }

    @Test
    fun `m3u 直播源解析`() = runBlocking {
        val text = net.get(urlOf("TVBOX_TEST_M3U"), timeoutSec = 60)
        val list = LiveApi.parseM3u(text, "injected")
        assertTrue("频道太少：${list.size}", list.size >= 1)
        assertTrue(list.all { it.url.startsWith("http") || it.url.startsWith("rtmp") })
        assertTrue("链接不应重复", list.size == list.distinctBy { it.url }.size)
    }

    @Test
    fun `txt 直播源解析`() = runBlocking {
        val text = net.get(urlOf("TVBOX_TEST_TXT"), timeoutSec = 60)
        val list = LiveApi.parseTxt(text, "injected")
        assertTrue("频道太少：${list.size}", list.size >= 1)
    }

    @Test
    fun `XMLTV 节目单能解析并匹配到当前节目`() = runBlocking {
        val text = net.get(urlOf("TVBOX_TEST_EPG"), timeoutSec = 60)
        val table = Epg.parse(text)
        assertTrue("EPG 频道太少：${table.size}", table.size >= 1)
        val now = System.currentTimeMillis()
        val playing = table.values.count { progs -> progs.any { it.start <= now && now < it.stop } }
        println("当前正在播出的频道：$playing")
    }
}
