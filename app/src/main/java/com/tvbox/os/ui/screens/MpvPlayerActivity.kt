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
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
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
import com.tvbox.os.ui.theme.Surface1
import com.tvbox.os.ui.theme.TextMain
import com.tvbox.os.ui.theme.TextSub
import com.tvbox.os.ui.theme.TVBoxTheme
import com.tvbox.os.util.PlaybackLocks
import com.tvbox.os.util.RemoteBus
import com.tvbox.os.util.formatDuration
import com.tvbox.os.util.isTvUi
import dev.jdtech.mpv.MPVLib
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.util.Locale
import com.tvbox.os.util.tr

/** mpv 单次起播等待上限：超时就重载一次，再超时直接切回 Exo 内核。
 *  实测慢 HLS 源（每片 1~3s 慢慢下）起播要 10~15s，给到 20s 才够；
 *  期间只要 mpv 还在持续输出日志（在下载/重试）就不会被打断。 */
private const val MPV_STARTUP_TIMEOUT_MS = 20_000L

/** mpv 连续这么久没有任何原生日志 = 真卡死（连重试都没有），可提前结束等待 */
private const val MPV_STALL_TIMEOUT_MS = 8_000L

/** 至少要等这么久之后，才允许用「无日志」判定卡死（避免刚 loadfile 还没出日志就被误判） */
private const val MPV_STALL_GRACE_MS = 12_000L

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
                    onSwitchExo = { pos, spd, headers, url, auto, lineIdx, epIdx ->
                        switchToExo(pos, spd, headers, url, auto, lineIdx, epIdx)
                    }
                )
            }
        }
    }

    /** 把当前 intent 参数 + 真实进度/倍速/请求头/地址传给 ExoPlayer 版，实现无缝切内核 */
    private fun switchToExo(
        positionMs: Long,
        speed: Float,
        headersJson: String,
        url: String?,
        autoFallback: Boolean = false,
        lineIndex: Int = intent.getIntExtra("lineIndex", 0),
        epIndex: Int = intent.getIntExtra("epIndex", 0)
    ) {
        val i = Intent(this, PlayerActivity::class.java)
        intent.extras?.let { i.putExtras(it) }
        // mpv 页里切过集/换过线路时，intent.extras 里的还是进入 mpv 时的旧值，必须覆盖成当前真实集数
        i.putExtra("lineIndex", lineIndex)
        i.putExtra("epIndex", epIndex)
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
    onSwitchExo: (Long, Float, String, String?, Boolean, Int, Int) -> Unit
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
    // TV 上控制条刚出现时首焦点给「返回」；由 OK 键唤出时改回第一颗功能 chip，避免连按 OK 误触退出
    var focusToBack by remember { mutableStateOf(true) }
    // 轻提示 OSD（边界提示/切台回显/数字换台输入回显/「再按一次返回退出」），不是错误
    var gestureHint by remember { mutableStateOf<String?>(null) }
    var digitBuf by remember { mutableStateOf("") }
    var digitJob by remember { mutableStateOf<Job?>(null) }
    // 点播上下键「按两次才切集」
    var pendingEpDir by remember { mutableStateOf(0) }
    var pendingEpJob by remember { mutableStateOf<Job?>(null) }
    // 进度条拖动预览值：松手后才真正 seek
    var dragTarget by remember { mutableStateOf<Long?>(null) }
    var endedNotified by remember { mutableStateOf(false) }
    // eof-reached 每次到结尾只处理一次，避免同一位置重复触发切集/提示
    val eofHandled = remember { booleanArrayOf(false) }
    val scope = rememberCoroutineScope()
    val focus = remember { FocusRequester() }
    val backFocus = remember { FocusRequester() }
    val firstChipFocus = remember { FocusRequester() }

    // mpv 属性
    var isPlaying by remember { mutableStateOf(true) }
    var position by remember { mutableStateOf(0L) }
    var duration by remember { mutableStateOf(0L) }
    var speed by remember { mutableStateOf(Store.speedFor(siteKey).coerceIn(0.5f, 3f)) }
    var mpvReady by remember { mutableStateOf(false) }
    // 原生实例是否已经 init 完成。以前拿 mpvReady 当门禁，而 mpvReady 只有收到
    // FILE_LOADED 才会变 true，于是「不 loadfile 就等不到 FILE_LOADED」——永久卡在正在起播
    var mpvInited by remember { mutableStateOf(false) }
    // SurfaceView 的 Surface 是否已创建并挂到 libmpv（mpv 初始化必须等它）
    var surfaceReady by remember { mutableStateOf(false) }
    // mpv 最近一次输出原生日志的时刻（判断起播时是否还在干活）
    val mpvLastActivity = remember { java.util.concurrent.atomic.AtomicLong(0L) }
    // 默认硬解（auto-safe）：软解在手机/盒子上扛不住 4K/8K 高码率直播；
    // 用户手动切过之后用 Store 记住，切内核再回来不重置
    var softDecode by remember { mutableStateOf(!Store.mpvHwDec) }
    // 起播超时、卡死自救、错误按钮可能在同一轮里同时触发回落，只允许真正切一次 Exo，
    // 否则会连续 startActivity 造成 Exo 页面重建/进度回跳
    var exoFellBack by remember { mutableStateOf(false) }
    fun fallbackToExo(pos: Long, spd: Float, hdrs: String, url: String?, autoFallback: Boolean = false) {
        if (exoFellBack) return
        exoFellBack = true
        onSwitchExo(pos, spd, hdrs, url, autoFallback, lineIndex, epIndex)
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
        endedNotified = false
        pendingEpDir = 0
    }

    fun nextEpisode() {
        if (mode == "live") {
            if (channelIndex + 1 < channels.size) {
                channelIndex++
                rawUrl = channels[channelIndex].url
                title = channels[channelIndex].name
                endedNotified = false
                gestureHint = tr("第 %s 台 · %s", channelIndex + 1, title)
            } else gestureHint = tr("已经是最后一个频道")
        } else {
            val line = lines.getOrNull(lineIndex) ?: return
            val target = epIndex + 1
            if (target < line.episodes.size) {
                loadEpisode(lineIndex, target)
                gestureHint = tr("第 %s 集", target + 1)
            } else {
                // 边界不是错误：轻提示即可，不再把整页盖成「播放出错」
                gestureHint = tr("已经是最后一集")
            }
        }
    }

    fun prevEpisode() {
        if (mode == "live") {
            if (channelIndex > 0) {
                channelIndex--
                rawUrl = channels[channelIndex].url
                title = channels[channelIndex].name
                endedNotified = false
                gestureHint = tr("第 %s 台 · %s", channelIndex + 1, title)
            } else gestureHint = tr("已经是第一个频道")
        } else {
            if (epIndex > 0) {
                val target = epIndex - 1
                loadEpisode(lineIndex, target)
                gestureHint = tr("第 %s 集", target + 1)
            } else gestureHint = tr("已经是第一集")
        }
    }

    /** 直播数字换台：越界给提示，不静默忽略 */
    fun jumpChannel(n: Int) {
        if (channels.isEmpty()) return
        if (n !in 1..channels.size) {
            gestureHint = tr("没有第 %s 个频道（共 %s 个）", n, channels.size)
            return
        }
        val idx = n - 1
        channelIndex = idx
        rawUrl = channels[idx].url
        title = channels[idx].name
        endedNotified = false
        gestureHint = tr("第 %s 台 · %s", n, title)
    }

    /** 点播遥控器上下键：第一次只提示，1.6 秒内再按同方向才真正切集，避免误触直接跳集 */
    fun requestEpisodeSwitch(dir: Int) {
        if (pendingEpDir == dir) {
            pendingEpJob?.cancel()
            pendingEpDir = 0
            if (dir < 0) prevEpisode() else nextEpisode()
        } else {
            pendingEpJob?.cancel()
            pendingEpDir = dir
            gestureHint = if (dir < 0) tr("再按一次「上」切到上一集") else tr("再按一次「下」切到下一集")
            pendingEpJob = scope.launch {
                delay(1600)
                pendingEpDir = 0
            }
        }
    }

    /** 相对跳转 ± 秒，并把目标时间显示在 OSD 上 */
    fun seekRelative(deltaSec: Int) {
        MPVLib.command(arrayOf("seek", deltaSec.toString(), "relative"))
        val target = (position + deltaSec * 1000L).let { t ->
            if (duration > 0) t.coerceIn(0L, duration) else t.coerceAtLeast(0L)
        }
        position = target
        gestureHint = formatDuration(target)
        focusToBack = false
        controls = true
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
                "up" -> if (mode == "live") prevEpisode() else requestEpisodeSwitch(-1)
                "down" -> if (mode == "live") nextEpisode() else requestEpisodeSwitch(1)
                "prev" -> prevEpisode()
                "next" -> nextEpisode()
                "left" -> seekRelative(-10)
                "right" -> seekRelative(10)
                "ok" -> {
                    MPVLib.setPropertyBoolean("pause", isPlaying)
                    focusToBack = false
                    controls = true
                }
                "menu" -> {
                    subPanel = false
                    controls = !controls
                    if (controls) focusToBack = true
                }
                "back" -> when {
                    subPanel -> subPanel = false
                    err == null && controls -> {
                        controls = false
                        gestureHint = tr("再按一次返回键退出")
                    }
                    else -> onFinish()
                }
                else -> cmd.toIntOrNull()?.let { n -> if (mode == "live") jumpChannel(n) }
            }
        }
        RemoteBus.register("player", handler)
        onDispose { RemoteBus.unregister("player") }
    }

    DisposableEffect(Unit) {
        // 原生库已在 Activity.onCreate 验证可加载
        MPVLib.create(appCtx)
        // mpv 原生日志观察者：只把警告/错误（level<=30）落到 logcat，详细日志太刷屏；
        // 但它「有消息在来」本身是起播阶段判断 mpv 是否还在干活（下载/重试）的脉搏
        val mpvLogObserver = object : MPVLib.LogObserver {
            override fun logMessage(prefix: String, level: Int, text: String) {
                mpvLastActivity.set(android.os.SystemClock.elapsedRealtime())
                if (level <= 30) android.util.Log.w("TVboxMpv", "$level|$prefix|${text.trimEnd()}")
            }
        }
        runCatching { MPVLib.addLogObserver(mpvLogObserver) }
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
                "reconnect=1,reconnect_streamed=1,reconnect_delay_max=5,http_persistent=0"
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
                    if (value) {
                        mainHandler.post {
                            if (!eofHandled[0]) {
                                eofHandled[0] = true
                                if (mode == "vod") {
                                    nextEpisode()
                                } else if (!endedNotified) {
                                    endedNotified = true
                                    gestureHint = tr("直播已结束，可按「下一个」换台")
                                }
                            }
                        }
                    } else {
                        mainHandler.post { eofHandled[0] = false }
                    }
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
                    PlaybackLog.log("mpv", "FILE_LOADED 就绪 ${PlaybackLog.hostOf(playUrl.orEmpty())}")
                    loading = false
                    mpvReady = true
                    eofReached = false
                    eofHandled[0] = false
                    endedNotified = false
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
        // 注意：MPVLib.init() 及 observeProperty 不在这里调用。
        // vo=gpu 的 android 上下文初始化时必须已有 Surface，否则报 “Missing surface pointer” 直接放弃 VO，
        // 表现为永远不出画（起播超时）。改为等 SurfaceView 的 surfaceCreated 回调就绪后再 init。
        onDispose {
            runCatching {
                MPVLib.removeObserver(observer)
                MPVLib.removeLogObserver(mpvLogObserver)
                MPVLib.detachSurface()
                MPVLib.destroy()
            }
        }
    }

    // Surface 就绪后再初始化 libmpv（见上：init 前必须有 Surface，observeProperty 也必须在 init 之后）
    LaunchedEffect(surfaceReady) {
        if (!surfaceReady || mpvInited) return@LaunchedEffect
        runCatching {
            MPVLib.observeProperty("time-pos", MPVLib.MPV_FORMAT_DOUBLE)
            MPVLib.observeProperty("duration", MPVLib.MPV_FORMAT_DOUBLE)
            MPVLib.observeProperty("pause", MPVLib.MPV_FORMAT_FLAG)
            MPVLib.observeProperty("eof-reached", MPVLib.MPV_FORMAT_FLAG)
            MPVLib.init()
        }
        mpvInited = true
    }

    // 换地址（切集/换台/换线路）才重置自动恢复额度；原地重载不清零
    LaunchedEffect(playUrl) { recoveries = 0 }

    // 真正把 URL 交给 mpv：首次加载与原地重载共用这条链路
    // 以快照值作 key 并捕获到局部变量，避免 effect 体回读 playUrl 状态时读到被置空的值而提前返回
    val mpvLoadUrl = playUrl
    LaunchedEffect(mpvLoadUrl, mpvInited, reloadTick) {
        val url = mpvLoadUrl ?: return@LaunchedEffect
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
        mpvLastActivity.set(android.os.SystemClock.elapsedRealtime())
        startLoad()
        // 起播兜底：坏源/被墙/16KB 页设备上 FILE_LOADED 永远不来。
        // 但慢源（HLS 每片要 1~3s 才下完）其实一直在干活：只要 mpv 还在持续输出日志就不打断它；
        // 单次最多等 20s，或「连续 8s 一点动静都没有」才判定卡死 → 原地重载一次；
        // 重载后仍不行为就直接切回 Exo 内核，绝不把用户丢在「正在起播…」里干等。
        fun mpvStalled(): Boolean =
            android.os.SystemClock.elapsedRealtime() - mpvLastActivity.get() > MPV_STALL_TIMEOUT_MS
        var waited = 0L
        while (loading && waited < MPV_STARTUP_TIMEOUT_MS) {
            delay(500)
            waited += 500
            // 慢源（还在持续下载/重试）不打断；等了 12s 之后仍连续 8s 毫无原生日志才算真卡死
            if (waited >= MPV_STALL_GRACE_MS && mpvStalled()) break
        }
        if (loading) {
            pendingSeek = position.takeIf { it > 2_000 } ?: pendingSeek
            loading = true
            PlaybackLog.log("mpv", "起播 ${MPV_STARTUP_TIMEOUT_MS / 1000}s 未就绪或卡死，原地重载一次")
            mpvLastActivity.set(android.os.SystemClock.elapsedRealtime())
            startLoad()
            waited = 0L
            while (loading && waited < MPV_STARTUP_TIMEOUT_MS) {
                delay(500)
                waited += 500
                if (waited >= MPV_STALL_GRACE_MS && mpvStalled()) break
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
            fallbackToExo(position, speed, PlaybackHeaders.toJson(activeHeaders), url, autoFallback = true)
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

    // 返回键统一规则：字幕面板打开 → 关面板；控制条打开 → 收起并提示；否则退出。
    // 之前 mpv 页没有任何 BackHandler：面板开着按返回直接退出整个播放器。
    BackHandler(enabled = subPanel) { subPanel = false }
    BackHandler(enabled = !subPanel && err == null && controls) {
        controls = false
        gestureHint = tr("再按一次返回键退出")
    }

    // 控制条 4.5 秒自动隐藏（暂停、面板打开、错误提示时不隐藏）
    LaunchedEffect(controls, isPlaying, subPanel, err, dragTarget) {
        if (controls && isPlaying && !subPanel && err == null && dragTarget == null) {
            delay(4500)
            controls = false
        }
    }
    // 控制条显示 -> 焦点进控制条（TV 先到「返回」）；隐藏 -> 焦点回播放器根节点，方向键才能继续快进/快退
    LaunchedEffect(controls, subPanel, err) {
        delay(60)
        when {
            err != null -> runCatching { backFocus.requestFocus() }
            controls -> runCatching {
                if (appCtx.isTvUi() && focusToBack) backFocus.requestFocus() else firstChipFocus.requestFocus()
            }
            else -> runCatching { focus.requestFocus() }
        }
    }
    // 轻提示 1.6 秒后自动消失
    LaunchedEffect(gestureHint) {
        if (gestureHint != null) {
            delay(1600)
            gestureHint = null
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusRequester(focus)
            .focusable()
            .onKeyEvent { e ->
                if (e.type == KeyEventType.KeyUp) return@onKeyEvent false
                if (e.type != KeyEventType.KeyDown) return@onKeyEvent false
                val key = e.key
                if (key == Key.Menu) {
                    when {
                        subPanel -> subPanel = false
                        else -> {
                            controls = !controls
                            if (controls) focusToBack = true
                        }
                    }
                    return@onKeyEvent true
                }
                // 控制条 / 字幕面板 / 错误层打开时，按键交给焦点系统，方便遥控器选按钮
                if (controls || subPanel || err != null) return@onKeyEvent false

                if (mode == "live") {
                    val d = mpvDigitOf(key)
                    if (d != null) {
                        digitBuf = (digitBuf + d).takeLast(3)
                        digitJob?.cancel()
                        digitJob = scope.launch {
                            delay(1200)
                            val n = digitBuf.toIntOrNull()
                            digitBuf = ""
                            if (n != null) jumpChannel(n)
                        }
                        return@onKeyEvent true
                    }
                }

                when (key) {
                    Key.DirectionCenter, Key.Enter -> {
                        MPVLib.setPropertyBoolean("pause", isPlaying)
                        focusToBack = false
                        controls = true
                        true
                    }
                    Key.DirectionLeft -> { seekRelative(-10); true }
                    Key.DirectionRight -> { seekRelative(10); true }
                    Key.DirectionUp -> {
                        if (mode == "live") prevEpisode() else requestEpisodeSwitch(-1)
                        true
                    }
                    Key.DirectionDown -> {
                        if (mode == "live") nextEpisode() else requestEpisodeSwitch(1)
                        true
                    }
                    else -> false
                }
            }
    ) {
        // mpv 渲染面：SurfaceView 通过 holder 回调挂载到 libmpv
        AndroidView(
            factory = { ctx ->
                SurfaceView(ctx).apply {
                    holder.addCallback(object : SurfaceHolder.Callback {
                        override fun surfaceCreated(holder: SurfaceHolder) {
                            runCatching { MPVLib.attachSurface(holder.surface) }
                            surfaceReady = true
                        }
                        override fun surfaceChanged(holder: SurfaceHolder, f: Int, w: Int, h: Int) {}
                        override fun surfaceDestroyed(holder: SurfaceHolder) {
                            surfaceReady = false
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
                .clickable {
                    controls = !controls
                    if (controls) focusToBack = true
                }
        )

        // 轻提示 OSD（切台回显 / 边界提示 / 数字换台输入回显 / 再按一次返回退出）
        val osdText = when {
            digitBuf.isNotBlank() -> tr("输入频道 %s", digitBuf)
            gestureHint != null -> gestureHint
            else -> null
        }
        if (osdText != null) {
            Box(
                Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 56.dp)
                    .background(Color(0xC4000000), RoundedCornerShape(20.dp))
                    .padding(horizontal = 14.dp, vertical = 7.dp)
            ) {
                Text(osdText, color = Color.White, fontSize = 12.sp)
            }
        }

        if (loading && err == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(tr("正在起播…（mpv 软解）"), color = Color(0xCCFFFFFF), fontSize = 13.sp)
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
                MpvBackButton(
                    modifier = Modifier.focusRequester(backFocus)
                ) { onFinish() }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(title.ifBlank { tr("正在播放") }, color = Color.White, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val sub = if (mode == "live") tr("直播 · mpv · %s", if (softDecode) tr("软解") else tr("硬解"))
                    else tr("第 %s 集 · mpv · %s", epIndex + 1, if (softDecode) tr("软解") else tr("硬解"))
                    Text(sub, color = Color(0xCCFFFFFF), fontSize = 11.sp)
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
                    Text(formatDuration(dragTarget ?: position), color = Color(0xCCFFFFFF), fontSize = 11.sp)
                    Slider(
                        value = if (duration > 0) ((dragTarget ?: position).toFloat() / duration).coerceIn(0f, 1f) else 0f,
                        // 拖动/连按只更新本地预览，松手才真正 seek 一次（原来每一格都发一条 seek 命令）
                        onValueChange = { v ->
                            if (duration > 0) {
                                dragTarget = (v.toDouble() * duration).toLong().coerceIn(0L, duration)
                            }
                        },
                        onValueChangeFinished = {
                            dragTarget?.let { t ->
                                MPVLib.command(arrayOf("seek", (t / 1000.0).toString(), "absolute"))
                                position = t
                            }
                            dragTarget = null
                        },
                        modifier = Modifier.weight(1f).height(28.dp)
                    )
                    Text(formatDuration(duration), color = Color(0xCCFFFFFF), fontSize = 11.sp)
                }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    MpvChip(
                        tr("字幕"),
                        modifier = Modifier.focusRequester(firstChipFocus)
                    ) {
                        focusToBack = false
                        subPanel = !subPanel
                        refreshSubTracks()
                    }
                    MpvChip("◀◀") { seekRelative(-10) }
                    MpvChip(if (isPlaying) "❚❚" else "▶") {
                        MPVLib.setPropertyBoolean("pause", isPlaying)
                        isPlaying = !isPlaying
                    }
                    MpvChip("▶▶") { seekRelative(10) }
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
                        color = Color(0xCCFFFFFF), fontSize = 11.sp,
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
                            Text(tr("没检测到字幕轨（外挂/内封都没有）"), color = Color(0xCCFFFFFF), fontSize = 11.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MpvChip(label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Text(
        label,
        color = Color.White,
        fontSize = 12.sp,
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(if (focused) Color(0x66FFFFFF) else Color(0x33FFFFFF))
            .border(if (focused) 1.5.dp else 0.dp, if (focused) Color.White else Color.Transparent, RoundedCornerShape(16.dp))
            .onFocusChanged { focused = it.isFocused }
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 7.dp)
    )
}

/** mpv 控制条左上角返回按钮：带焦点态，TV 上控制条出现时首焦点就在这里 */
@Composable
private fun MpvBackButton(modifier: Modifier = Modifier, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier
            .size(38.dp)
            .onFocusChanged { focused = it.isFocused }
            .background(if (focused) Color(0x99FFFFFF) else Color(0x66000000), shape)
            .border(if (focused) 2.dp else 0.dp, if (focused) Color.White else Color.Transparent, shape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(Icons.AutoMirrored.Filled.ArrowBack, tr("返回"), tint = Color.White)
    }
}

/** 数字键 → 频道号输入用（与 ExoPlayer 版 digitOf 保持一致） */
private fun mpvDigitOf(key: Key): Int? = when (key) {
    Key.Zero -> 0
    Key.One -> 1
    Key.Two -> 2
    Key.Three -> 3
    Key.Four -> 4
    Key.Five -> 5
    Key.Six -> 6
    Key.Seven -> 7
    Key.Eight -> 8
    Key.Nine -> 9
    else -> null
}

/** 片尾距离：优先比例（换集时长不同不误跳），旧数据回退毫秒 */
private fun mpvOutroMs(mark: Store.PlayMark, duration: Long): Long {
    if (duration <= 0) return mark.outroMs
    val raw = if (mark.outroRatio > 0f) (duration * mark.outroRatio).toLong() else mark.outroMs
    return raw.coerceIn(0L, duration)
}
