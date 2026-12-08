package com.tvbox.os.data

import android.content.Context
import android.content.SharedPreferences
import com.tvbox.os.data.HistoryItem
import com.tvbox.os.data.LiveChannel
import com.tvbox.os.data.Vod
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

    fun init(c: Context) {
        sp = c.getSharedPreferences("tvbox_os", Context.MODE_PRIVATE)
        dir = File(c.filesDir, "data").apply { mkdirs() }
    }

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

    var lastSiteKey: String
        get() = sp.getString("last_site", "") ?: ""
        set(v) = sp.edit().putString("last_site", v).apply()

    var gridColumns: Int
        get() = sp.getInt("grid_columns", 0)
        set(v) = sp.edit().putInt("grid_columns", v).apply()

    var bufferMs: Int
        get() = sp.getInt("buffer_ms", 8000)
        set(v) = sp.edit().putInt("buffer_ms", v).apply()

    const val DEFAULT_UA =
        "Mozilla/5.0 (Linux; Android 12; TV) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/114.0.0.0 Safari/537.36"

    // ---------- 收藏（点播） ----------
    fun favorites(): MutableList<Vod> = readVods("fav.json").toMutableList()

    fun isFavorite(siteKey: String, id: String): Boolean =
        favorites().any { it.siteKey == siteKey && it.id == id }

    fun toggleFavorite(v: Vod): Boolean {
        val list = favorites()
        val removed = list.removeAll { it.siteKey == v.siteKey && it.id == v.id }
        if (!removed) list.add(0, v)
        writeVods("fav.json", list)
        return !removed
    }

    // ---------- 搜索历史 ----------
    fun searchHistory(): MutableList<String> = readStrings("search.json").toMutableList()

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

    fun clearHistory() = runCatching { File(dir, "history.json").delete() }

    // ---------- 直播收藏 ----------
    fun liveFavorites(): List<LiveChannel> {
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

    fun cacheSize(): Long {
        val cache = File("${dir.parentFile}/cache")
        return (dir.walkTopDown().sumOf { it.length() }) + (cache.walkTopDown().sumOf { it.length() })
    }

    fun clearCache(): Int {
        var n = 0
        dir.listFiles()?.forEach { if (it.name != "history.json") { it.delete(); n++ } }
        File("${dir.parentFile}/cache").deleteRecursively()
        return n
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

    private fun writeStrings(name: String, list: List<String>) {
        val arr = JSONArray()
        list.forEach { arr.put(it) }
        runCatching { File(dir, name).writeText(arr.toString()) }
    }
}
