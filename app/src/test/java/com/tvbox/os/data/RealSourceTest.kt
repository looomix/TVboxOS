package com.tvbox.os.data

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * 联网源冒烟测试。本产品是空壳，不内置任何源地址。
 * 所有地址从环境变量注入，未设置则跳过，仓库中不含任何第三方源：
 *   TVBOX_TEST_M3U    m3u 直播源地址
 *   TVBOX_TEST_CMS    苹果 CMS api 地址
 */
class RealSourceTest {

    private val net = Net { "Mozilla/5.0 (Linux; Android 12) TVboxOS/1.0" }

    private fun urlOf(name: String): String {
        val v = System.getenv(name)?.trim().orEmpty()
        assumeTrue("未注入 $name，跳过联网用例", v.startsWith("http"))
        return v
    }

    @Test
    fun `注入的直播源可解析`() = runBlocking {
        val text = net.get(urlOf("TVBOX_TEST_M3U"), timeoutSec = 90)
        val list = LiveApi.parseM3u(text, "injected")
        println("频道：${list.size} 个，分组 ${list.map { it.group }.distinct().size} 个")
        assertTrue("解析到的频道太少：${list.size}", list.size >= 1)
        assertTrue(list.all { it.url.startsWith("http") || it.url.startsWith("rtmp") })
    }

    @Test
    fun `注入的 CMS 接口可解析`() = runBlocking {
        val api = urlOf("TVBOX_TEST_CMS")
        val site = Site("injected", "注入站", System.getenv("TVBOX_TEST_CMS_TYPE")?.toIntOrNull() ?: 0, api)
        val cats = CmsApi.categories(site, net)
        println("分类：${cats.size} 个")
        assertTrue("分类为空", cats.isNotEmpty())
        val first = cats.firstOrNull()?.first ?: "1"
        val page = CmsApi.list(site, first, 1, net)
        println("列表：${page.items.size} 条，总页数 ${page.pageCount}")
        assertTrue("列表为空", page.items.isNotEmpty())
    }
}
