package com.tvbox.os.data

import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ConfigRepoTest {

    private val single = """
    {
      "sites": [
        {"key":"a","name":"甲站","type":0,"api":"http://a/api.php"},
        {"key":"b","name":"乙站","type":1,"api":"http://b/api.php","searchable":0},
        {"key":"c","name":"爬虫站","type":3,"api":"csp_AppYs"}
      ],
      "lives": [
        {"name":"直播A","url":"http://l/a.m3u8,http://l/b.m3u8"},
        {"name":"直播B","url":""}
      ],
      "parses": [
        {"name":"解析1","type":1,"url":"http://p/1"},
        {"name":"嗅探","type":0,"url":"http://p/0"}
      ],
      "wallpaper": "http://img/wall.jpg"
    }
    """.trimIndent()

    @Test
    fun `单仓配置解析`() {
        val cfg = ConfigRepo.parse(JSONObject(single))
        assertEquals(3, cfg.sites.size)
        assertEquals(2, cfg.playableSites.size)
        assertEquals(1, cfg.unsupportedCount)
        assertEquals(false, cfg.sites[1].searchable)
        assertEquals(2, cfg.lives.size)
        assertEquals("http://l/b.m3u8", cfg.lives[1].url)
        assertEquals(2, cfg.parses.size)
        assertEquals(1, cfg.parses.count { it.usable })
        assertEquals("http://img/wall.jpg", cfg.wallpaper)
    }

    @Test
    fun `丢弃没有 http 地址的站点`() {
        val json = """
        {"sites":[
          {"key":"ok","name":"正常","type":1,"api":"https://a/api.php"},
          {"key":"ftp","name":"坏地址","type":1,"api":"ftp://a/api.php"},
          {"key":"empty","name":"空地址","type":0},
          {"key":"spider","name":"爬虫","type":3,"api":"csp_X"}
        ]}
        """.trimIndent()
        val cfg = ConfigRepo.parse(JSONObject(json))
        assertEquals(2, cfg.sites.size)
        assertEquals(1, cfg.playableSites.size)
        assertEquals("ok", cfg.playableSites[0].key)
        assertEquals(1, cfg.unsupportedCount)
    }

    @Test
    fun `可播站点必须带 http 地址`() {
        val cfg = ConfigRepo.parse(JSONObject(single))
        val json = ConfigRepo.toJson(cfg)
        val back = ConfigRepo.parse(JSONObject(json))
        back.playableSites.forEach { assertTrue(it.api.startsWith("http")) }
    }

    @Test
    fun `序列化后可再解析`() {
        val cfg = ConfigRepo.parse(JSONObject(single))
        val json = ConfigRepo.toJson(cfg)
        val back = ConfigRepo.parse(JSONObject(json))
        assertEquals(cfg.sites.size, back.sites.size)
        assertEquals(cfg.lives.size, back.lives.size)
        assertEquals(cfg.parses.size, back.parses.size)
    }

    @Test
    fun `剪贴板文本导入`() {
        val cfg = ConfigRepo.parseText(single)
        assertEquals(3, cfg.sites.size)
        assertEquals("这是链接，请用“接口地址”导入",
            runCatching { ConfigRepo.parseText("http://x/config.json") }.exceptionOrNull()?.message)
        assertTrue(runCatching { ConfigRepo.parseText("{}") }.getOrNull()?.sites?.isEmpty() == true)
    }

    @Test
    fun `多仓并行合并且限制子仓数量`() = runBlocking {
        val server = MockWebServer()
        val fetched = java.util.concurrent.atomic.AtomicInteger()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path.orEmpty()
                if (path.startsWith("/repo.json")) {
                    val urls = org.json.JSONArray()
                    for (i in 0 until 30) {
                        urls.put(JSONObject().put("url", server.url("/sub$i.json").toString()))
                    }
                    return MockResponse().setBody(JSONObject().put("urls", urls).toString())
                }
                fetched.incrementAndGet()
                val idx = path.removePrefix("/sub").removeSuffix(".json")
                val body = """{"sites":[{"key":"s$idx","name":"站点$idx","type":1,"api":"http://a$idx/api.php"}],
                    "lives":[{"name":"直播$idx","url":"http://l$idx/m.m3u8"}]}"""
                return MockResponse().setBody(body)
            }
        }
        server.start()
        val cfg = ConfigRepo.load(server.url("/repo.json").toString(), 10, Net { "test" })
        server.shutdown()
        // 30 个子仓里最多只拉 24 个，剩下的整体跳过（首页不能无限等）
        assertEquals(24, cfg.sites.size)
        assertEquals(24, cfg.lives.size)
        assertEquals(24, fetched.get())
    }

    @Test
    fun `多仓中个别子仓失败不影响整体`() = runBlocking {
        val server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path.orEmpty()
                if (path.startsWith("/repo.json")) {
                    val urls = org.json.JSONArray()
                    for (i in 0 until 3) urls.put(JSONObject().put("url", server.url("/sub$i.json").toString()))
                    return MockResponse().setBody(JSONObject().put("urls", urls).toString())
                }
                if (path == "/sub1.json") return MockResponse().setResponseCode(500)
                val idx = path.removePrefix("/sub").removeSuffix(".json")
                return MockResponse().setBody(
                    """{"sites":[{"key":"s$idx","name":"站点$idx","type":0,"api":"http://a$idx/api.php"}]}"""
                )
            }
        }
        server.start()
        val cfg = ConfigRepo.load(server.url("/repo.json").toString(), 10, Net { "test" })
        server.shutdown()
        assertEquals("坏掉的子仓应被跳过", 2, cfg.sites.size)
    }

    @Test
    fun `粘贴多仓 JSON 文本也能合并站点`() = runBlocking {
        val server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path.orEmpty()
                if (path == "/sub0.json") return MockResponse().setBody(
                    """{"sites":[{"key":"x","name":"X站","type":1,"api":"http://x/api.php"}]}"""
                )
                if (path == "/sub1.json") return MockResponse().setBody(
                    """{"sites":[{"key":"y","name":"Y站","type":1,"api":"http://y/api.php"}]}"""
                )
                return MockResponse().setResponseCode(404)
            }
        }
        server.start()
        // 用户粘贴的正是多仓顶层 JSON（含 urls），而不是接口地址
        val pasted = """{"urls":[
            {"url":"${server.url("/sub0.json")}","name":"仓1"},
            {"url":"${server.url("/sub1.json")}","name":"仓2"}
        ]}"""
        val cfg = ConfigRepo.loadFromText(pasted, 10, Net { "test" })
        server.shutdown()
        assertEquals("粘贴多仓应合并出两个站点", 2, cfg.sites.size)
    }

    @Test
    fun `直链判定`() {
        assertTrue(Resolve.isDirect("https://a/b/index.m3u8"))
        assertTrue(Resolve.isDirect("https://a/b/index.m3u8?token=1"))
        assertTrue(Resolve.isDirect("http://a/x.mp4"))
        assertTrue(Resolve.isDirect("https://a/live/123/m3u8"))
        assertTrue(!Resolve.isDirect("https://a/share/abc"))
        assertTrue(!Resolve.isDirect("https://a/play/123.html"))
    }

    @Test
    fun `站点名去掉源里的测速标签`() {
        assertEquals("影视 • 索尼[直连]", ConfigRepo.cleanName("[113ms|vv] 影视 • 索尼[直连]"))
        assertEquals("索尼资源", ConfigRepo.cleanName("[137ms|我的] 索尼资源"))
        // 没有标签的正常名字不能被改
        assertEquals("影视 • 建安", ConfigRepo.cleanName("影视 • 建安"))
        // 全是标签时保留原文，不能清成空
        assertEquals("[123ms]", ConfigRepo.cleanName("[123ms]"))
    }
}
