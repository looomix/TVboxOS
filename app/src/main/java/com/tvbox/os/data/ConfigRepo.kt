package com.tvbox.os.data

import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject

/**
 * TVBox 配置接口（JSON）解析。
 * 兼容单仓与多仓（{"urls":[{"url":..,"name":..}]}），多仓会并行合并站点/直播/解析。
 */
object ConfigRepo {

    suspend fun load(
        url: String
    ): AppConfig = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        val text = Repo.net.get(url)
        val root = JSONObject(text)
        val urlsArr = root.optJSONArray("urls")
        if (urlsArr != null && urlsArr.length() > 0) {
            val merged = AppConfig(fromUrl = url, fetchedAt = System.currentTimeMillis())
            val sites = mutableListOf<Site>()
            val lives = mutableListOf<LiveSource>()
            val parses = mutableListOf<ParseBean>()
            var wallpaper = ""
            var spider = ""
            for (i in 0 until minOf(urlsArr.length(), 12)) {
                val entry = urlsArr.optJSONObject(i) ?: continue
                val u = entry.optString("url")
                if (!u.startsWith("http")) continue
                val sub = runCatching { loadSingle(u) }.getOrNull() ?: continue
                sites += sub.sites
                lives += sub.lives
                parses += sub.parses
                if (wallpaper.isBlank()) wallpaper = sub.wallpaper
                if (spider.isBlank()) spider = sub.spider
            }
            merged.copy(
                sites = sites.distinctBy { it.key },
                lives = lives.distinctBy { it.url },
                parses = parses.distinctBy { it.url },
                wallpaper = wallpaper,
                spider = spider
            )
        } else {
            loadSingle(url).copy(fromUrl = url, fetchedAt = System.currentTimeMillis())
        }
    }

    private fun loadSingle(url: String): AppConfig {
        val text = Repo.net.get(url)
        val root = JSONObject(text)
        return parse(root, url)
    }

    fun parse(root: JSONObject, from: String = ""): AppConfig {
        val sites = mutableListOf<Site>()
        root.optJSONArray("sites")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val key = o.optString("key").ifBlank { "site_$i" }
                val api = o.optString("api")
                val name = o.optString("name").ifBlank { key }
                if (api.isBlank() && o.optInt("type") != 3) continue
                sites += Site(
                    key = key,
                    name = name,
                    type = o.optInt("type", 0),
                    api = api,
                    searchable = o.optInt("searchable", 1) == 1,
                    quickSearch = o.optInt("quickSearch", 0) == 1,
                    ext = o.optString("ext")
                )
            }
        }

        val lives = mutableListOf<LiveSource>()
        root.optJSONArray("lives")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val rawUrl = o.optString("url")
                if (rawUrl.isBlank()) continue
                val name = o.optString("name").ifBlank { "直播源 ${i + 1}" }
                // 有些源用逗号串联多个地址
                rawUrl.split(",").forEach { u ->
                    val trimmed = u.trim()
                    if (trimmed.startsWith("http")) lives += LiveSource(name, trimmed, o.optInt("type", 0))
                }
            }
        }

        val parses = mutableListOf<ParseBean>()
        root.optJSONArray("parses")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val u = o.optString("url")
                if (u.isBlank()) continue
                parses += ParseBean(
                    name = o.optString("name").ifBlank { "解析 ${i + 1}" },
                    type = o.optInt("type", 1),
                    url = u,
                    ext = if (o.opt("ext") is JSONObject) o.optJSONObject("ext").toString() else o.optString("ext")
                )
            }
        }

        return AppConfig(
            sites = sites,
            lives = lives,
            parses = parses,
            wallpaper = root.optString("wallpaper"),
            spider = root.optString("spider")
        )
    }

    /** 解析本地文件 / 剪贴板里的配置文本 */
    fun parseText(text: String): AppConfig {
        val trimmed = text.trim()
        if (trimmed.startsWith("{")) return parse(JSONObject(trimmed))
        if (trimmed.startsWith("http")) {
            throw IllegalArgumentException("这是链接，请用“接口地址”导入")
        }
        throw IllegalArgumentException("不是有效的 JSON 配置")
    }

    fun liveSourcesFromConfig(config: AppConfig): List<LiveSource> {
        val extra = Store.extraLive.split("\n", ",")
            .map { it.trim() }
            .filter { it.startsWith("http") }
            .mapIndexed { i, u -> LiveSource("自定义 ${i + 1}", u) }
        return (config.lives + extra).distinctBy { it.url }
    }

    fun encodeUrl(url: String): String = Uri.encode(url)

    /** 把解析结果序列化回配置 JSON，用于离线启动 */
    fun toJson(cfg: AppConfig): String {
        val root = JSONObject()
        val sites = JSONArray()
        cfg.sites.forEach { s ->
            sites.put(JSONObject().apply {
                put("key", s.key); put("name", s.name); put("type", s.type)
                put("api", s.api); put("searchable", if (s.searchable) 1 else 0)
                put("quickSearch", if (s.quickSearch) 1 else 0)
                if (s.ext.isNotBlank()) put("ext", s.ext)
            })
        }
        val lives = JSONArray()
        cfg.lives.forEach { l ->
            lives.put(JSONObject().apply { put("name", l.name); put("url", l.url); put("type", l.type) })
        }
        val parses = JSONArray()
        cfg.parses.forEach { p ->
            parses.put(JSONObject().apply { put("name", p.name); put("type", p.type); put("url", p.url) })
        }
        root.put("sites", sites)
        root.put("lives", lives)
        root.put("parses", parses)
        if (cfg.wallpaper.isNotBlank()) root.put("wallpaper", cfg.wallpaper)
        if (cfg.spider.isNotBlank()) root.put("spider", cfg.spider)
        return root.toString()
    }
}
