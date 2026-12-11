package com.tvbox.os.data

import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * 公开源功能测试：真实下载网上的公开配置 / CMS / 直播源 / 节目单，跑完整链路。
 *
 * 默认不跑，避免 CI 依赖外网：
 *   TVBOX_REAL=1 ./gradlew test --tests '*PublicSourceTest'
 *
 * 覆盖：
 *  1. 单仓 JSON 配置（300 个量级的站点）解析
 *  2. 多仓 JSON 配置（20+ 子仓）并行合并
 *  3. 真实 CMS：分类 → 列表 → 详情 → 选集
 *  4. 真实 CMS 搜索
 *  5. m3u 直播源解析
 *  6. txt 直播源解析
 *  7. 公开 XMLTV 节目单解析与当前节目匹配
 */
class PublicSourceTest {

    private val net = Net { "Mozilla/5.0 (Linux; Android 12) TVboxOS/1.6.1" }

    private fun realOnly() {
        assumeTrue("未设置 TVBOX_REAL=1，跳过公开源测试", System.getenv("TVBOX_REAL") == "1")
    }

    @Test
    fun `单仓配置可解析出大量站点`() = runBlocking {
        realOnly()
        val started = System.currentTimeMillis()
        val cfg = ConfigRepo.load("https://raw.githubusercontent.com/25175/tvyuan/master/tvbox_full.json", 20, net)
        val cost = System.currentTimeMillis() - started
        println("单仓：站点 ${cfg.sites.size}（可播放 ${cfg.playableSites.size}，不支持 ${cfg.unsupportedCount}），" +
            "直播 ${cfg.lives.size}，耗时 ${cost}ms")
        assertTrue("可播放站点太少：${cfg.playableSites.size}", cfg.playableSites.size >= 10)
        assertTrue("应存在直播源", cfg.lives.isNotEmpty())
        assertTrue("单仓不应超过 20 秒，实际 ${cost}ms", cost < 20_000)
    }

    @Test
    fun `纯爬虫配置被标记为不支持而不是崩溃`() = runBlocking {
        realOnly()
        val cfg = ConfigRepo.load("https://raw.githubusercontent.com/gaotianliuyun/gao/master/js.json", 20, net)
        println("爬虫配置：站点 ${cfg.sites.size}，可播放 ${cfg.playableSites.size}，不支持 ${cfg.unsupportedCount}")
        assertTrue("站点太少：${cfg.sites.size}", cfg.sites.size >= 100)
        assertTrue("类型 3 的站点应全部计入不支持", cfg.unsupportedCount >= cfg.sites.size * 0.8)
    }

    @Test
    fun `多仓配置并行合并`() = runBlocking {
        // 用本地 MockWebServer 复现「主仓 urls[] 指向多个子仓」的结构，确定性验证并行合并逻辑，
        // 不依赖任何外部域名（jihulab.com 已长期 DNS 失败，用它做断言不可靠）。
        val server = MockWebServer()
        server.start()
        try {
            val base = server.url("/").toString().trimEnd('/')
            val subA = """{"sites":[{"key":"a1","name":"A1","type":1,"api":"http://a.com/api"},{"key":"dup","name":"子仓A重名","type":1,"api":"http://a.com/dup"}],"lives":[{"name":"CCTV","url":"http://a.com/live.m3u8"}],"parses":[{"name":"PA","url":"http://a.com/p"}]}"""
            val subB = """{"sites":[{"key":"b1","name":"B1","type":1,"api":"http://b.com/api"},{"key":"dup","name":"子仓B重名","type":1,"api":"http://b.com/dup"}],"lives":[{"name":"卫视","url":"http://b.com/live.m3u8"}],"parses":[{"name":"PB","url":"http://b.com/p"}]}"""
            val root = """{"urls":[{"url":"$base/subA","name":"子仓A"},{"url":"$base/subB","name":"子仓B"}]}"""
            // 入队顺序：主仓、子仓A、子仓B
            server.enqueue(MockResponse().setBody(root))
            server.enqueue(MockResponse().setBody(subA))
            server.enqueue(MockResponse().setBody(subB))

            val started = System.currentTimeMillis()
            val cfg = ConfigRepo.load(server.url("/root").toString(), 20, net)
            val cost = System.currentTimeMillis() - started

            println("多仓：站点 ${cfg.sites.size}，直播 ${cfg.lives.size}，解析 ${cfg.parses.size}，耗时 ${cost}ms")
            assertTrue("应合并出两个子仓的站点：${cfg.sites.size}", cfg.sites.size >= 2)
            assertTrue("应合并两个子仓的直播源", cfg.lives.size == 2)
            assertTrue("应合并两个子仓的解析接口", cfg.parses.size == 2)
            assertEquals("重复 key 应去重为 1 个", 1, cfg.sites.count { it.key == "dup" })
            assertEquals("站点 key 不应重复", cfg.sites.size, cfg.sites.distinctBy { it.key }.size)
            assertTrue("本地多仓应很快完成，实际 ${cost}ms", cost < 10_000)
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun `真实 CMS 分类列表详情选集全链路`() = runBlocking {
        realOnly()
        val sites = listOf(
            Site("bdzy", "百度资源", 1, "https://api.apibdzy.com/api.php/provide/vod"),
            Site("xkyk", "星光", 1, "https://xkykmovie.com/api/maccms"),
            Site("tyys", "天涯", 1, "http://tyyszy.com/api.php/provide/vod")
        )
        var okSites = 0
        var totalEpisodes = 0
        for (site in sites) {
            val cats = CmsApi.categories(site, net)
            val typeId = cats.firstOrNull()?.first.orEmpty()
            val page = CmsApi.list(site, typeId, 1, net)
            if (page.items.isEmpty()) {
                println("[${site.name}] 列表为空，跳过")
                continue
            }
            val detail = CmsApi.detail(site, page.items.first().id, net) ?: continue
            val eps = detail.lines.sumOf { it.episodes.size }
            totalEpisodes += eps
            okSites += 1
            println("[${site.name}] 分类 ${cats.size}，列表 ${page.items.size} 条/共 ${page.pageCount} 页，" +
                "详情《${detail.vod.name}》线路 ${detail.lines.size} 集数 $eps")
        }
        println("可用站点 $okSites，累计集数 $totalEpisodes")
        assertTrue("至少应有一个真实 CMS 站可用", okSites >= 1)
        assertTrue("选集总数为 0，说明播放列表解析有问题", totalEpisodes > 0)
    }

    @Test
    fun `真实 CMS 搜索能出结果`() = runBlocking {
        realOnly()
        val site = Site("bdzy", "百度资源", 1, "https://api.apibdzy.com/api.php/provide/vod")
        val page = CmsApi.list(site, "", 1, net)
        val keyword = page.items.firstOrNull()?.name?.take(4) ?: "庆余年"
        val hits = CmsApi.search(site, keyword, net)
        println("搜索「$keyword」命中 ${hits.size} 条")
        assertTrue("搜索无结果", hits.isNotEmpty())
        assertTrue("命中结果缺少 id", hits.all { it.id.isNotBlank() })
    }

    @Test
    fun `m3u 直播源解析`() = runBlocking {
        realOnly()
        val text = net.get("https://guovin.github.io/iptv-api/result.m3u", timeoutSec = 60)
        val list = LiveApi.parseM3u(text, "iptv-org-cn")
        println("m3u：频道 ${list.size}，分组 ${list.map { it.group }.distinct().size}")
        assertTrue("频道太少：${list.size}", list.size >= 20)
        assertTrue(list.all { it.url.startsWith("http") || it.url.startsWith("rtmp") })
        assertTrue("链接不应重复", list.size == list.distinctBy { it.url }.size)
    }

    @Test
    fun `txt 直播源解析`() = runBlocking {
        realOnly()
        val text = net.get("https://raw.githubusercontent.com/zhanghong1983/TVBOXZY/main/tv/live.txt", timeoutSec = 60)
        val list = LiveApi.parseTxt(text, "txt源")
        println("txt：频道 ${list.size}，分组 ${list.map { it.group }.distinct().size}")
        assertTrue("频道太少：${list.size}", list.size >= 100)
        assertTrue("分组太少", list.map { it.group }.distinct().size >= 5)
    }

    @Test
    fun `公开 XMLTV 节目单能解析并匹配到当前节目`() = runBlocking {
        realOnly()
        val text = net.get("https://peterhchina.github.io/iptv/EPG.xml", timeoutSec = 60)
        val started = System.currentTimeMillis()
        val table = Epg.parse(text)
        val cost = System.currentTimeMillis() - started
        println("EPG：频道 ${table.size}，解析耗时 ${cost}ms")
        assertTrue("EPG 频道太少：${table.size}", table.size >= 100)
        val now = System.currentTimeMillis()
        val playing = table.values.count { progs -> progs.any { it.start <= now && now < it.stop } }
        println("当前正在播出的频道：$playing")
        assertTrue("没有任何频道的节目覆盖当前时间，时间解析可能有问题", playing >= 10)
    }
}
