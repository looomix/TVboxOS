package com.tvbox.os.ui.screens

import android.app.Activity
import android.content.Intent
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import com.tvbox.os.data.Repo
import com.tvbox.os.data.Resolve
import com.tvbox.os.data.Store
import com.tvbox.os.ui.theme.Brand
import com.tvbox.os.ui.theme.Surface1
import com.tvbox.os.ui.theme.TextMain
import com.tvbox.os.ui.theme.TextSub
import com.tvbox.os.ui.theme.TVBoxTheme
import com.tvbox.os.util.RemoteBus
import com.tvbox.os.util.formatDuration
import dev.jdtech.mpv.MPVLib
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.util.Locale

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
    val label: String get() = (if (title.isNotBlank()) title else if (lang.isNotBlank()) lang else "轨道 $id") +
        " · $codec" + (if (isGraphic) "（图形）" else "")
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
            switchToExo()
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
            switchToExo()
            finish()
            return
        }

        val mode = intent.getStringExtra("mode") ?: "vod"
        setContent {
            TVBoxTheme {
                MpvScreen(mode = mode, intent = intent, onFinish = { finish() }, onSwitchExo = { switchToExo() })
            }
        }
    }

    /** 把当前 intent 的所有参数原样传给 ExoPlayer 版，实现无缝切内核 */
    private fun switchToExo() {
        val i = Intent(this, PlayerActivity::class.java)
        intent.extras?.let { i.putExtras(it) }
        i.flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        startActivity(i)
        finish()
    }
}

@Composable
private fun MpvScreen(mode: String, intent: Intent, onFinish: () -> Unit, onSwitchExo: () -> Unit) {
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
    var softDecode by remember { mutableStateOf(true) } // true=软解（hwdec=no），false=硬解（hwdec=auto-safe）
    // 字幕轨道（含内封 PGS / VobSub 图形字幕）
    var subTracks by remember { mutableStateOf<List<MpvTrack>>(emptyList()) }
    var subPanel by remember { mutableStateOf(false) }
    var graphicsSubs by remember { mutableStateOf(Store.graphicSubs) }
    val appCtx = androidx.compose.ui.platform.LocalContext.current.applicationContext

    val mainHandler = remember { android.os.Handler(android.os.Looper.getMainLooper()) }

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
            val site = Repo.siteByKey(siteKey)
            if (site == null) {
                err = "站点信息丢失，返回重新打开"; loading = false
            } else {
                val detail = runCatching { CmsApi.detail(site, vodId) }.getOrNull()
                val playable = detail?.lines
                    ?.map { it.copy(episodes = it.episodes.filter { e -> e.url.isNotBlank() }) }
                    ?.filter { it.episodes.isNotEmpty() }.orEmpty()
                lines = playable
                if (playable.isEmpty()) {
                    err = "没有取到播放线路"; loading = false
                } else {
                    lineIndex = lineIndex.coerceIn(0, playable.size - 1)
                    epIndex = epIndex.coerceIn(0, playable[lineIndex].episodes.size - 1)
                    if (detail != null && title.isBlank()) title = detail.vod.name
                    rawUrl = playable[lineIndex].episodes[epIndex].url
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
            if (rawUrl == null) { err = "这个频道没取到地址"; loading = false }
        }
    }

    LaunchedEffect(rawUrl) {
        val raw = rawUrl ?: return@LaunchedEffect
        loading = true
        err = null
        val real = runCatching { Resolve.playable(raw) }.getOrElse { e ->
            err = e.message ?: "地址解析失败"; loading = false; return@LaunchedEffect
        }
        playUrl = real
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
            else err = "已经是最后一个频道"
        } else {
            val line = lines.getOrNull(lineIndex) ?: return
            if (epIndex + 1 < line.episodes.size) loadEpisode(lineIndex, epIndex + 1) else err = "已经是最后一集"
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
        MPVLib.setOptionString("hwdec", "no")           // 软解：由 FFmpeg 软件解码，兼容 10bit/AV1
        MPVLib.setOptionString("osc", "no")             // 用自己的 Compose 控件
        MPVLib.setOptionString("force-window", "yes")
        MPVLib.setOptionString("keep-open", "yes")
        MPVLib.setOptionString("sub-auto", if (graphicsSubs) "all" else "fuzzy")
        // 图形字幕偏好：sid=auto 让 mpv 自动挑字幕轨，sub-visibility 保证按图像渲染出来
        MPVLib.setOptionString("sid", "auto")
        MPVLib.setOptionString("sub-visibility", "yes")
        MPVLib.setOptionString("audio-pitch-correction", "yes")
        MPVLib.setOptionString("cache", "auto")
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
                else if (p == "eof-reached" && value && mode == "vod") mainHandler.post { nextEpisode() }
            }
            override fun eventProperty(p: String, value: String) {}
            override fun event(eventId: Int) {
                if (eventId == MPVLib.MPV_EVENT_FILE_LOADED) mainHandler.post {
                    loading = false
                    mpvReady = true
                    MPVLib.setPropertyDouble("speed", speed.toDouble())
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
        onDispose {
            runCatching {
                MPVLib.removeObserver(observer)
                MPVLib.detachSurface()
                MPVLib.destroy()
            }
        }
    }

    // 真正把 URL 交给 mpv
    LaunchedEffect(playUrl, mpvReady) {
        val url = playUrl ?: return@LaunchedEffect
        if (!mpvReady) return@LaunchedEffect
        loading = true
        MPVLib.command(arrayOf("loadfile", url, "replace"))
        MPVLib.setPropertyBoolean("pause", false)
        isPlaying = true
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
                Text("正在起播…（mpv 软解）", color = TextSub, fontSize = 13.sp)
            }
        }

        if (err != null) {
            Box(Modifier.fillMaxSize().background(Color(0xCC000000)), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(err!!, color = Color(0xFFFF8A80), fontSize = 13.sp)
                    MpvChip("返回 ExoPlayer 重试") { onSwitchExo() }
                    MpvChip("返回") { onFinish() }
                }
            }
        }

        if (controls) {
            // 顶栏
            Row(
                Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .background(Color(0x99000000))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier.size(38.dp).clip(RoundedCornerShape(10.dp))
                        .background(Color(0x66000000)).clickable { onFinish() },
                    contentAlignment = Alignment.Center
                ) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回", tint = TextMain) }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(title.ifBlank { "正在播放" }, color = TextMain, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val sub = if (mode == "live") "直播 · mpv · ${if (softDecode) "软解" else "硬解"}"
                    else "第 ${epIndex + 1} 集 · mpv · ${if (softDecode) "软解" else "硬解"}"
                    Text(sub, color = TextSub, fontSize = 11.sp)
                }
                MpvChip("切内核") { onSwitchExo() }
            }

            // 底栏
            Column(
                Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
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
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    MpvChip("字幕") { subPanel = !subPanel; refreshSubTracks() }
                    MpvChip("◀◀") { MPVLib.command(arrayOf("seek", "-10", "relative")) }
                    MpvChip(if (isPlaying) "⏸" else "▶") {
                        MPVLib.setPropertyBoolean("pause", isPlaying)
                        isPlaying = !isPlaying
                    }
                    MpvChip("▶▶") { MPVLib.command(arrayOf("seek", "10", "relative")) }
                    MpvChip("上一个") { prevEpisode() }
                    MpvChip("下一个") { nextEpisode() }
                    MpvChip("${String.format(Locale.US, "%.1f", speed)}x") {
                        val next = if (speed >= 3f) 0.5f else (speed + 0.25f)
                        speed = next
                        MPVLib.setPropertyDouble("speed", next.toDouble())
                        // 与 ExoPlayer 一致：点播按站点记忆，直播用全局值，避免倍速串站点
                        if (mode == "vod" && siteKey.isNotBlank()) Store.setSpeedFor(siteKey, next)
                        else Store.speed = next
                    }
                    MpvChip(if (softDecode) "软解" else "硬解") {
                        softDecode = !softDecode
                        // hwdec 是运行时可改属性，立刻生效，无需重载
                        MPVLib.setPropertyString("hwdec", if (softDecode) "no" else "auto-safe")
                    }
                    if (mode == "vod" && lines.size > 1) {
                        MpvChip("换线路") { loadEpisode((lineIndex + 1) % lines.size, 0) }
                    }
                }
                // 字幕轨面板：mpv 原生渲染内封 PGS / VobSub / 文本字幕
                if (subPanel) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "字幕轨道 · PGS / VobSub 等图形字幕由 mpv 软解渲染",
                        color = TextSub, fontSize = 11.sp,
                        modifier = Modifier.padding(bottom = 6.dp)
                    )
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        MpvChip(if (graphicsSubs) "图形字幕：开" else "图形字幕：关") {
                            graphicsSubs = !graphicsSubs
                            Store.graphicSubs = graphicsSubs
                            MPVLib.setPropertyString("sub-auto", if (graphicsSubs) "all" else "fuzzy")
                        }
                        MpvChip("关闭字幕") { selectSub(-1) }
                        subTracks.filter { it.type == "sub" }.forEach { t ->
                            MpvChip((if (t.selected) "✓ " else "") + t.label) { selectSub(t.id) }
                        }
                        if (subTracks.none { it.type == "sub" }) {
                            Text("没检测到字幕轨（外挂/内封都没有）", color = TextSub, fontSize = 11.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MpvChip(label: String, onClick: () -> Unit) {
    Text(
        label,
        color = TextMain,
        fontSize = 12.sp,
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .background(Surface1)
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 7.dp)
    )
}
