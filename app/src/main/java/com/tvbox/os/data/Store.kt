package com.tvbox.os.data

import android.content.Context
import coil.imageLoader
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * 轻量持久化：设置走 SharedPreferences，列表类数据走 files/data 下的 JSON 文件。
 * 不引入 Room / KSP，保证构建稳定、包体小。
 */
object Store {
    private lateinit var sp: SharedPreferences
    private lateinit var dir: File

    /** Coil 的磁盘缓存目录，必须和 App.newImageLoader 保持一致 */
    private lateinit var imageDir: File

    fun init(c: Context) {
        sp = c.getSharedPreferences("tvbox_os", Context.MODE_PRIVATE)
        dir = File(c.filesDir, "data").apply { mkdirs() }
        imageDir = File(c.cacheDir, "image_cache")
        ready = true
    }

    /** 单测里不会 init，写站点健康度前先看这里 */
    @Volatile
    private var ready = false

    // ---------- 设置 ----------
    var configUrl: String
        get() = sp.getString("config_url", "") ?: ""
        set(v) = sp.edit().putString("config_url", v).apply()

    var extraLive: String
        get() = sp.getString("extra_live", "") ?: ""
        set(v) = sp.edit().putString("extra_live", v).apply()

    var epgUrl: String
        get() = sp.getString("epg_url", "") ?: ""
        set(v) = sp.edit().putString("epg_url", v).apply()

    var userAgent: String
        get() = sp.getString("ua", DEFAULT_UA) ?: DEFAULT_UA
        set(v) = sp.edit().putString("ua", v).apply()

    var configCache: String
        get() = sp.getString("config_cache", "") ?: ""
        set(v) = sp.edit().putString("config_cache", v).apply()

    /** 播放器上次用的倍速与画幅，换集/换设备后仍沿用 */
    var speed: Float
        get() = sp.getFloat("speed", 1f)
        set(v) = sp.edit().putFloat("speed", v).apply()

    var aspect: Int
        get() = sp.getInt("aspect", 0)
        set(v) = sp.edit().putInt("aspect", v).apply()

    /** 字幕字号（sp）与延迟（毫秒），跟着播放器全局沿用 */
    var subSize: Int
        get() = sp.getInt("sub_size", 18)
        set(v) = sp.edit().putInt("sub_size", v).apply()

    var subDelayMs: Long
        get() = sp.getLong("sub_delay", 0L)
        set(v) = sp.edit().putLong("sub_delay", v).apply()

    /** 直播缓冲档：0 稳定，1 低延迟 */
    var liveBuffer: Int
        get() = sp.getInt("live_buffer", 0)
        set(v) = sp.edit().putInt("live_buffer", v.coerceIn(0, 1)).apply()

    /** 接口最后一次成功拉取的时间，用于每日自动更新判断 */
    var configAt: Long
        get() = sp.getLong("config_at", 0L)
        set(v) = sp.edit().putLong("config_at", v).apply()

    /** 接口每日自动更新开关 */
    var autoUpdate: Boolean
        get() = sp.getBoolean("auto_update", true)
        set(v) = sp.edit().putBoolean("auto_update", v).apply()

    /** 首页模块开关 */
    var homeHistory: Boolean
        get() = sp.getBoolean("home_history", true)
        set(v) = sp.edit().putBoolean("home_history", v).apply()

    var homeSites: Boolean
        get() = sp.getBoolean("home_sites", true)
        set(v) = sp.edit().putBoolean("home_sites", v).apply()

    /** 按站点记忆倍速：换站点不串味，同一站点换集沿用 */
    fun speedFor(siteKey: String): Float = jsonMap("speed_site")[siteKey]?.toFloatOrNull() ?: 1f

    fun setSpeedFor(siteKey: String, speed: Float) {
        if (!ready || siteKey.isBlank()) return
        val map = jsonMap("speed_site").toMutableMap()
        map[siteKey] = speed.toString()
        putJsonMap("speed_site", map)
    }

    /** 站点隐藏 / 置顶，设置页的站点管理用 */
    fun hiddenSites(): Set<String> = jsonMap("site_hidden").filterValues { it == "1" }.keys

    fun isSiteHidden(key: String): Boolean = jsonMap("site_hidden")[key] == "1"

    fun toggleHiddenSite(key: String): Boolean {
        if (!ready || key.isBlank()) return false
        val map = jsonMap("site_hidden").toMutableMap()
        val hide = map[key] != "1"
        if (hide) map[key] = "1" else map.remove(key)
        putJsonMap("site_hidden", map)
        return hide
    }

    fun pinnedSites(): Set<String> = jsonMap("site_pinned").filterValues { it == "1" }.keys

    fun togglePinSite(key: String): Boolean {
        if (!ready || key.isBlank()) return false
        val map = jsonMap("site_pinned").toMutableMap()
        val pin = map[key] != "1"
        if (pin) map[key] = "1" else map.remove(key)
        putJsonMap("site_pinned", map)
        return pin
    }

    /** 收藏分组：在追 / 看完 / 弃剧 / 空=未分组 */
    fun favGroup(siteKey: String, id: String): String = jsonMap("fav_group")["$siteKey|$id"].orEmpty()

    fun setFavGroup(siteKey: String, id: String, group: String) {
        if (!ready) return
        val map = jsonMap("fav_group").toMutableMap()
        val k = "$siteKey|$id"
        if (group.isBlank()) map.remove(k) else map[k] = group
        putJsonMap("fav_group", map)
    }

    /** 片头片尾标记：introEnd 从 0 起算的毫秒位置，outro 距结尾的毫秒数 */
    data class PlayMark(val introEndMs: Long = 0L, val outroMs: Long = 0L, val skip: Boolean = false)

    fun markFor(vodKey: String): PlayMark {
        val raw = jsonMap("play_mark")[vodKey] ?: return PlayMark()
        val parts = raw.split(",")
        return PlayMark(
            introEndMs = parts.getOrNull(0)?.toLongOrNull() ?: 0L,
            outroMs = parts.getOrNull(1)?.toLongOrNull() ?: 0L,
            skip = parts.getOrNull(2) == "1"
        )
    }

    fun setMark(vodKey: String, mark: PlayMark) {
        if (!ready || vodKey.isBlank()) return
        val map = jsonMap("play_mark").toMutableMap()
        map[vodKey] = "${mark.introEndMs},${mark.outroMs},${if (mark.skip) 1 else 0}"
        putJsonMap("play_mark", map)
    }

    fun clearMark(vodKey: String) {
        if (!ready) return
        val map = jsonMap("play_mark").toMutableMap()
        map.remove(vodKey)
        putJsonMap("play_mark", map)
    }

    const val DEFAULT_UA =
        "Mozilla/5.0 (Linux; Android 12; TV) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/114.0.0.0 Safari/537.36"

    // ---------- 收藏（点播） ----------
    fun favorites(): MutableList<Vod> {
        if (!ready) return mutableListOf()
        return readVods("fav.json").toMutableList()
    }

    fun isFavorite(siteKey: String, id: String): Boolean =
        favorites().any { it.siteKey == siteKey && it.id == id }

    fun toggleFavorite(v: Vod): Boolean {
        if (!ready) return false
        val list = favorites()
        val removed = list.removeAll { it.siteKey == v.siteKey && it.id == v.id }
        if (!removed) list.add(0, v)
        writeVods("fav.json", list)
        return !removed
    }

    // ---------- 搜索历史 ----------
    fun searchHistory(): MutableList<String> {
        if (!ready) return mutableListOf()
        return readStrings("search.json").toMutableList()
    }

    fun addSearch(kw: String) {
        if (kw.isBlank()) return
        val list = searchHistory()
        list.remove(kw)
        list.add(0, kw)
        while (list.size > 20) list.removeAt(list.size - 1)
        writeStrings("search.json", list)
    }

    fun clearSearch() = writeStrings("search.json", emptyList())

    // ---------- 播放历史 ----------
    fun history(): List<HistoryItem> {
        if (!ready) return emptyList()
        val f = File(dir, "history.json")
        if (!f.exists()) return emptyList()
        return runCatching {
            val arr = JSONArray(f.readText())
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                HistoryItem(
                    siteKey = o.optString("siteKey"),
                    vodId = o.optString("vodId"),
                    name = o.optString("name"),
                    pic = o.optString("pic"),
                    lineIndex = o.optInt("lineIndex"),
                    epIndex = o.optInt("epIndex"),
                    position = o.optLong("position"),
                    duration = o.optLong("duration"),
                    updatedAt = o.optLong("updatedAt")
                )
            }
        }.getOrDefault(emptyList())
    }

    fun saveHistory(item: HistoryItem) {
        if (!ready) return
        val list = history().toMutableList()
        list.removeAll { it.siteKey == item.siteKey && it.vodId == item.vodId }
        list.add(0, item)
        while (list.size > 60) list.removeAt(list.size - 1)
        val arr = JSONArray()
        list.forEach {
            arr.put(
                JSONObject().apply {
                    put("siteKey", it.siteKey); put("vodId", it.vodId); put("name", it.name)
                    put("pic", it.pic); put("lineIndex", it.lineIndex); put("epIndex", it.epIndex)
                    put("position", it.position); put("duration", it.duration)
                    put("updatedAt", it.updatedAt)
                }
            )
        }
        runCatching { File(dir, "history.json").writeText(arr.toString()) }
    }

    /** 只删一条播放记录，key 用站点 + 片 id，和收藏一致 */
    fun removeHistory(siteKey: String, vodId: String) {
        if (!ready) return
        val list = history().filterNot { it.siteKey == siteKey && it.vodId == vodId }
        if (list.isEmpty()) {
            runCatching { File(dir, "history.json").delete() }
            return
        }
        val arr = JSONArray()
        list.forEach {
            arr.put(
                JSONObject().apply {
                    put("siteKey", it.siteKey); put("vodId", it.vodId); put("name", it.name)
                    put("pic", it.pic); put("lineIndex", it.lineIndex); put("epIndex", it.epIndex)
                    put("position", it.position); put("duration", it.duration)
                    put("updatedAt", it.updatedAt)
                }
            )
        }
        runCatching { File(dir, "history.json").writeText(arr.toString()) }
    }

    fun clearHistory() {
        if (!ready) return
        runCatching { File(dir, "history.json").delete() }
    }

    // ---------- 直播收藏 ----------
    fun liveFavorites(): List<LiveChannel> {
        if (!ready) return emptyList()
        val f = File(dir, "live_fav.json")
        if (!f.exists()) return emptyList()
        return runCatching {
            val arr = JSONArray(f.readText())
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                LiveChannel(o.optString("name"), o.optString("url"), o.optString("group"), o.optString("logo"), o.optString("tvgId"))
            }
        }.getOrDefault(emptyList())
    }

    fun toggleLiveFavorite(ch: LiveChannel): Boolean {
        if (!ready) return false
        val list = liveFavorites().toMutableList()
        val removed = list.removeAll { it.url == ch.url && it.name == ch.name }
        if (!removed) list.add(0, ch)
        val arr = JSONArray()
        list.forEach {
            arr.put(JSONObject().apply {
                put("name", it.name); put("url", it.url); put("group", it.group)
                put("logo", it.logo); put("tvgId", it.tvgId)
            })
        }
        runCatching { File(dir, "live_fav.json").writeText(arr.toString()) }
        return !removed
    }

    // ---------- 站点健康度（本次运行累计） ----------
    fun bumpSiteFailure(key: String) {
        if (!ready || key.isBlank()) return
        runCatching {
            val counts = siteFailures().toMutableMap()
            counts[key] = (counts[key] ?: 0) + 1
            val obj = JSONObject()
            counts.forEach { (k, v) -> obj.put(k, v) }
            sp.edit().putString("site_fail", obj.toString()).apply()
        }
    }

    fun siteFailures(): Map<String, Int> {
        if (!ready) return emptyMap()
        return runCatching {
            val raw = sp.getString("site_fail", "") ?: ""
            if (raw.isBlank()) return emptyMap()
            val o = JSONObject(raw)
            o.keys().asSequence().associateWith { o.optInt(it, 0) }
        }.getOrDefault(emptyMap())
    }

    fun clearSiteFailures() {
        if (!ready) return
        sp.edit().remove("site_fail").apply()
    }

    fun cacheSize(): Long = runCatching {
        if (!ready) 0L else imageDir.walkTopDown().sumOf { it.length() }
    }.getOrDefault(0L)

    /**
     * 清图片/网络缓存，不动收藏、历史、配置与设置。
     * 优先走 Coil 自己的 DiskCache，避免把正在使用的目录整个删掉（journal 还在，删目录容易后续写失败）。
     */
    @OptIn(coil.annotation.ExperimentalCoilApi::class)
    fun clearCache(): Int = runCatching {
        if (!ready) 0 else {
            val n = imageDir.walkTopDown().count { it.isFile }
            val coilCache = runCatching { com.tvbox.os.App.instance.imageLoader.diskCache }.getOrNull()
            val ok = if (coilCache == null) false else runCatching { coilCache.clear() }.isSuccess
            if (!ok) {
                imageDir.walkTopDown()
                    .filter { it.isFile && it.name != "journal" && it.name != "journal.tmp" }
                    .forEach { runCatching { it.delete() } }
            }
            n
        }
    }.getOrDefault(0)

    // ---------- 导出历史 ----------
    /** CSV，Excel 可直接打开；字段里带逗号/引号会转义 */
    fun historyCsv(): String {
        val head = "名称,站点,集数,进度秒,总时长秒,最后观看\n"
        return head + history().joinToString("\n") { h ->
            listOf(
                h.name, h.siteKey, (h.epIndex + 1).toString(),
                (h.position / 1000).toString(), (h.duration / 1000).toString(),
                java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.US)
                    .format(java.util.Date(h.updatedAt))
            ).joinToString(",") { csvCell(it) }
        }
    }

    /** Markdown 表格，适合贴到笔记或 issue 里 */
    fun historyMarkdown(): String {
        val head = "| 名称 | 站点 | 集数 | 进度 |\n| --- | --- | --- | --- |\n"
        return head + history().joinToString("\n") { h ->
            "| ${h.name.replace("|", "\\|")} | ${h.siteKey} | ${h.epIndex + 1} | " +
                "${h.position / 1000}s / ${h.duration / 1000}s |"
        }
    }

    private fun csvCell(v: String): String {
        val need = v.contains(',') || v.contains('"') || v.contains('\n')
        val esc = v.replace("\"", "\"\"")
        return if (need) "\"$esc\"" else esc
    }

    // ---------- 备份 / 迁移 ----------
    /** 导出设置、收藏、历史与直播收藏为一段 JSON，方便换机或重装 */
    fun exportBackup(): String {
        val root = JSONObject()
        root.put("app", "TVboxOS")
        root.put("version", 1)
        root.put("configUrl", configUrl)
        root.put("extraLive", extraLive)
        root.put("epgUrl", epgUrl)
        root.put("ua", userAgent)
        root.put("fav", vodsToArray(favorites()))
        root.put("liveFav", JSONArray().also { arr ->
            liveFavorites().forEach {
                arr.put(JSONObject().apply {
                    put("name", it.name); put("url", it.url); put("group", it.group)
                    put("logo", it.logo); put("tvgId", it.tvgId)
                })
            }
        })
        root.put("history", JSONArray().also { arr ->
            history().forEach {
                arr.put(JSONObject().apply {
                    put("siteKey", it.siteKey); put("vodId", it.vodId); put("name", it.name)
                    put("pic", it.pic); put("lineIndex", it.lineIndex); put("epIndex", it.epIndex)
                    put("position", it.position); put("duration", it.duration)
                    put("updatedAt", it.updatedAt)
                })
            }
        })
        return root.toString()
    }

    /** 从备份 JSON 恢复，返回恢复条数，格式不对时抛异常 */
    fun importBackup(text: String): Int {
        val root = JSONObject(text)
        require(root.optInt("version", 0) >= 1 && root.has("fav")) { "不是 TVbox OS 的备份文件" }
        if (!ready) throw IllegalStateException("存储还没准备好")
        var n = 0

        val favArr = root.optJSONArray("fav") ?: JSONArray()
        val favs = (0 until favArr.length()).mapNotNull { i ->
            favArr.optJSONObject(i)?.let {
                Vod(
                    it.optString("siteKey"), it.optString("id"), it.optString("name"),
                    it.optString("pic"), it.optString("remarks"), it.optString("year"),
                    it.optString("area"), it.optString("typeName")
                )
            }
        }
        writeVods("fav.json", favs)
        n += favs.size

        val liveArr = root.optJSONArray("liveFav") ?: JSONArray()
        val lives = (0 until liveArr.length()).mapNotNull { i ->
            liveArr.optJSONObject(i)?.let {
                LiveChannel(
                    it.optString("name"), it.optString("url"), it.optString("group"),
                    it.optString("logo"), it.optString("tvgId")
                )
            }
        }
        val liveJson = JSONArray().also { arr ->
            lives.forEach {
                arr.put(JSONObject().apply {
                    put("name", it.name); put("url", it.url); put("group", it.group)
                    put("logo", it.logo); put("tvgId", it.tvgId)
                })
            }
        }
        runCatching { File(dir, "live_fav.json").writeText(liveJson.toString()) }
        n += lives.size

        val hisArr = root.optJSONArray("history") ?: JSONArray()
        val his = (0 until hisArr.length()).mapNotNull { i ->
            hisArr.optJSONObject(i)?.let {
                HistoryItem(
                    it.optString("siteKey"), it.optString("vodId"), it.optString("name"),
                    it.optString("pic"), it.optInt("lineIndex"), it.optInt("epIndex"),
                    it.optLong("position"), it.optLong("duration"), it.optLong("updatedAt")
                )
            }
        }
        clearHistory()
        his.reversed().forEach { saveHistory(it) }
        n += his.size

        root.optString("configUrl").takeIf { it.isNotBlank() }?.let { configUrl = it }
        root.optString("extraLive").takeIf { it.isNotBlank() }?.let { extraLive = it }
        root.optString("epgUrl").takeIf { it.isNotBlank() }?.let { epgUrl = it }
        root.optString("ua").takeIf { it.isNotBlank() }?.let { userAgent = it }
        return n
    }

    private fun vodsToArray(list: List<Vod>): JSONArray = JSONArray().also { arr ->
        list.forEach {
            arr.put(JSONObject().apply {
                put("siteKey", it.siteKey); put("id", it.id); put("name", it.name)
                put("pic", it.pic); put("remarks", it.remarks); put("year", it.year)
                put("area", it.area); put("typeName", it.typeName)
            })
        }
    }

    // ---------- 内部 ----------
    private fun readVods(name: String): List<Vod> {
        val f = File(dir, name)
        if (!f.exists()) return emptyList()
        return runCatching {
            val arr = JSONArray(f.readText())
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                Vod(o.optString("siteKey"), o.optString("id"), o.optString("name"), o.optString("pic"), o.optString("remarks"), o.optString("year"), o.optString("area"), o.optString("typeName"))
            }
        }.getOrDefault(emptyList())
    }

    private fun writeVods(name: String, list: List<Vod>) {
        val arr = JSONArray()
        list.forEach {
            arr.put(JSONObject().apply {
                put("siteKey", it.siteKey); put("id", it.id); put("name", it.name)
                put("pic", it.pic); put("remarks", it.remarks); put("year", it.year)
                put("area", it.area); put("typeName", it.typeName)
            })
        }
        runCatching { File(dir, name).writeText(arr.toString()) }
    }

    private fun readStrings(name: String): List<String> {
        val f = File(dir, name)
        if (!f.exists()) return emptyList()
        return runCatching {
            val arr = JSONArray(f.readText())
            (0 until arr.length()).map { arr.getString(it) }
        }.getOrDefault(emptyList())
    }

    private fun jsonMap(name: String): Map<String, String> {
        if (!ready) return emptyMap()
        return runCatching {
            val raw = sp.getString(name, "") ?: ""
            if (raw.isBlank()) return emptyMap()
            val o = JSONObject(raw)
            o.keys().asSequence().associateWith { o.optString(it, "") }
        }.getOrDefault(emptyMap())
    }

    private fun putJsonMap(name: String, map: Map<String, String>) {
        val o = JSONObject()
        map.forEach { (k, v) -> o.put(k, v) }
        sp.edit().putString(name, o.toString()).apply()
    }

    private fun writeStrings(name: String, list: List<String>) {
        val arr = JSONArray()
        list.forEach { arr.put(it) }
        runCatching { File(dir, name).writeText(arr.toString()) }
    }
}
