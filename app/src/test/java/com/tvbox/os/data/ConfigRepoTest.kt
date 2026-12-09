package com.tvbox.os.data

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
}
