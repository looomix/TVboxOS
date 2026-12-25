package com.tvbox.os.data

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import coil.imageLoader
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import com.tvbox.os.util.AtomicFiles
import com.tvbox.os.util.tr

/**
 * 轻量持久化：设置走 SharedPreferences，列表类数据走 files/data 下的 JSON 文件。
 * 不引入 Room / KSP，保证构建稳定、包体小。
 */
private const val CONFIG_CACHE_FILE = "config_cache.json"
private const val LEGACY_CONFIG_CACHE_KEY = "config_cache"
/** 备份文件上限：正常备份只有几十 KB，超过 2MB 基本是粘错了内容 */
private const val MAX_BACKUP_CHARS = 2_000_000
private const val MAX_BACKUP_ITEMS = 5_000
private const val MAX_BACKUP_FIELD_CHARS = 2_048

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

    /** 保护 jsonMap 的「读-改-写」，避免多处同时写不同 key 时互相覆盖 */
    private val mapLock = Any()

    private inline fun mutateMap(name: String, block: (MutableMap<String, String>) -> Unit) {
        synchronized(mapLock) {
            val map = jsonMap(name).toMutableMap()
            block(map)
            putJsonMap(name, map)
        }
    }

    /** 供网络层等外部判断是否已初始化（单测中未 init 时安全回落） */
    val isReady: Boolean get() = ready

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
        get() {
            if (!ready) return ""
            val main = runCatching {
                File(dir, CONFIG_CACHE_FILE).takeIf { it.exists() && it.length() > 0 }?.readText()
            }.getOrNull()
            if (!main.isNullOrBlank()) return main
            // 主文件丢失或损坏时读备份
            val backup = runCatching {
                File(dir, "$CONFIG_CACHE_FILE.bak").takeIf { it.exists() && it.length() > 0 }?.readText()
            }.getOrNull()
            if (!backup.isNullOrBlank()) return backup
            // 旧版本把缓存存在 SharedPreferences：首次读取时迁移到文件并清掉旧键
            val legacy = runCatching { sp.getString(LEGACY_CONFIG_CACHE_KEY, "") }.getOrNull().orEmpty()
            if (legacy.isNotBlank()) {
                writeAtomic(CONFIG_CACHE_FILE, legacy, keepBackup = true)
                runCatching { sp.edit().remove(LEGACY_CONFIG_CACHE_KEY).apply() }
            }
            return legacy
        }
        set(v) {
            if (!ready) return
            if (v.isBlank()) {
                runCatching { File(dir, CONFIG_CACHE_FILE).delete() }
                runCatching { File(dir, "$CONFIG_CACHE_FILE.bak").delete() }
            } else {
                writeAtomic(CONFIG_CACHE_FILE, v, keepBackup = true)
            }
            if (sp.contains(LEGACY_CONFIG_CACHE_KEY)) runCatching { sp.edit().remove(LEGACY_CONFIG_CACHE_KEY).apply() }
        }

    /** 播放器上次用的倍速与画幅，换集/换设备后仍沿用 */
    var speed: Float
        get() = sp.getFloat("speed", 1f).let { if (it.isFinite()) it.coerceIn(0.25f, 4f) else 1f }
        set(v) = sp.edit().putFloat("speed", if (v.isFinite()) v.coerceIn(0.25f, 4f) else 1f).apply()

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

    // ---------- 主题（0 深色 / 1 浅色 / 2 跟随系统（默认）/ 3 极夜黑 / 4 墨绿 / 5 琥珀 / 6 紫罗兰 / 7 晨雾白 / 8 暖阳米） ----------
    var theme: Int
        get() = sp.getInt("theme", 2)
        set(v) = sp.edit().putInt("theme", v.coerceIn(0, 8)).apply()

    // ---------- DNS 预设（0 系统 / 1 Google / 2 Cloudflare / 3 Quad9） ----------
    var dnsMode: Int
        get() = sp.getInt("dns_mode", 0)
        set(v) = sp.edit().putInt("dns_mode", v.coerceIn(0, 3)).apply()

    /** 自定义 DNS 服务器地址（可选，覆盖预设） */
    var dnsCustom: String
        get() = sp.getString("dns_custom", "") ?: ""
        set(v) = sp.edit().putString("dns_custom", v.trim()).apply()

    // ---------- 无痕模式：不写入收藏/历史 ----------
    var incognito: Boolean
        get() = sp.getBoolean("incognito", false)
        set(v) = sp.edit().putBoolean("incognito", v).apply()

    // ---------- 首次启动隐私说明已确认 ----------
    var privacyAccepted: Boolean
        get() = sp.getBoolean("privacy_accepted", false)
        set(v) = sp.edit().putBoolean("privacy_accepted", v).apply()

    // ---------- EPG 节目单：时区偏移（分钟）与上次拉取时间 ----------
    var epgOffsetMin: Int
        get() = sp.getInt("epg_offset", 0)
        set(v) = sp.edit().putInt("epg_offset", v).apply()

    var epgFetchedAt: Long
        get() = sp.getLong("epg_fetched_at", 0L)
        set(v) = sp.edit().putLong("epg_fetched_at", v).apply()

    var epgAutoRefresh: Boolean
        get() = sp.getBoolean("epg_auto_refresh", true)
        set(v) = sp.edit().putBoolean("epg_auto_refresh", v).apply()

    // ---------- 追更日历（收藏影片的期望更新日，键 siteKey|vodId -> 周几 1..7） ----------
    fun followDays(): Map<String, String> = jsonMap("follow_days")

    fun setFollowDay(siteKey: String, id: String, day: Int) {
        if (!ready) return
        mutateMap("follow_days") { it["$siteKey|$id"] = day.toString() }
    }

    fun clearFollowDay(siteKey: String, id: String) {
        if (!ready) return
        mutateMap("follow_days") { it.remove("$siteKey|$id") }
    }

    /** 每条影片记忆的音轨选择：vodKey -> 音轨序号 */
    fun audioPref(vodKey: String): Int = jsonMap("audio_pref")[vodKey]?.toIntOrNull() ?: -1

    fun setAudioPref(vodKey: String, index: Int) {
        if (!ready || vodKey.isBlank()) return
        mutateMap("audio_pref") { it[vodKey] = index.toString() }
    }

    /** 站点测速结果：站点 key -> 延迟毫秒 */
    fun siteLatency(): Map<String, String> = jsonMap("site_latency")

    fun setSiteLatency(key: String, ms: Long) {
        if (!ready || key.isBlank()) return
        mutateMap("site_latency") { it[key] = ms.toString() }
    }

    /** 首页模块开关 */
    var homeHistory: Boolean
        get() = sp.getBoolean("home_history", true)
        set(v) = sp.edit().putBoolean("home_history", v).apply()

    var homeSites: Boolean
        get() = sp.getBoolean("home_sites", true)
        set(v) = sp.edit().putBoolean("home_sites", v).apply()

    // ---------- 播放器内核：0 ExoPlayer（默认） / 1 mpv 软解 ----------
    var playerKernel: Int
        get() = sp.getInt("player_kernel", 0)
        set(v) = sp.edit().putInt("player_kernel", v.coerceIn(0, 1)).apply()

    // ---------- 多语言：system 跟随系统 / en / zh-Hans / zh-Hant / fr / de / es / pt / ja / ko / ru / hi ----------
    // 旧版本把语言存成 Int（0 系统 / 1 简中 / 2 英文 / 3 阿拉伯语），读取时自动迁移
    var language: String
        get() {
            val raw = sp.all["language"] ?: return "system"
            if (raw is String) return raw.ifBlank { "system" }
            return when ((raw as? Number)?.toInt()) {
                1 -> "zh-Hans"
                2 -> "en"
                3 -> "en"
                else -> "system"
            }
        }
        set(v) = sp.edit().putString("language", com.tvbox.os.util.AppLanguage.fromKey(v).key).apply()

    // ---------- mpv 图形字幕：自动加载内封 PGS / VobSub / DVD 字幕 ----------
    var graphicSubs: Boolean
        get() = sp.getBoolean("graphic_subs", true)
        set(v) = sp.edit().putBoolean("graphic_subs", v).apply()

    // ---------- 多画面并发路数上限（1~4） ----------
    var multiViewMax: Int
        get() = sp.getInt("multiview_max", 4)
        set(v) = sp.edit().putInt("multiview_max", v.coerceIn(2, 4)).apply()

    /** mpv 原生库是否在本机加载失败（ABI 缺失/系统限制）。失败后不再展示 mpv 入口 */
    var mpvNativeBroken: Boolean
        get() = sp.getBoolean("mpv_native_broken", false)
        set(v) = sp.edit().putBoolean("mpv_native_broken", v).apply()

    /** Exo 的 RTMP 原生库（librtmp-jni）是否加载失败；16KB 页设备上会触发，之后 RTMP 改走 mpv */
    var rtmpNativeBroken: Boolean
        get() = sp.getBoolean("rtmp_native_broken", false)
        set(v) = sp.edit().putBoolean("rtmp_native_broken", v).apply()

    /** 当前设备能否跑 mpv（原生库要求 Android 8.0 / API 26，且实际 dlopen 没失败） */
    val mpvAvailable: Boolean
        get() = android.os.Build.VERSION.SDK_INT >= 26 && !mpvNativeBroken

    /** 实际生效内核：老设备强制回落 ExoPlayer */
    val effectiveKernel: Int get() = if (mpvAvailable) playerKernel else 0

    // ---------- 增强能力开关：默认 opt-in，避免影响轻量空壳定位 ----------
    /** 片头片尾自动跳过（需先标记） */
    var autoSkipIntro: Boolean
        get() = sp.getBoolean("auto_skip_intro", false)
        set(v) = sp.edit().putBoolean("auto_skip_intro", v).apply()

    /** 手机端切后台继续播放 */
    var backgroundAudio: Boolean
        get() = sp.getBoolean("background_audio", false)
        set(v) = sp.edit().putBoolean("background_audio", v).apply()

    /** 硬解失败自动降级软解 */
    var hwDecFallback: Boolean
        get() = sp.getBoolean("hw_dec_fallback", true)
        set(v) = sp.edit().putBoolean("hw_dec_fallback", v).apply()

    /** 直播失效线路自动切换 */
    var liveAutoSwitch: Boolean
        get() = sp.getBoolean("live_auto_switch", true)
        set(v) = sp.edit().putBoolean("live_auto_switch", v).apply()

    // ---------- 播放稳定性（弱网自愈与缓冲策略） ----------
    /** 点播磁盘缓存上限（MB），0 表示关闭；默认 512MB */
    var exoCacheMb: Int
        get() = sp.getInt("exo_cache_mb", 512)
        set(v) = sp.edit().putInt("exo_cache_mb", v.coerceIn(0, 4096)).apply()

    /** 缓冲档：0 省流 / 1 标准 / 2 稳定 */
    var bufferProfile: Int
        get() = sp.getInt("buffer_profile", 1)
        set(v) = sp.edit().putInt("buffer_profile", v.coerceIn(0, 2)).apply()

    /** 同一条源失败后原地重连次数（0~3） */
    var playbackRetryLimit: Int
        get() = sp.getInt("playback_retry_limit", 1)
        set(v) = sp.edit().putInt("playback_retry_limit", v.coerceIn(0, 3)).apply()

    /** 换源次数上限（0~3） */
    var sourceSwitchLimit: Int
        get() = sp.getInt("source_switch_limit", 2)
        set(v) = sp.edit().putInt("source_switch_limit", v.coerceIn(0, 3)).apply()

    /** 下一集预取（仅点播、仅 WiFi 生效） */
    var preloadNext: Boolean
        get() = sp.getBoolean("preload_next", false)
        set(v) = sp.edit().putBoolean("preload_next", v).apply()

    /** 播放期间保持 WiFi 高性能锁，减少长片/直播被系统休眠断流 */
    var wifiLock: Boolean
        get() = sp.getBoolean("wifi_lock", true)
        set(v) = sp.edit().putBoolean("wifi_lock", v).apply()

    /** 网络恢复后自动从当前位置重试 */
    var netAutoResume: Boolean
        get() = sp.getBoolean("net_auto_resume", true)
        set(v) = sp.edit().putBoolean("net_auto_resume", v).apply()

    /** mpv 是否优先硬解。默认硬解：手机/盒子软解扛不住 4K/8K 高码率直播，
     *  个别老编码硬解起不来时用户可在 mpv 控制条手动切回软解 */
    var mpvHwDec: Boolean
        get() = sp.getBoolean("mpv_hwdec", true)
        set(v) = sp.edit().putBoolean("mpv_hwdec", v).apply()

    /** 线路最近一次失败时间：站点|影片|线路 -> 毫秒时间戳 */
    fun lineFailedAt(siteKey: String, vodId: String, line: Int): Long =
        jsonMap("line_fail")["$siteKey|$vodId|$line"]?.toLongOrNull() ?: 0L

    fun markLineFailed(siteKey: String, vodId: String, line: Int) {
        if (!ready || siteKey.isBlank() || vodId.isBlank()) return
        val now = System.currentTimeMillis()
        mutateMap("line_fail") { map ->
            map["$siteKey|$vodId|$line"] = now.toString()
            // 只保留最近 7 天、最多 200 条：长期使用后这里会一直加，不清会撑大 prefs
            val alive = map.entries
                .filter { now - (it.value.toLongOrNull() ?: 0L) < 7L * 24 * 3600 * 1000 }
                .sortedByDescending { it.value.toLongOrNull() ?: 0L }
                .take(200)
            map.clear()
            alive.forEach { (k, v) -> map[k] = v }
        }
    }

    /** 6 小时内失败过的线路，换源时排到最后 */
    fun lineFailedRecently(siteKey: String, vodId: String, line: Int, windowMs: Long = 6 * 60 * 60 * 1000L): Boolean {
        val at = lineFailedAt(siteKey, vodId, line)
        return at > 0 && System.currentTimeMillis() - at < windowMs
    }

    // ---------- TMDB 元数据 ----------
    var tmdbEnabled: Boolean
        get() = sp.getBoolean("tmdb_enabled", false)
        set(v) = sp.edit().putBoolean("tmdb_enabled", v).apply()

    /** 用户在设置页覆盖的 Bearer Token（为空则用 BuildConfig 内置值） */
    var tmdbBearerOverride: String
        get() = sp.getString("tmdb_bearer_override", "") ?: ""
        set(v) = sp.edit().putString("tmdb_bearer_override", v.trim()).apply()

    /** TMDB 剧集元数据缓存：vodKey -> JSON，24 小时有效（超过 400 条时按更新时间裁到 300 条） */
    fun tmdbCache(key: String): String? = jsonMap("tmdb_cache")[key]

    fun setTmdbCache(key: String, json: String) {
        if (!ready || key.isBlank()) return
        mutateMap("tmdb_cache") { map ->
            map[key] = json
            if (map.size > 400) {
                val keep = map.entries
                    .sortedByDescending { runCatching { JSONObject(it.value).optLong("fetchedAt") }.getOrDefault(0L) }
                    .take(300)
                map.clear()
                keep.forEach { map[it.key] = it.value }
            }
        }
    }

    /** 按站点记忆倍速：换站点不串味，同一站点换集沿用 */
    fun speedFor(siteKey: String): Float = jsonMap("speed_site")[siteKey]?.toFloatOrNull() ?: 1f

    fun setSpeedFor(siteKey: String, speed: Float) {
        if (!ready || siteKey.isBlank()) return
        mutateMap("speed_site") { it[siteKey] = speed.toString() }
    }

    /** 站点隐藏 / 置顶，设置页的站点管理用 */
    fun hiddenSites(): Set<String> = jsonMap("site_hidden").filterValues { it == "1" }.keys

    fun isSiteHidden(key: String): Boolean = jsonMap("site_hidden")[key] == "1"

    fun toggleHiddenSite(key: String): Boolean {
        if (!ready || key.isBlank()) return false
        var hide = false
        mutateMap("site_hidden") { map ->
            hide = map[key] != "1"
            if (hide) map[key] = "1" else map.remove(key)
        }
        return hide
    }

    fun pinnedSites(): Set<String> = jsonMap("site_pinned").filterValues { it == "1" }.keys

    fun togglePinSite(key: String): Boolean {
        if (!ready || key.isBlank()) return false
        var pin = false
        mutateMap("site_pinned") { map ->
            pin = map[key] != "1"
            if (pin) map[key] = "1" else map.remove(key)
        }
        return pin
    }

    /** 收藏分组：在追 / 看完 / 弃剧 / 空=未分组 */
    fun favGroup(siteKey: String, id: String): String = jsonMap("fav_group")["$siteKey|$id"].orEmpty()

    fun setFavGroup(siteKey: String, id: String, group: String) {
        if (!ready) return
        val k = "$siteKey|$id"
        mutateMap("fav_group") { map ->
            if (group.isBlank()) map.remove(k) else map[k] = group
        }
    }

    /**
     * 片头片尾标记：introEnd 从 0 起算的毫秒位置；
     * outro 用「占整片时长的比例」记录，避免换集后时长不同导致提前跳集；
     * outroMs 保留为旧备份格式（比例为空时回退使用）。
     */
    data class PlayMark(
        val introEndMs: Long = 0L,
        val outroMs: Long = 0L,
        val skip: Boolean = false,
        val outroRatio: Float = 0f
    )

    fun markFor(vodKey: String): PlayMark {
        val raw = jsonMap("play_mark")[vodKey] ?: return PlayMark()
        val parts = raw.split(",")
        return PlayMark(
            introEndMs = parts.getOrNull(0)?.toLongOrNull() ?: 0L,
            outroMs = parts.getOrNull(1)?.toLongOrNull() ?: 0L,
            skip = parts.getOrNull(2) == "1",
            outroRatio = parts.getOrNull(3)?.toFloatOrNull() ?: 0f
        )
    }

    fun setMark(vodKey: String, mark: PlayMark) {
        if (!ready || vodKey.isBlank()) return
        val value = "${mark.introEndMs},${mark.outroMs},${if (mark.skip) 1 else 0},${mark.outroRatio}"
        mutateMap("play_mark") { it[vodKey] = value }
    }

    fun clearMark(vodKey: String) {
        if (!ready) return
        mutateMap("play_mark") { it.remove(vodKey) }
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
        // 无痕模式：不写收藏
        if (!ready || incognito) return false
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
        // 无痕模式：不写搜索历史
        if (kw.isBlank() || incognito) return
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
            (0 until arr.length()).mapNotNull { i ->
                // 单条脏数据只丢自己，不能让整份历史变空
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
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
        // 无痕模式：完全不写观看历史
        if (!ready || incognito) return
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
        writeAtomic("history.json", arr.toString())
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
        writeAtomic("history.json", arr.toString())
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
            // 逐条容错：单条脏数据只跳过它自己，不能把整份收藏都吞掉
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                LiveChannel(o.optString("name"), o.optString("url"), o.optString("group"), o.optString("logo"), o.optString("tvgId"))
            }.filter { it.url.isNotBlank() }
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
            val coilCache = runCatching { com.tvbox.os.App.context.imageLoader.diskCache }.getOrNull()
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
        val head = tr("名称,站点,集数,进度秒,总时长秒,最后观看\n")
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
        val head = tr("| 名称 | 站点 | 集数 | 进度 |\n| --- | --- | --- | --- |\n")
        return head + history().joinToString("\n") { h ->
            "| ${h.name.replace("|", "\\|")} | ${h.siteKey} | ${h.epIndex + 1} | " +
                "${h.position / 1000}s / ${h.duration / 1000}s |"
        }
    }

    private fun csvCell(v: String): String {
        // Excel 公式注入：以 = + - @ 或制表符/回车开头的单元格前置单引号
        val safe = if (v.startsWith("=") || v.startsWith("+") || v.startsWith("-") ||
            v.startsWith("@") || v.startsWith("\t") || v.startsWith("\r")
        ) "'$v" else v
        val need = safe.contains(',') || safe.contains('"') || safe.contains('\n')
        val esc = safe.replace("\"", "\"\"")
        return if (need) "\"$esc\"" else esc
    }

    // ---------- 备份 / 迁移 ----------
    /** 导出全部设置、收藏、历史与直播收藏为一段 JSON，方便换机或重装 */
    fun exportBackup(): String {
        val root = JSONObject()
        root.put("app", "TVboxOS")
        root.put("version", 2)
        // v1 兼容字段：老版本 importer 依赖这些顶层键
        root.put("configUrl", configUrl)
        root.put("extraLive", extraLive)
        root.put("epgUrl", epgUrl)
        root.put("ua", userAgent)

        val s = JSONObject()
        s.put("speed", speed); s.put("aspect", aspect)
        s.put("subSize", subSize); s.put("subDelayMs", subDelayMs)
        s.put("liveBuffer", liveBuffer); s.put("autoUpdate", autoUpdate)
        s.put("theme", theme); s.put("dnsMode", dnsMode); s.put("dnsCustom", dnsCustom)
        s.put("incognito", incognito); s.put("epgOffsetMin", epgOffsetMin)
        s.put("epgAutoRefresh", epgAutoRefresh); s.put("homeHistory", homeHistory)
        s.put("homeSites", homeSites); s.put("playerKernel", playerKernel)
        s.put("language", language); s.put("graphicSubs", graphicSubs)
        s.put("multiViewMax", multiViewMax); s.put("tmdbEnabled", tmdbEnabled)
        s.put("tmdbBearerOverride", tmdbBearerOverride)
        s.put("autoSkipIntro", autoSkipIntro); s.put("backgroundAudio", backgroundAudio)
        s.put("hwDecFallback", hwDecFallback); s.put("liveAutoSwitch", liveAutoSwitch)
        // 结构化 map 原样带出，避免导入后丢失分组/倍速/标记
        s.put("followDays", jsonMap("follow_days").toJsonObject())
        s.put("audioPref", jsonMap("audio_pref").toJsonObject())
        s.put("speedSite", jsonMap("speed_site").toJsonObject())
        s.put("favGroup", jsonMap("fav_group").toJsonObject())
        s.put("playMark", jsonMap("play_mark").toJsonObject())
        root.put("settings", s)

        root.put("fav", vodsToArray(favorites()))
        root.put("liveFav", JSONArray().also { arr ->
            liveFavorites().forEach {
                arr.put(JSONObject().apply {
                    put("name", it.name); put("url", it.url); put("group", it.group)
                    put("logo", it.logo); put("tvgId", it.tvgId)
                })
            }
        })
        root.put("history", JSONArray().also { arr -> history().forEach { arr.put(it.toJson()) } })
        return root.toString()
    }

    private fun Map<String, String>.toJsonObject(): JSONObject = JSONObject().also {
        forEach { (k, v) -> runCatching { it.put(k, v) } }
    }

    private fun HistoryItem.toJson(): JSONObject = JSONObject().apply {
        put("siteKey", siteKey); put("vodId", vodId); put("name", name)
        put("pic", pic); put("lineIndex", lineIndex); put("epIndex", epIndex)
        put("position", position); put("duration", duration); put("updatedAt", updatedAt)
    }

    /**
     * 从备份 JSON 恢复，返回恢复条数，格式不对时抛异常。
     *
     * 两阶段：先把文件内容完整解析并校验（不碰任何已有数据），全部合法后才写入；
     * 写入阶段若意外失败，用快照把数据文件与 SharedPreferences 一起回滚，避免留下半恢复状态。
     */
    fun importBackup(text: String): Int {
        if (text.length > MAX_BACKUP_CHARS) throw IllegalArgumentException(tr("备份内容过大，已取消导入"))
        val root = runCatching { JSONObject(text) }.getOrElse { throw IllegalArgumentException(tr("备份格式不对")) }
        require(root.optInt("version", 0) in 1..2 && root.has("fav")) { tr("不是 TVbox OS 的备份文件") }
        if (!ready) throw IllegalStateException(tr("存储还没准备好"))

        // ---- 第一阶段：完整解析、校验，不写任何文件 ----
        fun <T> parseArray(name: String, mapper: (JSONObject) -> T?): List<T> {
            if (!root.has(name) || root.isNull(name)) return emptyList()
            // 字段存在但类型不对时直接报错，不能当成空列表把用户原有数据覆盖掉
            val arr = root.optJSONArray(name) ?: throw IllegalArgumentException(tr("备份格式不对"))
            if (arr.length() > MAX_BACKUP_ITEMS) throw IllegalArgumentException(tr("备份格式不对"))
            return (0 until arr.length()).mapNotNull { i -> arr.optJSONObject(i)?.let { runCatching { mapper(it) }.getOrNull() } }
        }
        fun JSONObject.s(key: String): String = optString(key).take(MAX_BACKUP_FIELD_CHARS)

        val favs = parseArray("fav") {
            val siteKey = it.s("siteKey"); val id = it.s("id"); val name = it.s("name")
            if (siteKey.isBlank() || id.isBlank()) null else Vod(
                siteKey, id, name, it.s("pic"), it.s("remarks"), it.s("year"), it.s("area"), it.s("typeName")
            )
        }
        val lives = parseArray("liveFav") {
            val url = it.s("url")
            if (url.isBlank()) null else LiveChannel(
                it.s("name"), url, it.s("group"), it.s("logo"), it.s("tvgId")
            )
        }
        val his = parseArray("history") {
            val siteKey = it.s("siteKey"); val vodId = it.s("vodId"); val name = it.s("name")
            if (siteKey.isBlank() || vodId.isBlank()) null else HistoryItem(
                siteKey, vodId, name, it.s("pic"),
                it.optInt("lineIndex").coerceAtLeast(0), it.optInt("epIndex").coerceAtLeast(0),
                it.optLong("position").coerceAtLeast(0L), it.optLong("duration").coerceAtLeast(0L),
                it.optLong("updatedAt").coerceAtLeast(0L)
            )
        }
        if (root.has("settings") && !root.isNull("settings") && root.optJSONObject("settings") == null) {
            throw IllegalArgumentException(tr("备份格式不对"))
        }
        val settings = root.optJSONObject("settings")
        // 把要写入的设置先解析成「可直接执行的列表」，避免写一半才发现某个字段类型错误
        val settingOps = mutableListOf<() -> Unit>()
        val v1ConfigUrl = root.s("configUrl").takeIf { it.isNotBlank() && it.startsWith("http") }
        val v1ExtraLive = root.s("extraLive").takeIf { it.isNotBlank() }
        val v1Epg = root.s("epgUrl").takeIf { it.isNotBlank() && it.startsWith("http") }
        val v1Ua = root.s("ua").takeIf { it.isNotBlank() }
        if (settings != null) {
            fun bool(k: String, setter: (Boolean) -> Unit) { if (settings.has(k)) settingOps += { setter(settings.optBoolean(k)) } }
            fun int(k: String, setter: (Int) -> Unit) { if (settings.has(k)) settingOps += { setter(settings.optInt(k)) } }
            fun long(k: String, setter: (Long) -> Unit) { if (settings.has(k)) settingOps += { setter(settings.optLong(k).coerceAtLeast(0L)) } }
            fun flt(k: String, setter: (Float) -> Unit) {
                if (settings.has(k)) {
                    val v = runCatching { settings.getDouble(k).toFloat() }.getOrElse { settings.optString(k).toFloatOrNull() ?: 1f }
                    settingOps += { setter(if (v.isFinite()) v.coerceIn(0.25f, 4f) else 1f) }
                }
            }
            fun str(k: String, setter: (String) -> Unit) { if (settings.has(k)) settingOps += { setter(settings.optString(k).take(MAX_BACKUP_FIELD_CHARS)) } }
            flt("speed", { speed = it }); int("aspect", { aspect = it.coerceIn(0, 5) })
            int("subSize", { subSize = it.coerceIn(10, 40) }); long("subDelayMs", { subDelayMs = it.coerceIn(0L, 60_000L) })
            int("liveBuffer", { liveBuffer = it }); bool("autoUpdate", { autoUpdate = it })
            int("theme", { theme = it }); int("dnsMode", { dnsMode = it })
            str("dnsCustom", { dnsCustom = if (it.startsWith("http://") || it.startsWith("https://")) it else "" })
            bool("incognito", { incognito = it }); int("epgOffsetMin", { epgOffsetMin = it.coerceIn(-720, 720) })
            bool("epgAutoRefresh", { epgAutoRefresh = it }); bool("homeHistory", { homeHistory = it })
            bool("homeSites", { homeSites = it }); int("playerKernel", { playerKernel = it.coerceIn(0, 1) })
            if (settings.has("language")) {
                val rawLang = settings.opt("language")
                val key = when (rawLang) {
                    is String -> rawLang
                    is Number -> when (rawLang.toInt()) { 1 -> "zh-Hans"; 2 -> "en"; 3 -> "en"; else -> "system" }
                    else -> "system"
                }
                val normalized = com.tvbox.os.util.AppLanguage.fromKey(key).key
                settingOps += { language = normalized }
            }
            bool("graphicSubs", { graphicSubs = it })
            int("multiViewMax", { multiViewMax = it }); bool("tmdbEnabled", { tmdbEnabled = it })
            str("tmdbBearerOverride", { tmdbBearerOverride = it })
            bool("autoSkipIntro", { autoSkipIntro = it }); bool("backgroundAudio", { backgroundAudio = it })
            bool("hwDecFallback", { hwDecFallback = it }); bool("liveAutoSwitch", { liveAutoSwitch = it })
            for (k in listOf("followDays", "audioPref", "speedSite", "favGroup", "playMark")) {
                val o = settings.optJSONObject(k) ?: continue
                if (o.length() > MAX_BACKUP_ITEMS) continue
                val map = o.keys().asSequence().take(MAX_BACKUP_ITEMS).associateWith { key -> o.optString(key).take(512) }
                settingOps += { putJsonMap(k, map) }
            }
        }

        // ---- 第二阶段：先拍快照，再原子写入；失败整体回滚 ----
        val dataFiles = listOf("fav.json", "live_fav.json", "history.json")
        val fileSnap = dataFiles.associateWith { name ->
            File(dir, name).takeIf { it.exists() }?.let { f -> runCatching { f.readText() }.getOrNull() }
        }
        val spSnap = HashMap(sp.all)
        var n = 0
        try {
            if (!writeAtomic("fav.json", vodsToArray(favs).toString())) throw IllegalStateException(tr("存储还没准备好"))
            n += favs.size
            val liveJson = JSONArray().also { arr ->
                lives.forEach {
                    arr.put(JSONObject().apply {
                        put("name", it.name); put("url", it.url); put("group", it.group)
                        put("logo", it.logo); put("tvgId", it.tvgId)
                    })
                }
            }
            if (!writeAtomic("live_fav.json", liveJson.toString())) throw IllegalStateException(tr("存储还没准备好"))
            n += lives.size
            if (!writeAtomic("history.json", JSONArray().also { arr -> his.forEach { arr.put(it.toJson()) } }.toString()))
                throw IllegalStateException(tr("存储还没准备好"))
            n += his.size

            v1ConfigUrl?.let { configUrl = it }
            v1ExtraLive?.let { extraLive = it }
            v1Epg?.let { epgUrl = it }
            v1Ua?.let { userAgent = it }
            settingOps.forEach { it() }
        } catch (t: Throwable) {
            // 回滚数据文件
            for ((name, content) in fileSnap) {
                val f = File(dir, name)
                runCatching { if (content == null) f.delete() else f.writeText(content) }
            }
            // 回滚 SharedPreferences
            runCatching {
                val e = sp.edit().clear()
                spSnap.forEach { (k, v) ->
                    when (v) {
                        is Boolean -> e.putBoolean(k, v)
                        is Int -> e.putInt(k, v)
                        is Long -> e.putLong(k, v)
                        is Float -> e.putFloat(k, v)
                        is String -> e.putString(k, v)
                        is Set<*> -> @Suppress("UNCHECKED_CAST") e.putStringSet(k, v as Set<String>)
                    }
                }
                e.apply()
            }
            throw t
        }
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
    /**
     * 原子写入：先写 .tmp 再 rename，避免低电量断电时把 history.json 写成半截导致数据全丢。
     * 读取端解析失败已有 runCatching 兜底，写端再补一层原子性。
     */
    private fun writeAtomic(name: String, content: String, keepBackup: Boolean = false): Boolean {
        val result = runCatching {
            val target = File(dir, name)
            val tmp = File(dir, "$name.tmp")
            tmp.writeText(content)
            // 需要兜底的关键文件（配置缓存）：覆盖前把旧版本留一份 .bak，主文件损坏时可回退
            if (keepBackup && target.exists()) {
                val bak = File(dir, "$name.bak")
                val bakTmp = File(dir, "$name.bak.tmp")
                runCatching {
                    bakTmp.writeText(target.readText())
                    if (!AtomicFiles.replace(bakTmp, bak)) bakTmp.delete()
                }.onFailure { Log.w("Store", "备份 $name 失败", it) }
            }
            // 同目录原子替换（兼容 API 21+）；失败则保留 tmp 供排查，返回 false 让调用方回滚
            if (!AtomicFiles.replace(tmp, target)) throw java.io.IOException("无法替换 $name")
        }
        result.onFailure { Log.w("Store", "写入 $name 失败", it) }
        return result.isSuccess
    }

    private fun readVods(name: String): List<Vod> {
        val f = File(dir, name)
        if (!f.exists()) return emptyList()
        return runCatching {
            val arr = JSONArray(f.readText())
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                Vod(
                    o.optString("siteKey"), o.optString("id"), o.optString("name"), o.optString("pic"),
                    o.optString("remarks"), o.optString("year"), o.optString("area"), o.optString("typeName")
                )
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
        writeAtomic(name, arr.toString())
    }

    private fun readStrings(name: String): List<String> {
        val f = File(dir, name)
        if (!f.exists()) return emptyList()
        return runCatching {
            val arr = JSONArray(f.readText())
            (0 until arr.length()).mapNotNull { i -> arr.optString(i).takeIf { it.isNotBlank() } }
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
        writeAtomic(name, arr.toString())
    }
}
