package com.tvbox.os.data

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * 真实公网源冒烟测试。默认跳过，避免 CI 依赖外网：
 *   TVBOX_REAL=1 ./gradlew test --tests '*RealSourceTest'
 * 可选：TVBOX_CMS_URL=<苹果CMS api 地址> 时额外验证真实点播站。
 */
class RealSourceTest {

    private val net = Net { "Mozilla/5.0 (Linux; Android 12) TVboxOS/1.0" }

    @Test
    fun `公开演示直播源（guovin iptv-api）可解析且可播放`() = runBlocking {
        assumeTrue("未设置 TVBOX_REAL=1，跳过真实源测试", System.getenv("TVBOX_REAL") == "1")
        val text = net.get("https://guovin.github.io/iptv-api/result.m3u", timeoutSec = 90)
        val list = LiveApi.parseM3u(text, "iptv-org-cn")
        println("guovin 频道：${list.size} 个，分组 ${list.map { it.group }.distinct().size} 个")
        assertTrue("解析到的频道太少：${list.size}", list.size >= 20)
        assertTrue(list.all { it.url.startsWith("http") || it.url.startsWith("rtmp") })

        val sample = list.take(10)
        val reachable = sample.count { net.probe(it.url, 5000) >= 0 }
        println("抽样 ${sample.size} 个，可达 $reachable 个（境外频道在云主机上常被限流，仅作参考）")
    }

    @Test
    fun `真实 CMS 接口可解析`() = runBlocking {
        val api = System.getenv("TVBOX_CMS_URL") ?: return@runBlocking
        assumeTrue("未设置 TVBOX_REAL=1，跳过真实源测试", System.getenv("TVBOX_REAL") == "1")
        val site = Site("real", "真实站", System.getenv("TVBOX_CMS_TYPE")?.toIntOrNull() ?: 0, api)
        val cats = CmsApi.categories(site, net)
        println("分类：${cats.size} 个")
        val first = cats.firstOrNull()?.first ?: "1"
        val page = CmsApi.list(site, first, 1, net)
        println("列表：${page.items.size} 条，总页数 ${page.pageCount}")
        val detail = page.items.firstOrNull()?.let { CmsApi.detail(site, it.id, net) }
        println("详情：${detail?.vod?.name}，线路 ${detail?.lines?.size}，集数 ${detail?.lines?.firstOrNull()?.episodes?.size}")
        assertTrue("分类为空", cats.isNotEmpty())
        assertTrue("列表为空", page.items.isNotEmpty())
    }
}
