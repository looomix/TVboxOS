package com.tvbox.os.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import com.tvbox.os.util.tr

/**
 * TVBox 配置接口（JSON）解析。
 * 兼容单仓与多仓（{"urls":[{"url":..,"name":..}]}），多仓会并行合并站点/直播/解析。
 */
object ConfigRepo {

    /** 单个子仓的超时：首页不能等，6 秒拿不到就先跳过 */
    private const val SUB_TIMEOUT_MS = 6000L

    /** 多仓最多并行拉取多少个子仓（常见多仓 10~20 个，再多收益极低） */
    private const val MAX_SUB_REPOS = 24

    suspend fun load(
        url: String,
        timeoutSec: Long = 30,
        net: Net = Repo.net
    ): AppConfig = withContext(Dispatchers.IO) {
        val text = net.get(url, timeoutSec = timeoutSec)
        val root = JSONObject(text)
        val urlsArr = root.optJSONArray("urls")
        if (urlsArr != null && urlsArr.length() > 0) {
            mergeSubRepos(urlsArr, net, timeoutSec).copy(fromUrl = url, fetchedAt = System.currentTimeMillis())
        } else {
            // 单仓直接复用已经拉到的文本，避免同一个地址再请求一次
            parse(root).copy(fromUrl = url, fetchedAt = System.currentTimeMillis())
        }
    }

    /** 并行拉取并合并多个子仓，load(url) 与 loadFromText(text) 共用 */
    private suspend fun mergeSubRepos(urlsArr: JSONArray, net: Net, timeoutSec: Long = 6): AppConfig = coroutineScope {
        val sites = mutableListOf<Site>()
        val lives = mutableListOf<LiveSource>()
        val parses = mutableListOf<ParseBean>()
        var wallpaper = ""
        // 多仓并行拉取：串行十来个仓会把首屏拖到十几秒
        val subs = (0 until minOf(urlsArr.length(), MAX_SUB_REPOS)).mapNotNull { i ->
            val u = urlsArr.optJSONObject(i)?.optString("url").orEmpty()
            if (!u.startsWith("http")) null else async(Dispatchers.IO) {
                // 调用方给的超时优先；至少给 6 秒，避免传 0 直接全部超时
                withTimeoutOrNull(maxOf(SUB_TIMEOUT_MS, timeoutSec * 1000)) {
                    runCatching { loadSingle(u, net, timeoutSec) }.getOrNull()
                }
            }
        }.awaitAll()
        subs.filterNotNull().forEach { sub ->
            sites += sub.sites; lives += sub.lives; parses += sub.parses
            if (wallpaper.isBlank()) wallpaper = sub.wallpaper
        }
        AppConfig(
            sites = sites.distinctBy { it.key },
            lives = lives.distinctBy { it.url },
            parses = parses.distinctBy { it.url },
            wallpaper = wallpaper
        )
    }

    private fun loadSingle(url: String, net: Net = Repo.net, timeoutSec: Long = 0L): AppConfig {
        val text = net.get(url, timeoutSec = timeoutSec)
        val root = JSONObject(text)
        return parse(root)
    }

    /** 只收 http(s) 且字段完整的站点，脏数据直接丢掉，避免点进去必然空屏 */
    /**
     * 源站名字常带测速/归属标签，例如「[113ms|vv] 影视 • 索尼[直连]」。
     * 直接展示会把整个站点列表刷成一片方括号，这里只去掉开头连续的 [xxx] 标签。
     */
    internal fun cleanName(raw: String): String {
        val stripped = raw.replace(Regex("^\\s*(\\[[^\\]]{1,24}\\]\\s*)+"), "").trim()
        return stripped.ifBlank { raw.trim() }
    }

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
                val name = cleanName(o.optString("name").ifBlank { key })
                val type = o.optInt("type", 0)
                // 只收自己能播的站点：CMS 必须给 http 地址，爬虫站交给「不支持」提示
                if (type != 3 && !validApi(api)) continue
                sites += Site(
                    key = key,
                    name = name,
                    type = type,
                    api = api.trim(),
                    searchable = o.optInt("searchable", 1) == 1,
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
                val name = cleanName(o.optString("name").ifBlank { tr("直播源 %s", i + 1) })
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
                    name = cleanName(o.optString("name").ifBlank { tr("解析 %s", i + 1) }),
                    type = o.optInt("type", 1),
                    url = u
                )
            }
        }

        return AppConfig(
            sites = sites.distinctBy { it.key },
            lives = lives.distinctBy { it.url },
            parses = parses,
            wallpaper = root.optString("wallpaper")
        )
    }

    /** 解析本地文件 / 剪贴板里的配置文本（同步；多仓请用 loadFromText 挂起版） */
    fun parseText(text: String): AppConfig {
        val trimmed = text.trim()
        if (trimmed.startsWith("{")) {
            val root = JSONObject(trimmed)
            if (root.optJSONArray("urls")?.length()?.takeIf { it > 0 } != null) {
                throw IllegalArgumentException(tr("这是多仓配置，请点“接口地址”导入其链接；或直接粘贴子仓 JSON"))
            }
            return parse(root)
        }
        if (trimmed.startsWith("http")) {
            throw IllegalArgumentException(tr("这是链接，请用“接口地址”导入"))
        }
        throw IllegalArgumentException(tr("不是有效的 JSON 配置"))
    }

    /**
     * 从粘贴的多仓 JSON 文本合并配置：复用与 load() 相同的并行拉取逻辑。
     * 传 [net] 便于单测用 MockWebServer 验证。
     */
    suspend fun loadFromText(
        text: String,
        timeoutSec: Long = 30,
        net: Net = Repo.net
    ): AppConfig = withContext(Dispatchers.IO) {
        val trimmed = text.trim()
        require(trimmed.startsWith("{")) { tr("不是有效的 JSON 配置") }
        val root = JSONObject(trimmed)
        val urlsArr = root.optJSONArray("urls")
        if (urlsArr == null || urlsArr.length() == 0) return@withContext parse(root)

        // 多仓：复用与 load(url) 相同的并行拉取与合并逻辑
        mergeSubRepos(urlsArr, net, timeoutSec)
    }

    fun liveSourcesFromConfig(config: AppConfig): List<LiveSource> {
        val extra = Store.extraLive.split("\n", ",")
            .map { it.trim() }
            .filter { it.startsWith("http") }
            .mapIndexed { i, u -> LiveSource(tr("自定义 %s", i + 1), u) }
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
                // ext 必须一起缓存，否则离线启动后依赖 ext 的站点会失效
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
        return root.toString()
    }
}
