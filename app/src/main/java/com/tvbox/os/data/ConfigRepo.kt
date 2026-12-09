package com.tvbox.os.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject

/**
 * TVBox 配置接口（JSON）解析。
 * 兼容单仓与多仓（{"urls":[{"url":..,"name":..}]}），多仓会并行合并站点/直播/解析。
 */
object ConfigRepo {

    /** 单个子仓的超时：首页不能等，8 秒拿不到就先跳过 */
    private const val SUB_TIMEOUT_MS = 8000L

    suspend fun load(
        url: String,
        timeoutSec: Long = 12
    ): AppConfig = withContext(Dispatchers.IO) {
        val text = Repo.net.get(url, timeoutSec = timeoutSec)
        val root = JSONObject(text)
        val urlsArr = root.optJSONArray("urls")
        if (urlsArr != null && urlsArr.length() > 0) {
            val merged = AppConfig(fromUrl = url, fetchedAt = System.currentTimeMillis())
            val sites = mutableListOf<Site>()
            val lives = mutableListOf<LiveSource>()
            val parses = mutableListOf<ParseBean>()
            var wallpaper = ""
            var spider = ""
            // 多仓并行拉取：串行十来个仓会把首屏拖到十几秒
            val subs = coroutineScope {
                (0 until minOf(urlsArr.length(), 12)).mapNotNull { i ->
                    val u = urlsArr.optJSONObject(i)?.optString("url").orEmpty()
                    if (!u.startsWith("http")) null else async(Dispatchers.IO) {
                        withTimeoutOrNull(SUB_TIMEOUT_MS) { runCatching { loadSingle(u, 8) }.getOrNull() }
                    }
                }.awaitAll()
            }
            subs.filterNotNull().forEach { sub ->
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
            // 单仓直接复用已经拉到的文本，避免同一个地址再请求一次
            parse(root).copy(fromUrl = url, fetchedAt = System.currentTimeMillis())
        }
    }

    private fun loadSingle(url: String, timeoutSec: Long = 0L): AppConfig {
        val text = Repo.net.get(url, timeoutSec = timeoutSec)
        val root = JSONObject(text)
        return parse(root)
    }

    /** 只收 http(s) 且字段完整的站点，脏数据直接丢掉，避免点进去必然空屏 */
    private fun validApi(raw: String): Boolean {
        val u = raw.trim()
        return u.startsWith("https://") || u.startsWith("http://")
    }

    fun parse(root: JSONObject): AppConfig {
        val sites = mutableListOf<Site>()
        root.optJSONArray("sites")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val key = o.optString("key").ifBlank { "site_$i" }
                val api = o.optString("api")
                val name = o.optString("name").ifBlank { key }
                val type = o.optInt("type", 0)
                // 只收自己能播的站点：CMS 必须给 http 地址，爬虫站交给「不支持」提示
                if (type != 3 && !validApi(api)) continue
                sites += Site(
                    key = key,
                    name = name,
                    type = type,
                    api = api.trim(),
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
                    ext = o.optJSONObject("ext")?.toString() ?: o.optString("ext")
                )
            }
        }

        return AppConfig(
            sites = sites.distinctBy { it.key },
            lives = lives.distinctBy { it.url },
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
