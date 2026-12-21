package com.tvbox.os.ui.screens

import android.app.Activity
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.view.SurfaceHolder
import android.view.SurfaceView
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.tvbox.os.data.CmsApi
import com.tvbox.os.data.HistoryItem
import com.tvbox.os.data.LiveApi
import com.tvbox.os.data.LiveChannel
import com.tvbox.os.data.LiveSource
import com.tvbox.os.data.PlayLine
import com.tvbox.os.data.PlaybackHeaders
import com.tvbox.os.data.PlaybackLog
import com.tvbox.os.data.Repo
import com.tvbox.os.data.Resolve
import com.tvbox.os.data.Store
import com.tvbox.os.ui.theme.Brand
import com.tvbox.os.ui.theme.Surface1
import com.tvbox.os.ui.theme.TextMain
import com.tvbox.os.ui.theme.TextSub
import com.tvbox.os.ui.theme.TVBoxTheme
import com.tvbox.os.util.PlaybackLocks
import com.tvbox.os.util.RemoteBus
import com.tvbox.os.util.formatDuration
import dev.jdtech.mpv.MPVLib
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.util.Locale
import com.tvbox.os.util.tr

/** mpv 单次起播等待上限：超时就重载一次，再超时直接切回 Exo 内核 */
private const val MPV_STARTUP_TIMEOUT_MS = 8_000L

/** mpv 轨道信息（从 track-list JSON 解析），subPanel 用它列出字幕轨供选择 */
private data class MpvTrack(
    val id: Int,
    val type: String,
    val codec: String,
    val title: String,
    val lang: String,
    val selected: Boolean
) {
    /** 是否图形字幕：PGS / VobSub / DVD 字幕都需按图像渲染 */
    val isGraphic: Boolean
        get() {
            val c = codec.lowercase(Locale.US)
            return c.contains("pgs") || c.contains("dvd") || c.contains("vob") ||
                c.contains("hdmv") || c.contains("subpic")
        }
    val label: String get() = (if (title.isNotBlank()) title else if (lang.isNotBlank()) lang else tr("轨道 %s", id)) +
        " · $codec" + (if (isGraphic) tr("（图形）") else "")
}

/**
 * mpv 软解播放器。
 *
 * 与 ExoPlayer 版分开的原因：libmpv 使用静态 JNI 单例（进程内只能有一个 MPVLib 实例），
 * 且原生库要求 API 26+。独立 Activity 可以让两者互不干扰，任一时刻只有一个内核存活。
 * 启动时若发现 API < 26 会立即回落到 ExoPlayer 版。
 */
class MpvPlayerActivity : ComponentActivity() {

    override fun attachBaseContext(newBase: android.content.Context) {
        super.attachBaseContext(com.tvbox.os.util.L10n.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // 老设备保险：理论上设置页已拦截，但这里再兜一次底
        if (Build.VERSION.SDK_INT < 26) {
            switchToExo(0L, 0f, "", null)
            finish()
            return
        }

        // 先验证原生库可加载，失败则回落（部分电视盒子 ABI 不全）
        val nativeOk = try {
            System.loadLibrary("mpv")
            System.loadLibrary("player")
            true
        } catch (t: Throwable) {
            false
        }
        if (!nativeOk) {
            // 记录后播放页/设置页不再展示 mpv 入口，避免用户每次点击都闪退式回落
            Store.mpvNativeBroken = true
            switchToExo(0L, 0f, "", null, autoFallback = true)
            finish()
            return
        }

        // 内置 libmpv/ffmpeg 已按 16KB 对齐；这里仅记录页大小用于排查，不再弹误导性提示。
        // 真正加载失败会走上面的 nativeOk 分支。
        val pageSize = runCatching {
            android.system.Os.sysconf(android.system.OsConstants._SC_PAGESIZE)
        }.getOrDefault(4096L)
        if (pageSize >= 16_384L) {
            PlaybackLog.log("mpv", "运行在 16KB 页设备（pageSize=$pageSize），原生库加载成功")
        }

        val mode = intent.getStringExtra("mode") ?: "vod"
        setContent {
            TVBoxTheme {
                MpvScreen(
                    mode = mode,
                    intent = intent,
                    onFinish = { finish() },
                    onSwitchExo = { pos, spd, headers, url, auto ->
                        switchToExo(pos, spd, headers, url, auto)
                    }
                )
            }
        }
    }

    /** 把当前 intent 参数 + 真实进度/倍速/请求头/地址传给 ExoPlayer 版，实现无缝切内核 */
    private fun switchToExo(positionMs: Long, speed: Float, headersJson: String, url: String?, autoFallback: Boolean = false) {
        val i = Intent(this, PlayerActivity::class.java)
        intent.extras?.let { i.putExtras(it) }
        i.putExtra("startMs", positionMs)
        if (speed > 0f) i.putExtra("speed", speed)
        if (headersJson.isNotBlank()) i.putExtra("headersJson", headersJson)
        if (!url.isNullOrBlank()) i.putExtra("playUrl", url) else i.removeExtra("playUrl")
        // 自动看门狗回落时通知 Exo 侧不要再因同一问题自动跳回 mpv；用户手动切回则不设置
        i.putExtra("mpvAutoFallback", autoFallback)
        i.flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        startActivity(i)
        finish()
    }
}

@Composable
private fun MpvScreen(
    mode: String,
    intent: Intent,
    onFinish: () -> Unit,
    onSwitchExo: (Long, Float, String, String?, Boolean) -> Unit
) {
    val siteKey = intent.getStringExtra("siteKey").orEmpty()
    val vodId = intent.getStringExtra("vodId").orEmpty()
    var lineIndex by remember { mutableStateOf(intent.getIntExtra("lineIndex", 0)) }
    var epIndex by remember { mutableStateOf(intent.getIntExtra("epIndex", 0)) }
    var title by remember { mutableStateOf(intent.getStringExtra("title") ?: "") }
    val sourceUrl = intent.getStringExtra("sourceUrl").orEmpty()
    val channelUrl = intent.getStringExtra("channelUrl").orEmpty()

    var lines by remember { mutableStateOf<List<PlayLine>>(emptyList()) }
    var channels by remember { mutableStateOf<List<LiveChannel>>(emptyList()) }
    var channelIndex by remember { mutableStateOf(0) }
    var rawUrl by remember { mutableStateOf<String?>(null) }
    var playUrl by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(true) }
    var err by remember { mutableStateOf<String?>(null) }
    var controls by remember { mutableStateOf(true) }

    // mpv 属性
    var isPlaying by remember { mutableStateOf(true) }
    var position by remember { mutableStateOf(0L) }
    var duration by remember { mutableStateOf(0L) }
    var speed by remember { mutableStateOf(Store.speedFor(siteKey).coerceIn(0.5f, 3f)) }
    var mpvReady by remember { mutableStateOf(false) }
    // 原生实例是否已经 init 完成。以前拿 mpvReady 当门禁，而 mpvReady 只有收到
    // FILE_LOADED 才会变 true，于是「不 loadfile 就等不到 FILE_LOADED」——永久卡在正在起播
    var mpvInited by remember { mutableStateOf(false) }
    // 默认硬解（auto-safe）：软解在手机/盒子上扛不住 4K/8K 高码率直播；
    // 用户手动切过之后用 Store 记住，切内核再回来不重置
    var softDecode by remember { mutableStateOf(!Store.mpvHwDec) }
    // 起播超时、卡死自救、错误按钮可能在同一轮里同时触发回落，只允许真正切一次 Exo，
    // 否则会连续 startActivity 造成 Exo 页面重建/进度回跳
    var exoFellBack by remember { mutableStateOf(false) }
    fun fallbackToExo(pos: Long, spd: Float, hdrs: String, url: String?, autoFallback: Boolean = false) {
        if (exoFellBack) return
        exoFellBack = true
        onSwitchExo(pos, spd, hdrs, url, autoFallback)
    }
    // 字幕轨道（含内封 PGS / VobSub 图形字幕）
    var subTracks by remember { mutableStateOf<List<MpvTrack>>(emptyList()) }
    var subPanel by remember { mutableStateOf(false) }
    var graphicsSubs by remember { mutableStateOf(Store.graphicSubs) }
    var subSize by remember { mutableStateOf(Store.subSize.coerceIn(12, 44)) }
    var subDelaySec by remember { mutableStateOf((Store.subDelayMs / 1000L).coerceIn(-60L, 60L)) }
    // hwdec 是文件级选项：运行中切换需要重载当前地址，并回到原位置
    var pendingSeek by remember {
        mutableStateOf<Long?>(intent.getLongExtra("startMs", 0L).takeIf { it > 2_000 })
    }
    var skipOutroDone by remember { mutableStateOf(false) }
    // 当前这条地址解析出的请求头；切台/换集重新解析，不再沿用上一个频道
    var activeHeaders by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    // 从 Exo 切过来时带过来的请求头，用一次即清空
    var switchHeaders by remember {
        mutableStateOf(PlaybackHeaders.fromJson(intent.getStringExtra("headersJson")))
    }
    // 断流/卡死的自动恢复次数：每条地址最多 2 次。刻意不被 FILE_LOADED 重置，
    // 否则「END_FILE → 重载 → FILE_LOADED 清零 → 再 END_FILE」会变成无限循环
    var recoveries by remember { mutableStateOf(0) }
    // 原地重载的触发器：真正 loadfile 与超时兜底统一由下面那个 LaunchedEffect 负责
    var reloadTick by remember { mutableStateOf(0) }
    var eofReached by remember { mutableStateOf(false) }
    var lastLoopPos by remember { mutableStateOf(-1L) }
    var stallTicks by remember { mutableStateOf(0) }
    val vodKey = siteKey + "|" + vodId
    val mark = remember { Store.markFor(vodKey) }
    val appCtx = androidx.compose.ui.platform.LocalContext.current.applicationContext

    val mainHandler = remember { android.os.Handler(android.os.Looper.getMainLooper()) }

    /**
     * 原地重载当前地址并回到当前位置（断流、卡死、切换硬解共用）。
     * 只递增 [reloadTick]，真正的 loadfile 与 25s 起播超时兜底都在同一条链路里，
     * 避免这里直接 loadfile 之后卡在「正在起播」没人管。
     */
    fun reloadCurrent(reason: String) {
        pendingSeek = position.takeIf { it > 1_000 } ?: pendingSeek
        loading = true
        err = null
        PlaybackLog.log("mpv", "$reason，原地重载 ${PlaybackLog.hostOf(playUrl.orEmpty())}")
        reloadTick++
    }

    /**
     * 读取 mpv 的 track-list（JSON），筛出字幕轨。
     * mpv 用 FFmpeg 软解，原生支持 Blu-ray PGS / DVD VobSub 等图形字幕，这里只负责列出来供选择。
     */
    fun refreshSubTracks() {
        val raw = runCatching { MPVLib.getPropertyString("track-list") }.getOrNull() ?: return
        val list = mutableListOf<MpvTrack>()
        runCatching {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                if (o.optString("type") != "sub") continue
                list += MpvTrack(
                    id = o.optInt("id", -1),
                    type = "sub",
                    codec = o.optString("codec", ""),
                    title = o.optString("title", ""),
                    lang = o.optString("lang", ""),
                    selected = o.optBoolean("selected", false)
                )
            }
        }
        subTracks = list.filter { it.id > 0 }
    }

    fun selectSub(id: Int) {
        // -1 关闭字幕，自动让 mpv 按 sid=auto 选；其余按轨道 id 精确选
        if (id < 0) MPVLib.setPropertyInt("sid", -1)
        else MPVLib.setPropertyInt("sid", id)
        refreshSubTracks()
    }

    // ---------- 内容加载（与 ExoPlayer 版一致） ----------
    LaunchedEffect(mode, siteKey, vodId, sourceUrl) {
        if (mode == "vod") {
            val direct = intent.getStringExtra("playUrl").orEmpty()
            if (direct.isNotBlank()) {
                // 从 Exo 切过来：地址已解析好，直接起播；线路列表后台补
                rawUrl = direct
                if (title.isBlank()) title = intent.getStringExtra("title").orEmpty()
                withContext(Dispatchers.IO) {
                    val site = Repo.siteByKey(siteKey) ?: return@withContext
                    val detail = runCatching { CmsApi.detail(site, vodId) }.getOrNull() ?: return@withContext
                    val playable = detail.lines
                        .map { it.copy(episodes = it.episodes.filter { e -> e.url.isNotBlank() }) }
                        .filter { it.episodes.isNotEmpty() }
                    withContext(Dispatchers.Main) {
                        if (playable.isNotEmpty()) lines = playable
                        if (detail.vod.name.isNotBlank() && title.isBlank()) title = detail.vod.name
                    }
                }
            } else {
                val site = Repo.siteByKey(siteKey)
                if (site == null) {
                    err = tr("站点信息丢失，返回重新打开"); loading = false
                } else {
                    val detail = runCatching { CmsApi.detail(site, vodId) }.getOrNull()
                    val playable = detail?.lines
                        ?.map { it.copy(episodes = it.episodes.filter { e -> e.url.isNotBlank() }) }
                        ?.filter { it.episodes.isNotEmpty() }.orEmpty()
                    lines = playable
                    if (playable.isEmpty()) {
                        err = tr("没有取到播放线路"); loading = false
                    } else {
                        lineIndex = lineIndex.coerceIn(0, playable.size - 1)
                        epIndex = epIndex.coerceIn(0, playable[lineIndex].episodes.size - 1)
                        if (detail != null && title.isBlank()) title = detail.vod.name
                        rawUrl = playable[lineIndex].episodes[epIndex].url
                    }
                }
            }
        } else {
            val loaded = if (sourceUrl.isBlank()) emptyList()
            else runCatching { LiveApi.load(LiveSource("直播", sourceUrl)) }.getOrDefault(emptyList())
            val all = if (channelUrl.isNotBlank() && loaded.none { it.url == channelUrl })
                loaded + LiveChannel(title.ifBlank { "直播" }, channelUrl, "", "", "")
            else loaded
            channels = all
            channelIndex = all.indexOfFirst { it.url == channelUrl }.coerceAtLeast(0)
            rawUrl = all.getOrNull(channelIndex)?.url
            if (rawUrl == null) { err = tr("这个频道没取到地址"); loading = false }
        }
    }

    LaunchedEffect(rawUrl) {
        val raw = rawUrl ?: return@LaunchedEffect
        loading = true
        err = null
        val parsed = if (mode == "live") {
            PlaybackHeaders.forChannel(channels.getOrNull(channelIndex), raw)
        } else {
            PlaybackHeaders.parse(raw)
        }
        activeHeaders = parsed.headers
        val real = runCatching { Resolve.playable(parsed.url) }.getOrElse { e ->
            err = e.message ?: tr("地址解析失败"); loading = false; return@LaunchedEffect
        }
        val realParsed = PlaybackHeaders.parse(real)
        if (realParsed.headers.isNotEmpty()) activeHeaders = activeHeaders + realParsed.headers
        playUrl = realParsed.url
        PlaybackLog.log("resolve", "mpv 解析完成 ${PlaybackLog.hostOf(realParsed.url)}")
    }

    // ---------- 观看历史 ----------
    /** 写回当前点播进度；无痕模式由 Store.saveHistory 内部拦截 */
    fun saveHistoryNow() {
        if (mode != "vod" || vodId.isBlank()) return
        Store.saveHistory(
            HistoryItem(
                siteKey = siteKey, vodId = vodId, name = title, pic = "",
                lineIndex = lineIndex, epIndex = epIndex,
                position = position, duration = duration.coerceAtLeast(0),
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    // ---------- 切集/切台 ----------
    fun loadEpisode(li: Int, ei: Int) {
        val line = lines.getOrNull(li) ?: return
        // 切集前先落盘当前集进度，避免进程被杀后丢进度
        if (mode == "vod" && li == lineIndex && ei != epIndex) saveHistoryNow()
        lineIndex = li
        epIndex = ei.coerceIn(0, line.episodes.size - 1)
        rawUrl = line.episodes[epIndex].url
        playUrl = null
        err = null
    }

    fun nextEpisode() {
        if (mode == "live") {
            if (channelIndex + 1 < channels.size) { channelIndex++; rawUrl = channels[channelIndex].url; title = channels[channelIndex].name }
            else err = tr("已经是最后一个频道")
        } else {
            val line = lines.getOrNull(lineIndex) ?: return
            if (epIndex + 1 < line.episodes.size) loadEpisode(lineIndex, epIndex + 1) else err = tr("已经是最后一集")
        }
    }

    fun prevEpisode() {
        if (mode == "live") {
            if (channelIndex > 0) { channelIndex--; rawUrl = channels[channelIndex].url; title = channels[channelIndex].name }
        } else {
            if (epIndex > 0) loadEpisode(lineIndex, epIndex - 1)
        }
    }

    // ---------- mpv 实例生命周期 ----------
    // 观看历史：与 ExoPlayer 路径一致，退出时写回；无痕模式由 Store.saveHistory 内部拦截
    DisposableEffect(Unit) {
        onDispose {
            saveHistoryNow()
            RemoteBus.unregister("player")
        }
    }

    // 局域网遥控：与 ExoPlayer 路径共用 key:<动作> 协议，保证换内核后遥控不失效
    DisposableEffect(Unit) {
        val handler: (String) -> Unit = handler@ { msg ->
            if (!msg.startsWith("key:")) return@handler
            when (val cmd = msg.removePrefix("key:")) {
                "up", "prev" -> prevEpisode()
                "down", "next" -> nextEpisode()
                "left" -> MPVLib.command(arrayOf("add", "time-pos", "-10"))
                "right" -> MPVLib.command(arrayOf("add", "time-pos", "10"))
                "ok" -> { MPVLib.setPropertyBoolean("pause", isPlaying); controls = true }
                "menu" -> controls = !controls
                "back" -> onFinish()
                else -> cmd.toIntOrNull()?.let { n ->
                    if (mode == "live" && n in channels.indices) {
                        channelIndex = n; rawUrl = channels[n].url; title = channels[n].name
                    }
                }
            }
        }
        RemoteBus.register("player", handler)
        onDispose { RemoteBus.unregister("player") }
    }

    DisposableEffect(Unit) {
        // 原生库已在 Activity.onCreate 验证可加载
        MPVLib.create(appCtx)
        MPVLib.setOptionString("vo", "gpu")
        // 默认硬解；用户在控制条切到软解后，Store.mpvHwDec=false，这里跟随
        MPVLib.setOptionString("hwdec", if (softDecode) "no" else "auto-safe")
        MPVLib.setOptionString("osc", "no")             // 用自己的 Compose 控件
        MPVLib.setOptionString("force-window", "yes")
        MPVLib.setOptionString("keep-open", "yes")
        MPVLib.setOptionString("sub-auto", if (graphicsSubs) "all" else "fuzzy")
        // 图形字幕偏好：sid=auto 让 mpv 自动挑字幕轨，sub-visibility 保证按图像渲染出来
        MPVLib.setOptionString("sid", "auto")
        MPVLib.setOptionString("sub-visibility", "yes")
        MPVLib.setOptionString("audio-pitch-correction", "yes")
        MPVLib.setOptionString("cache", "auto")
        // 长片稳定性：网络超时放宽、前向缓存加大，HTTP 连接被掐时让 ffmpeg 自己重连
        MPVLib.setOptionString("network-timeout", "30")
        MPVLib.setOptionString("demuxer-max-bytes", "64MiB")
        MPVLib.setOptionString("demuxer-readahead-secs", "20")
        runCatching {
            MPVLib.setOptionString(
                "stream-lavf-o",
                "reconnect=1,reconnect_streamed=1,reconnect_delay_max=5"
            )
        }
        val observer = object : MPVLib.EventObserver {
            override fun eventProperty(p: String) {}
            override fun eventProperty(p: String, value: Long) {
                if (p == "time-pos" || p == "playback-time") {
                    mainHandler.post { position = (value * 1000L) }
                }
            }
            override fun eventProperty(p: String, value: Double) {
                if (p == "time-pos" || p == "playback-time") {
                    mainHandler.post { position = (value * 1000L).toLong() }
                } else if (p == "duration") {
                    mainHandler.post { duration = (value * 1000L).toLong() }
                } else if (p == "speed") {
                    mainHandler.post { speed = value.toFloat().coerceIn(0.5f, 3f) }
                }
            }
            override fun eventProperty(p: String, value: Boolean) {
                if (p == "pause") mainHandler.post { isPlaying = !value }
                else if (p == "eof-reached") {
                    mainHandler.post { eofReached = value }
                    if (value && mode == "vod") mainHandler.post { nextEpisode() }
                }
            }
            override fun eventProperty(p: String, value: String) {}
            override fun event(eventId: Int) {
                if (eventId == MPVLib.MPV_EVENT_END_FILE) {
                    // 正常播完由 eof-reached 处理；播放中途 END_FILE 且没到结尾 = 断流
                    mainHandler.post {
                        if (mode == "vod" && mpvReady && !loading && !eofReached &&
                            recoveries < 2 && duration > 0 &&
                            position > 5_000 && position < duration - 8_000
                        ) {
                            recoveries++
                            reloadCurrent("播放中途断流")
                        }
                    }
                }
                if (eventId == MPVLib.MPV_EVENT_FILE_LOADED) mainHandler.post {
                    loading = false
                    mpvReady = true
                    eofReached = false
                    skipOutroDone = false
                    MPVLib.setPropertyDouble("speed", speed.toDouble())
                    // 字幕样式（与 ExoPlayer 版共享同一组设置）
                    MPVLib.setPropertyInt("sub-font-size", subSize)
                    MPVLib.setPropertyDouble("sub-delay", subDelaySec.toDouble())
                    // 换内核/切硬解后的回跳，或按「自动跳过片头」直接跳到片头结尾
                    val seekTo = pendingSeek
                        ?: if (mode == "vod" && Store.autoSkipIntro && mark.skip && mark.introEndMs > 1_000 &&
                            (duration <= 0 || mark.introEndMs < duration - 1_000)
                        ) mark.introEndMs else null
                    pendingSeek = null
                    if (seekTo != null) {
                        MPVLib.command(arrayOf("seek", (seekTo / 1000.0).toString(), "absolute"))
                        position = seekTo
                    }
                    // 文件载入后枚举字幕轨（含 PGS / VobSub），供底部「字幕」按钮选择
                    refreshSubTracks()
                }
            }
        }
        MPVLib.addObserver(observer)
        MPVLib.observeProperty("time-pos", MPVLib.MPV_FORMAT_DOUBLE)
        MPVLib.observeProperty("duration", MPVLib.MPV_FORMAT_DOUBLE)
        MPVLib.observeProperty("pause", MPVLib.MPV_FORMAT_FLAG)
        MPVLib.observeProperty("eof-reached", MPVLib.MPV_FORMAT_FLAG)
        MPVLib.init()
        mpvInited = true
        onDispose {
            runCatching {
                MPVLib.removeObserver(observer)
                MPVLib.detachSurface()
                MPVLib.destroy()
            }
        }
    }

    // 换地址（切集/换台/换线路）才重置自动恢复额度；原地重载不清零
    LaunchedEffect(playUrl) { recoveries = 0 }

    // 真正把 URL 交给 mpv：首次加载与原地重载共用这条链路
    LaunchedEffect(playUrl, mpvInited, reloadTick) {
        val url = playUrl ?: return@LaunchedEffect
        if (!mpvInited) return@LaunchedEffect
        loading = true
        err = null
        // 请求头按当前这条媒体设置；为空时显式清空，避免切台沿用上一个频道的 UA/Referer
        val headers = LinkedHashMap<String, String>().apply {
            putAll(switchHeaders)
            putAll(activeHeaders)
        }
        switchHeaders = emptyMap()
        // 记回落盘用的请求头：断流重载/切换硬解时还能原样带过去（switchHeaders 只用一次）
        activeHeaders = headers
        runCatching {
            MPVLib.setPropertyString(
                "http-header-fields",
                if (headers.isEmpty()) "" else headers.entries.joinToString(",") { "${it.key}: ${it.value}" }
            )
        }
        PlaybackLog.log("load", "mpv 开始加载 ${PlaybackLog.hostOf(url)} headers=${headers.keys}")
        fun startLoad() {
            MPVLib.command(arrayOf("loadfile", url, "replace"))
            MPVLib.setPropertyBoolean("pause", false)
            isPlaying = true
        }
        startLoad()
        // 起播超时兜底：坏源/被墙/16KB 页设备上 FILE_LOADED 永远不来。
        // 8s 内没出画先原地重载一次，再 8s 仍不行就直接切回 Exo 内核，
        // 绝不把用户丢在「正在起播…」里干等（那是最像「卡死」的观感）。
        var waited = 0L
        while (loading && waited < MPV_STARTUP_TIMEOUT_MS) {
            delay(500)
            waited += 500
        }
        if (loading) {
            pendingSeek = position.takeIf { it > 2_000 } ?: pendingSeek
            loading = true
            PlaybackLog.log("mpv", "起播 8s 未就绪，原地重载一次")
            startLoad()
            waited = 0L
            while (loading && waited < MPV_STARTUP_TIMEOUT_MS) {
                delay(500)
                waited += 500
            }
        }
        if (loading) {
            loading = false
            PlaybackLog.log("mpv", "起播连续超时，自动切回 Exo 内核 ${PlaybackLog.hostOf(url)}")
            runCatching {
                android.widget.Toast.makeText(
                    appCtx, tr("mpv 起播超时，已切回 Exo 内核"), android.widget.Toast.LENGTH_SHORT
                ).show()
            }
            fallbackToExo(position, speed, PlaybackHeaders.toJson(activeHeaders), playUrl, autoFallback = true)
        }
    }

    // 音频焦点 / 耳机拔出 / WiFi 锁：mpv 不会自己处理这些系统事件
    DisposableEffect(Unit) {
        PlaybackLocks.acquire(appCtx)
        val am = appCtx.getSystemService(android.content.Context.AUDIO_SERVICE) as? AudioManager
        var resumeOnGain = false
        val focusListener = AudioManager.OnAudioFocusChangeListener { change ->
            when (change) {
                AudioManager.AUDIOFOCUS_LOSS, AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                    resumeOnGain = isPlaying
                    runCatching { MPVLib.setPropertyBoolean("pause", true) }
                }
                AudioManager.AUDIOFOCUS_GAIN -> {
                    if (resumeOnGain) runCatching { MPVLib.setPropertyBoolean("pause", false) }
                    resumeOnGain = false
                }
            }
        }
        @Suppress("DEPRECATION")
        runCatching { am?.requestAudioFocus(focusListener, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN) }
        val noisy = object : android.content.BroadcastReceiver() {
            override fun onReceive(context: android.content.Context, intent: Intent) {
                runCatching { MPVLib.setPropertyBoolean("pause", true) }
            }
        }
        runCatching {
            appCtx.registerReceiver(noisy, IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY))
        }
        onDispose {
            runCatching { appCtx.unregisterReceiver(noisy) }
            @Suppress("DEPRECATION")
            runCatching { am?.abandonAudioFocus(focusListener) }
            PlaybackLocks.release()
        }
    }

    // 片尾按比例跳过：mpv 只有一个 eof-reached，提前跳需要自己轮询位置
    LaunchedEffect(playUrl, mpvReady) {
        while (true) {
            if (mode == "vod" && Store.autoSkipIntro && mark.skip && duration > 0 &&
                (mark.outroRatio > 0f || mark.outroMs > 0)
            ) {
                val outro = mpvOutroMs(mark, duration)
                if (!skipOutroDone && position >= duration - outro) {
                    skipOutroDone = true
                    nextEpisode()
                }
            }
            // 卡死检测：mpv 显示在播但位置 10 秒不动，原地重载一次，再不行提示切 Exo
            if (mpvReady && isPlaying && !loading) {
                if (position != lastLoopPos) {
                    lastLoopPos = position
                    stallTicks = 0
                } else {
                    stallTicks++
                }
                if (stallTicks >= 10) {
                    stallTicks = 0
                    if (recoveries == 0 && softDecode) {
                        // 第一次卡死且当前是软解：多半是高码率/高分辨率软解不动，
                        // 直接转硬解并重载，比用同样的软解参数再连一次有效得多
                        recoveries++
                        softDecode = false
                        Store.mpvHwDec = true
                        runCatching { MPVLib.setPropertyString("hwdec", "auto-safe") }
                        reloadCurrent("软解卡顿，切换硬解")
                    } else if (recoveries < 2) {
                        recoveries++
                        reloadCurrent("位置 10s 未前进")
                    } else {
                        // 硬解/重载都救不回来：自动回 Exo（系统硬解兼容性最好），
                        // 不停在错误卡片上等用户自己找「Exo 内核」按钮
                        PlaybackLog.log("mpv", "多次卡顿，自动切回 Exo 内核")
                        runCatching {
                            android.widget.Toast.makeText(
                                appCtx, tr("mpv 播放卡顿，已切回 Exo 内核"), android.widget.Toast.LENGTH_SHORT
                            ).show()
                        }
                        fallbackToExo(position, speed, PlaybackHeaders.toJson(activeHeaders), playUrl, autoFallback = true)
                    }
                }
            } else if (!isPlaying) {
                lastLoopPos = -1
                stallTicks = 0
            }
            delay(1000)
        }
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        // mpv 渲染面：SurfaceView 通过 holder 回调挂载到 libmpv
        AndroidView(
            factory = { ctx ->
                SurfaceView(ctx).apply {
                    holder.addCallback(object : SurfaceHolder.Callback {
                        override fun surfaceCreated(holder: SurfaceHolder) {
                            runCatching { MPVLib.attachSurface(holder.surface) }
                        }
                        override fun surfaceChanged(holder: SurfaceHolder, f: Int, w: Int, h: Int) {}
                        override fun surfaceDestroyed(holder: SurfaceHolder) {
                            runCatching { MPVLib.detachSurface() }
                        }
                    })
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        // 单击切换控制栏
        Box(
            Modifier
                .fillMaxSize()
                .clickable { controls = !controls }
        )

        if (loading && err == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(tr("正在起播…（mpv 软解）"), color = TextSub, fontSize = 13.sp)
            }
        }

        if (err != null) {
            Box(Modifier.fillMaxSize().background(Color(0xCC000000)), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(err!!, color = Color(0xFFFF8A80), fontSize = 13.sp)
                    MpvChip(tr("用 Exo 内核重试")) {
                        fallbackToExo(position, speed, PlaybackHeaders.toJson(activeHeaders), playUrl)
                    }
                    MpvChip(tr("返回")) { onFinish() }
                }
            }
        }

        if (controls) {
            // 顶栏
            Row(
                Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    // 竖屏全屏时标题会压在状态栏下，按系统 inset 让开
                    .statusBarsPadding()
                    .background(Color(0x99000000))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier.size(38.dp).clip(RoundedCornerShape(10.dp))
                        .background(Color(0x66000000)).clickable { onFinish() },
                    contentAlignment = Alignment.Center
                ) { Icon(Icons.AutoMirrored.Filled.ArrowBack, tr("返回"), tint = TextMain) }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(title.ifBlank { tr("正在播放") }, color = TextMain, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val sub = if (mode == "live") tr("直播 · mpv · %s", if (softDecode) tr("软解") else tr("硬解"))
                    else tr("第 %s 集 · mpv · %s", epIndex + 1, if (softDecode) tr("软解") else tr("硬解"))
                    Text(sub, color = TextSub, fontSize = 11.sp)
                }
                MpvChip(tr("Exo 内核")) { fallbackToExo(position, speed, PlaybackHeaders.toJson(activeHeaders), playUrl) }
            }

            // 底栏
            Column(
                Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    // 底部手势条会压住「退出」按钮，按 inset 抬高
                    .navigationBarsPadding()
                    .background(Color(0xCC000000))
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(formatDuration(position), color = TextSub, fontSize = 11.sp)
                    Slider(
                        value = if (duration > 0) (position.toFloat() / duration).coerceIn(0f, 1f) else 0f,
                        onValueChange = {
                            if (duration > 0) {
                                val targetSec = (it * duration / 1000f)
                                MPVLib.command(arrayOf("seek", targetSec.toString(), "absolute"))
                                position = (targetSec * 1000f).toLong()
                            }
                        },
                        modifier = Modifier.weight(1f).height(28.dp)
                    )
                    Text(formatDuration(duration), color = TextSub, fontSize = 11.sp)
                }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    MpvChip(tr("字幕")) { subPanel = !subPanel; refreshSubTracks() }
                    MpvChip("◀◀") { MPVLib.command(arrayOf("seek", "-10", "relative")) }
                    MpvChip(if (isPlaying) "❚❚" else "▶") {
                        MPVLib.setPropertyBoolean("pause", isPlaying)
                        isPlaying = !isPlaying
                    }
                    MpvChip("▶▶") { MPVLib.command(arrayOf("seek", "10", "relative")) }
                    MpvChip("${String.format(Locale.US, "%.1f", speed)}x") {
                        val next = if (speed >= 3f) 0.5f else (speed + 0.25f)
                        speed = next
                        MPVLib.setPropertyDouble("speed", next.toDouble())
                        // 与 ExoPlayer 一致：点播按站点记忆，直播用全局值，避免倍速串站点
                        if (mode == "vod" && siteKey.isNotBlank()) Store.setSpeedFor(siteKey, next)
                        else Store.speed = next
                    }
                    MpvChip(if (softDecode) tr("软解") else tr("硬解")) {
                        softDecode = !softDecode
                        Store.mpvHwDec = !softDecode
                        // hwdec 属文件级选项，运行中改不会影响当前文件：记录位置后重载，
                        // 由 FILE_LOADED 回调 seek 回去，用户只会看到一次极短的重新起播
                        MPVLib.setPropertyString("hwdec", if (softDecode) "no" else "auto-safe")
                        reloadCurrent(if (softDecode) "切换软解" else "切换硬解")
                    }
                }
                // 第二行：换台/换集与退出。原先所有按钮挤在一行横向滚动，
                // 手机竖屏下右侧会被切掉且没有任何「还能滑」的提示
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    MpvChip(tr("上一个")) { prevEpisode() }
                    MpvChip(tr("下一个")) { nextEpisode() }
                    if (mode == "vod" && lines.size > 1) {
                        MpvChip(tr("换线路")) {
                            val at = position
                            val next = lines.indices
                                .filter { it != lineIndex && lines[it].episodes.isNotEmpty() }
                                .firstOrNull()
                            if (next != null) {
                                saveHistoryNow()
                                pendingSeek = at.takeIf { it > 2_000 }
                                loadEpisode(next, epIndex.coerceAtMost(lines[next].episodes.size - 1))
                            }
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    MpvChip(tr("退出")) { onFinish() }
                }
                // 字幕轨面板：mpv 原生渲染内封 PGS / VobSub / 文本字幕
                if (subPanel) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        tr("字幕轨道 · PGS / VobSub 等图形字幕由 mpv 软解渲染"),
                        color = TextSub, fontSize = 11.sp,
                        modifier = Modifier.padding(bottom = 6.dp)
                    )
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        MpvChip(if (graphicsSubs) tr("图形字幕：开") else tr("图形字幕：关")) {
                            graphicsSubs = !graphicsSubs
                            Store.graphicSubs = graphicsSubs
                            MPVLib.setPropertyString("sub-auto", if (graphicsSubs) "all" else "fuzzy")
                        }
                        MpvChip(tr("关闭字幕")) { selectSub(-1) }
                        // 字幕字号 / 延迟：与 ExoPlayer 版共享同一组 Store 设置
                        MpvChip(tr("字号 %s", subSize)) {
                            subSize = if (subSize >= 40) 14 else subSize + 2
                            Store.subSize = subSize
                            MPVLib.setPropertyInt("sub-font-size", subSize)
                        }
                        MpvChip(tr("延迟 %ss", String.format(Locale.US, "%+.1f", subDelaySec.toDouble()))) {
                            subDelaySec = if (subDelaySec >= 5) -5 else subDelaySec + 1
                            Store.subDelayMs = subDelaySec * 1000L
                            MPVLib.setPropertyDouble("sub-delay", subDelaySec.toDouble())
                        }
                        subTracks.filter { it.type == "sub" }.forEach { t ->
                            MpvChip((if (t.selected) "✓ " else "") + t.label) { selectSub(t.id) }
                        }
                        if (subTracks.none { it.type == "sub" }) {
                            Text(tr("没检测到字幕轨（外挂/内封都没有）"), color = TextSub, fontSize = 11.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MpvChip(label: String, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Text(
        label,
        color = TextMain,
        fontSize = 12.sp,
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .background(if (focused) Color(0x66FFFFFF) else Surface1)
            .onFocusChanged { focused = it.isFocused }
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 7.dp)
    )
}

/** 片尾距离：优先比例（换集时长不同不误跳），旧数据回退毫秒 */
private fun mpvOutroMs(mark: Store.PlayMark, duration: Long): Long {
    if (duration <= 0) return mark.outroMs
    val raw = if (mark.outroRatio > 0f) (duration * mark.outroRatio).toLong() else mark.outroMs
    return raw.coerceIn(0L, duration)
}
