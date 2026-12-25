package com.tvbox.os.ui.screens

import android.app.Activity
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.graphics.Color as AndroidColor
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.util.Rational
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.ts.DefaultTsPayloadReaderFactory
import androidx.media3.extractor.ts.TsExtractor
import androidx.media3.session.MediaSession
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.tvbox.os.data.CmsApi
import com.tvbox.os.data.HistoryItem
import com.tvbox.os.data.LiveApi
import com.tvbox.os.data.LiveChannel
import com.tvbox.os.data.LiveSource
import com.tvbox.os.data.PlayLine
import com.tvbox.os.data.PlaybackCache
import com.tvbox.os.data.PlaybackHeaders
import com.tvbox.os.data.PlaybackLog
import com.tvbox.os.data.PlaybackPrefetch
import com.tvbox.os.data.PlaybackRecovery
import com.tvbox.os.data.PlaybackWatchdog
import com.tvbox.os.data.PlayerHttpDataSourceFactory
import com.tvbox.os.data.PlayerTuning
import com.tvbox.os.data.Repo
import com.tvbox.os.data.Resolve
import com.tvbox.os.data.SearchMerge
import com.tvbox.os.data.Site
import com.tvbox.os.data.Vod
import com.tvbox.os.data.Store
import com.tvbox.os.data.Subtitle
import com.tvbox.os.ui.focusRing
import com.tvbox.os.ui.theme.Accent
import com.tvbox.os.ui.theme.Brand
import com.tvbox.os.ui.theme.Danger
import com.tvbox.os.ui.theme.Line
import com.tvbox.os.ui.theme.Surface1
import com.tvbox.os.ui.theme.Surface2
import com.tvbox.os.ui.theme.TextMain
import com.tvbox.os.ui.theme.TextSub
import com.tvbox.os.ui.theme.TVBoxTheme
import com.tvbox.os.util.NetMonitor
import com.tvbox.os.util.PlaybackLocks
import com.tvbox.os.util.RemoteBus
import com.tvbox.os.util.formatDuration
import com.tvbox.os.util.friendlyError
import com.tvbox.os.util.isTvUi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.Job
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import com.tvbox.os.util.tr

class PlayerActivity : ComponentActivity() {
    private var inPip by mutableStateOf(false)

    override fun attachBaseContext(newBase: android.content.Context) {
        super.attachBaseContext(com.tvbox.os.util.L10n.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        setContent {
            TVBoxTheme { PlayerScreen(intent, inPip, ::enterPip) }
        }
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        inPip = isInPictureInPictureMode
    }

    /** Android 8+ 才有的画中画，失败就什么都不做（老设备仍可正常全屏播放） */
    private fun enterPip() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        runCatching {
            val params = android.app.PictureInPictureParams.Builder()
                .setAspectRatio(Rational(16, 9))
                .build()
            enterPictureInPictureMode(params)
        }
    }
}

private data class AudioTrack(val group: Int, val track: Int, val label: String)

private fun digitOf(key: Key): Int? = when (key) {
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

private val ASPECT_LABELS: List<String> get() = listOf(tr("适应"), tr("裁剪"), tr("拉伸"), tr("铺满"))
private val SPEEDS = listOf(0.75f, 1f, 1.25f, 1.5f, 2f)

/** 自动同源重连退避档位（毫秒）：1s → 2s → 4s → 5s 封顶 */
private val RETRY_BACKOFF_MS = longArrayOf(1_000L, 2_000L, 4_000L, 5_000L)

/** 片尾距离：优先用比例（换集时长不同也不会提前跳），旧备份只有毫秒时回退 */
private fun outroMsOf(mark: Store.PlayMark, duration: Long): Long {
    if (duration <= 0) return mark.outroMs
    val raw = if (mark.outroRatio > 0f) (duration * mark.outroRatio).toLong() else mark.outroMs
    return raw.coerceIn(0L, duration)
}

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
private fun PlayerScreen(intent: Intent, inPip: Boolean, enterPip: () -> Unit) {
    val ctx = LocalContext.current
    val mode = intent.getStringExtra("mode") ?: "vod"
    var title by remember { mutableStateOf(intent.getStringExtra("title") ?: "") }
    var picUrl by remember { mutableStateOf("") }
    var lines by remember { mutableStateOf<List<PlayLine>>(emptyList()) }
    var lineIndex by remember { mutableStateOf(intent.getIntExtra("lineIndex", 0)) }
    var epIndex by remember { mutableStateOf(intent.getIntExtra("epIndex", 0)) }
    var channels by remember { mutableStateOf<List<LiveChannel>>(emptyList()) }
    var channelIndex by remember { mutableStateOf(0) }

    var rawUrl by remember { mutableStateOf<String?>(null) }
    var playUrl by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(true) }
    var err by remember { mutableStateOf<String?>(null) }
    // 跨站换源：线路都失败后，按片名去其他站点找可播的源
    var crossSearching by remember { mutableStateOf(false) }
    var crossTried by remember { mutableStateOf(false) }
    // 直播失效换线：记录已尝试的备用地址，避免多条线路间来回死循环
    var triedLiveUrls by remember { mutableStateOf<Set<String>>(emptySet()) }
    var controls by remember { mutableStateOf(true) }
    // TV 上控制条刚出现时首焦点给左上角「返回」；由 OK 键唤出控制条时改回第一颗功能 chip，
    // 避免连按 OK 误触返回/退出
    var focusToBack by remember { mutableStateOf(true) }
    val siteKey = intent.getStringExtra("siteKey").orEmpty()
    val vodId = intent.getStringExtra("vodId").orEmpty()
    val vodKey = siteKey + "|" + vodId
    var speed by remember {
        mutableStateOf(
            (if (mode == "vod") Store.speedFor(siteKey) else Store.speed)
                .takeIf { it in SPEEDS } ?: 1f
        )
    }
    var aspect by remember { mutableStateOf(Store.aspect.coerceIn(0, ASPECT_LABELS.size - 1)) }
    var retryTick by remember { mutableStateOf(0) }
    var loadTick by remember { mutableStateOf(0) }
    // 同一条源原地重试次数（READY 后清零），与「换源次数」分开算
    var sameRetries by remember { mutableStateOf(0) }
    // 自动同源重连退避：待执行的协程 + 当前退避档位（READY/换集/换台后归零）
    var retryJob by remember { mutableStateOf<Job?>(null) }
    var backoffStep by remember { mutableStateOf(0) }
    var switchedSources by remember { mutableStateOf(0) }
    var failedLines by remember { mutableStateOf<Set<Int>>(emptySet()) }
    // 换源/换集/切内核后要跳回的位置；READY 时统一消费
    var pendingSeekMs by remember { mutableStateOf<Long?>(null) }
    // 当前地址解析出的请求头与播放中的真实地址（切内核要原样带过去）
    var activeHeaders by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    // 从另一个内核切过来时带过来的请求头，用一次即清空
    var switchHeaders by remember {
        mutableStateOf(PlaybackHeaders.fromJson(intent.getStringExtra("headersJson")))
    }
    // 看门狗：每次 setMediaItem 递增，用来区分「这一条媒体」是否已经 READY/见过首帧
    var mediaSeq by remember { mutableStateOf(0) }
    var readySeq by remember { mutableStateOf(-1) }
    // 出过首帧就算「起播成功」。不少直播流常年停在 BUFFERING 却一直在出画，
    // 只看 READY 会把它误判成起播失败，进而每 9 秒自动换一次台
    var frameSeq by remember { mutableStateOf(-1) }
    var mediaStartedAt by remember { mutableStateOf(0L) }
    var watchdogRetried by remember { mutableStateOf(false) }
    var stallTicks by remember { mutableStateOf(0) }
    var lastWatchPos by remember { mutableStateOf(-1L) }
    var lastWatchBuf by remember { mutableStateOf(-1L) }
    var rebufferCount by remember { mutableStateOf(0) }
    var rebufferMs by remember { mutableStateOf(0L) }
    var bufferingSince by remember { mutableStateOf(0L) }
    var rebufferHintShown by remember { mutableStateOf(false) }
    var netLost by remember { mutableStateOf(false) }
    // 「落后于直播窗口」后 seek 回边缘的时刻；6s 还没恢复就整源重连（seek 不是万能的）
    var behindSeekAt by remember { mutableStateOf(0L) }
    // 从 mpv 自动回落时会带 mpvAutoFallback=true，防止 Exo 又因同一协议问题立刻跳回 mpv
    var kernelAutoSwitched by remember {
        mutableStateOf(intent.getBooleanExtra("mpvAutoFallback", false))
    }
    var prefetchJob by remember { mutableStateOf<Job?>(null) }
    // 同一集只预取一次，避免每次 READY/重缓冲都取消重来
    var prefetchStartedFor by remember { mutableStateOf(-1) }
    var channelSwitchJob by remember { mutableStateOf<Job?>(null) }
    var stageText by remember { mutableStateOf(tr("正在解析地址…")) }
    var position by remember { mutableStateOf(0L) }
    var duration by remember { mutableStateOf(0L) }
    var isPlaying by remember { mutableStateOf(false) }
    var resumed by remember { mutableStateOf(false) }
    var dragTarget by remember { mutableStateOf<Long?>(null) }
    var cues by remember { mutableStateOf<List<Subtitle.Cue>>(emptyList()) }
    var subText by remember { mutableStateOf("") }
    var subPanel by remember { mutableStateOf(false) }
    var subSize by remember { mutableStateOf(Store.subSize.coerceIn(12, 44)) }
    var subDelay by remember { mutableStateOf(Store.subDelayMs.coerceIn(-60_000L, 60_000L)) }
    var subInput by remember { mutableStateOf("") }
    var subMsg by remember { mutableStateOf("") }
    var morePanel by remember { mutableStateOf(false) }
    var audioTracks by remember { mutableStateOf<List<AudioTrack>>(emptyList()) }
    var audioPick by remember { mutableStateOf(-1) }
    var mark by remember { mutableStateOf(Store.markFor(vodKey)) }
    var outroArmed by remember { mutableStateOf(false) }
    var introSeekDone by remember { mutableStateOf(false) }
    var countdown by remember { mutableStateOf<Int?>(null) }
    var boost by remember { mutableStateOf(false) }
    var holdKey by remember { mutableStateOf<Key?>(null) }
    var digitBuf by remember { mutableStateOf("") }
    var digitJob by remember { mutableStateOf<Job?>(null) }
    // 屏幕上方的一次性轻提示（不是错误）：边界提示、切台回显、数字换台输入回显、「再按一次返回退出」等
    var gestureHint by remember { mutableStateOf<String?>(null) }
    // 播放到尾（最后一集/直播结束）只提示一次，避免 800ms 轮询里反复触发
    var endedNotified by remember { mutableStateOf(false) }
    // 点播上下键「按两次才切集」：第一次只提示，1.6 秒内再按同一方向才真的切
    var pendingEpDir by remember { mutableStateOf(0) }
    var pendingEpJob by remember { mutableStateOf<Job?>(null) }
    val scope = rememberCoroutineScope()

    fun resetRetryBackoff() {
        retryJob?.cancel()
        retryJob = null
        backoffStep = 0
    }

    // 断点位置只在进页面读一次；读历史走 IO，避免播放器首帧卡在 JSON 解析上。
    // 线路/集数变化后不再续播旧位置（本 Activity 一次只放一集）。
    var resumeAt by remember { mutableStateOf<Long?>(null) }
    LaunchedEffect(Unit) {
        resumeAt = if (mode != "vod") null else withContext(Dispatchers.IO) {
            runCatching {
                Store.history().firstOrNull {
                    it.siteKey == siteKey && it.vodId == vodId &&
                        it.lineIndex == lineIndex && it.epIndex == epIndex
                }?.position
            }.getOrNull()
        }
    }

    // 播放专用 OkHttp：独立连接池、读超时 40s，避免接口/下载把播放连接抢走
    // 工厂自身按条保存请求头（见 PlayerHttpDataSourceFactory），不会把上个频道的头带到下一条
    val httpFactory = remember {
        PlayerHttpDataSourceFactory(Repo.net.playerClient, Store.userAgent)
    }
    // TS/直播流解析参数：开 HDMV DTS 音轨、放宽时间戳搜索范围（部分 IPTV 源靠这个才起播）
    val extractorsFactory = remember {
        DefaultExtractorsFactory()
            .setTsExtractorFlags(DefaultTsPayloadReaderFactory.FLAG_ENABLE_HDMV_DTS_AUDIO_STREAMS)
            .setTsExtractorTimestampSearchBytes(TsExtractor.DEFAULT_TIMESTAMP_SEARCH_BYTES * 10)
    }
    // 数据源：点播 = 缓存(EOF 恢复(默认分派))，直播/本地 = EOF 恢复(默认分派)；直播不写缓存
    val dataSourceFactory = remember(mode) {
        val upstream = androidx.media3.datasource.DefaultDataSource.Factory(ctx, httpFactory)
        val recovered = com.tvbox.os.data.HttpEofRecoveryDataSource.Factory(upstream)
        if (mode == "vod") PlaybackCache.dataSourceFactory(ctx, recovered) ?: recovered else recovered
    }

    // 16KB 页设备上 Exo 的 librtmp-jni（4KB 对齐）无法加载，RTMP 需提前改走 mpv
    val is16KPage = remember {
        runCatching {
            android.system.Os.sysconf(android.system.OsConstants._SC_PAGESIZE) >= 16_384L
        }.getOrDefault(false)
    }

    val player = remember {
        // 硬解失败自动换软解：由 ExoPlayer 的解码器回退负责，开关放在这里才真正生效
        val renderers = DefaultRenderersFactory(ctx)
            .setEnableDecoderFallback(Store.hwDecFallback)
        val profile = if (mode == "live" && Store.liveBuffer == 1) {
            PlayerTuning.PROFILE_LOW_LATENCY
        } else Store.bufferProfile
        ExoPlayer.Builder(ctx)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory, extractorsFactory))
            .setLoadControl(PlayerTuning.loadControl(profile))
            .setRenderersFactory(renderers)
            // 音频焦点：来电/耳机断开/其他应用播放时自动暂停与恢复
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                    .build(),
                true
            )
            .build()
    }

    // MediaSession：系统媒体通知、蓝牙/耳机按键、语音助手与电视输入源切换都通过它控制播放
    val session = remember(player) {
        val pi = PendingIntent.getActivity(
            ctx, 0, Intent(ctx, PlayerActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        MediaSession.Builder(ctx, player)
            .setId("com.tvbox.os.player")
            .setSessionActivity(pi)
            .build()
    }
    DisposableEffect(session) { onDispose { session.release() } }

    // 熄屏时暂停，避免电视关屏后仍在后台解码耗电
    DisposableEffect(player) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                if (player.isPlaying) player.pause()
            }
        }
        runCatching { ctx.registerReceiver(receiver, IntentFilter(Intent.ACTION_SCREEN_OFF)) }
        onDispose { runCatching { ctx.unregisterReceiver(receiver) } }
    }

    // 进度落盘统一走单线程 IO：主线程只读播放器位置，写文件不卡帧；单线程也保证后写覆盖先写
    val progressWriter = remember { java.util.concurrent.Executors.newSingleThreadExecutor() }
    DisposableEffect(Unit) { onDispose { progressWriter.shutdown() } }

    /** 落一次进度：调大小时也调它，避免被系统杀进程时整段进度全丢 */
    fun saveProgress() {
        if (mode != "vod" || vodId.isBlank()) return
        // 用播放器真实位置，不用 800ms 采样值，少丢最后不到 1 秒
        val at = player.currentPosition.takeIf { it > 0 } ?: position
        if (at <= 0) return
        val item = HistoryItem(
            siteKey = siteKey,
            vodId = vodId,
            name = title,
            pic = picUrl,
            lineIndex = lineIndex,
            epIndex = epIndex,
            position = at,
            duration = duration.coerceAtLeast(0),
            updatedAt = System.currentTimeMillis()
        )
        // 写文件切到 IO 线程：原来每 20 秒在主线程同步读写 history.json
        runCatching { progressWriter.execute { runCatching { Store.saveHistory(item) } } }
    }

    // 切后台：默认暂停；只有用户显式打开「后台播放」才继续出声
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, player) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                if (!Store.backgroundAudio && player.isPlaying) player.pause()
                // 退后台前用播放器真实位置落一次，进程被杀也不丢最后几秒
                saveProgress()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    /**
     * 切集/换源统一入口。
     * [seekMs] 非空时，新源 READY 后跳回这个位置：换线路、自动换源、跨站换源都不再从头播。
     */
    fun loadEpisode(li: Int, ei: Int, seekMs: Long? = null) {
        val line = lines.getOrNull(li) ?: return
        if (line.episodes.isEmpty()) return
        saveProgress()
        lineIndex = li
        epIndex = ei.coerceIn(0, line.episodes.size - 1)
        rawUrl = line.episodes[epIndex].url
        playUrl = null
        err = null
        crossTried = false
        // crossSearching 是「正在跨站搜索」的互斥标志，换集后必须放开，
        // 否则上一集的搜索状态会残留，后面所有线路都失败时再也走不到跨站换源
        crossSearching = false
        sameRetries = 0
        resetRetryBackoff()
        switchedSources = 0
        watchdogRetried = false
        stallTicks = 0
        pendingSeekMs = seekMs?.takeIf { it > 2_000 }
        position = 0L
        duration = 0L
        endedNotified = false
        pendingEpDir = 0
        loadTick += 1
    }

    fun nextEpisode() {
        val line = lines.getOrNull(lineIndex) ?: return
        sameRetries = 0
        switchedSources = 0
        failedLines = emptySet()
        val target = epIndex + 1
        if (target < line.episodes.size) {
            loadEpisode(lineIndex, target)
            gestureHint = tr("第 %s 集", target + 1)
        } else {
            // 边界不是错误：只做轻提示，不再弹整屏红色报错层（还带「重试」让人误以为能救）
            gestureHint = tr("已经是最后一集")
        }
    }

    fun prevEpisode() {
        sameRetries = 0
        switchedSources = 0
        failedLines = emptySet()
        if (epIndex > 0) {
            val target = epIndex - 1
            loadEpisode(lineIndex, target)
            gestureHint = tr("第 %s 集", target + 1)
        } else {
            gestureHint = tr("已经是第一集")
        }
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

    fun switchChannel(delta: Int) {
        if (channels.isEmpty()) return
        val next = (channelIndex + delta + channels.size) % channels.size
        channelIndex = next
        triedLiveUrls = emptySet()
        title = channels[next].name
        endedNotified = false
        // 切台后屏幕上有回显，否则控制条收起时用户不知道切到了哪一台
        gestureHint = tr("第 %s 台 · %s", next + 1, channels[next].name)
        err = null
        sameRetries = 0
        resetRetryBackoff()
        pendingSeekMs = null
        position = 0L
        duration = 0L
        // 连按「下一个」只加载最终停留的那个台，避免连续 loadfile/prepare
        channelSwitchJob?.cancel()
        channelSwitchJob = scope.launch {
            delay(250)
            rawUrl = channels.getOrNull(channelIndex)?.url
            playUrl = null
            loadTick += 1
        }
    }

    fun refreshAudio(tracks: androidx.media3.common.Tracks) {
        val list = mutableListOf<AudioTrack>()
        tracks.groups.forEachIndexed { gi, group ->
            if (group.type != androidx.media3.common.C.TRACK_TYPE_AUDIO) return@forEachIndexed
            for (ti in 0 until group.length) {
                val f = group.getTrackFormat(ti)
                val label = f.label?.takeIf { it.isNotBlank() }
                    ?: f.language?.takeIf { it.isNotBlank() && it != "und" }
                    ?: tr("音轨 %s", ti + 1)
                list += AudioTrack(gi, ti, label)
            }
        }
        audioTracks = list
        if (audioPick >= list.size) audioPick = -1
        // 点播：恢复本片记忆的音轨选择（此处直接应用，applyAudio 定义在下方不能前向引用）
        if (mode == "vod" && audioPick < 0 && list.isNotEmpty()) {
            val saved = Store.audioPref(vodKey)
            if (saved in 0 until list.size) {
                audioPick = saved
                val choice = audioTracks.getOrNull(audioPick)
                val groups = player.currentTracks.groups
                val group = choice?.let { groups.getOrNull(it.group) }
                if (group != null) {
                    player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                        .setOverrideForType(
                            androidx.media3.common.TrackSelectionOverride(group.mediaTrackGroup, choice.track)
                        ).build()
                }
            }
        }
    }

    fun applyAudio() {
        val choice = audioTracks.getOrNull(audioPick)
        val p = player.trackSelectionParameters.buildUpon()
        if (choice == null) {
            p.clearOverridesOfType(androidx.media3.common.C.TRACK_TYPE_AUDIO)
        } else {
            val groups = player.currentTracks.groups
            val group = groups.getOrNull(choice.group)
            if (group != null) {
                p.setOverrideForType(
                    androidx.media3.common.TrackSelectionOverride(group.mediaTrackGroup, choice.track)
                )
            }
        }
        player.trackSelectionParameters = p.build()
    }

    fun jumpChannel(n: Int) {
        if (channels.isEmpty()) return
        if (n !in 1..channels.size) {
            gestureHint = tr("没有第 %s 个频道（共 %s 个）", n, channels.size)
            return
        }
        val idx = n - 1
        channelIndex = idx
        triedLiveUrls = emptySet()
        title = channels[idx].name
        endedNotified = false
        gestureHint = tr("第 %s 台 · %s", n, channels[idx].name)
        rawUrl = channels[idx].url
        playUrl = null
        err = null
        sameRetries = 0
        resetRetryBackoff()
        pendingSeekMs = null
        position = 0L
        duration = 0L
        loadTick += 1
    }

    fun seekBy(ms: Long) {
        val d = player.duration
        val target = (player.currentPosition + ms).coerceAtLeast(0).let { if (d > 0) it.coerceAtMost(d) else it }
        player.seekTo(target)
        focusToBack = false
        controls = true
    }

    fun applyCues(list: List<Subtitle.Cue>, from: String) {
        cues = list
        subText = ""
        subMsg = tr("已加载 %s 条 · %s", list.size, from)
    }

    suspend fun loadSub(url: String): Boolean {
        val bytes = withContext(Dispatchers.IO) {
            runCatching { Repo.net.getBytes(url, timeoutSec = 15) }.getOrNull()
        } ?: return false
        val list = Subtitle.parse(Subtitle.decode(bytes))
        if (list.isEmpty()) return false
        applyCues(list, tr("外部地址"))
        return true
    }

    /** 依次试同目录的 srt / ass / vtt，命中就停 */
    suspend fun autoFind(): Boolean {
        val url = playUrl ?: return false
        val candidates = Subtitle.sidecars(url)
        if (candidates.isEmpty()) return false
        val found = withContext(Dispatchers.IO) {
            candidates.firstNotNullOfOrNull { cand ->
                val bytes = runCatching { Repo.net.getBytes(cand, timeoutSec = 6) }.getOrNull()
                    ?: return@firstNotNullOfOrNull null
                val list = Subtitle.parse(Subtitle.decode(bytes))
                if (list.isNotEmpty()) cand to list else null
            }
        } ?: return false
        applyCues(found.second, tr("同名文件"))
        return true
    }

    /**
     * 跨站换源：本片所有线路都失败后，用片名在其它可搜索站点并发找同名影片，
     * 命中后把第一个可播的线路灌进播放器。整个过程最多试 8 个站点、单站 10 秒。
     */
    suspend fun tryCrossSource(): Boolean {
        if (mode != "vod" || title.isBlank()) return false
        // 跨站搜索要几十秒，先记住搜索前的进度，别等搜完已经归零
        val keepPos = player.currentPosition.coerceAtLeast(0)
        val sites = Repo.config?.playableSites
            ?.filter { it.searchable && it.key != siteKey }
            ?.take(8) ?: return false
        if (sites.isEmpty()) return false
        crossSearching = true
        // finally：即使协程被取消（退出播放页），也要把「正在跨站搜索」标志放开，
        // 否则页面回来后会永远跳过跨站换源
        val found = try {
            withContext(Dispatchers.IO) {
                val hits = coroutineScope {
                    sites.map { s: Site ->
                        async {
                            val vods: List<Vod> = runCatching {
                                withTimeoutOrNull(10_000L) { CmsApi.search(s, title) }
                            }.getOrNull() ?: emptyList()
                            s to vods
                        }
                    }.awaitAll()
                }
                val normTitle = SearchMerge.normalize(title)
                // 按标题相似度排序候选，优先完全命中
                val candidates = hits.flatMap { (s, list) ->
                    list.filter { v -> SearchMerge.normalize(v.name).contains(normTitle) }
                        .map { s to it }
                }
                for ((s: Site, vod: Vod) in candidates.take(6)) {
                    val detail = runCatching {
                        withTimeoutOrNull(10_000L) { CmsApi.detail(s, vod.id) }
                    }.getOrNull()
                    val playable = detail?.lines.orEmpty()
                        .map { it.copy(episodes = it.episodes.filter { e -> e.url.isNotBlank() }) }
                        .filter { it.episodes.isNotEmpty() }
                    if (playable.isNotEmpty()) return@withContext Triple(s.name, playable, detail?.vod?.pic.orEmpty())
                }
                null
            }
        } finally {
            crossSearching = false
        }
        if (found == null) return false
        val (siteName, newLines, newPic) = found
        val keep = keepPos
        lines = newLines
        lineIndex = 0
        epIndex = epIndex.coerceAtMost(newLines[0].episodes.size - 1)
        rawUrl = newLines[0].episodes[epIndex].url
        if (picUrl.isBlank()) picUrl = newPic
        crossTried = true
        sameRetries = 0
        resetRetryBackoff()
        switchedSources = 0
        failedLines = emptySet()
        pendingSeekMs = keep.takeIf { it > 2_000 }
        loadTick += 1
        err = null
        PlaybackLog.log("switch", "跨站换源到「$siteName」，从 ${keep}ms 继续")
        // 用 Toast 提示已从哪个站换源
        runCatching {
            android.widget.Toast.makeText(ctx, tr("已从「%s」换源", siteName), android.widget.Toast.LENGTH_SHORT).show()
        }
        return true
    }

    fun currentSeekPosition(): Long =
        player.currentPosition.coerceAtLeast(0).takeIf { it > 1_000 } ?: position

    /** 真正执行一次原地重连：记录进度、清错误、递增 tick 触发 Exo 重新 prepare */
    fun doRetrySameSource(reason: String) {
        val at = currentSeekPosition()
        pendingSeekMs = at.takeIf { it > 2_000 }
        behindSeekAt = 0L
        err = null
        loading = true
        stageText = if (mode == "live") tr("正在重连直播源…") else tr("正在从 %s 重连…", formatDuration(at))
        PlaybackLog.log("retry", "同源重连 @${at}ms：$reason")
        // 解析阶段就失败时没有 playUrl，重跑解析
        if (playUrl == null) loadTick += 1 else retryTick += 1
    }

    /**
     * 同一条源从当前位置重连（Exo 会对 seek 后的请求自动带 Range）。
     * 自动重连按 1s → 2s → 4s → 5s 退避，给弱网/临时断流一点恢复时间，避免刚报错就立刻重试再次失败；
     * 用户在错误浮层点「重试」时传 immediate = true，立刻执行并重置退避。
     * 任何换集/换台/换源/READY 都会取消待执行的退避并归零档位。
     */
    fun retrySameSource(reason: String, immediate: Boolean = false) {
        retryJob?.cancel()
        retryJob = null
        if (immediate) backoffStep = 0
        val step = if (immediate) 0 else backoffStep.coerceIn(0, RETRY_BACKOFF_MS.lastIndex)
        val waitMs = if (immediate) 0L else RETRY_BACKOFF_MS[step]
        if (!immediate) backoffStep = (backoffStep + 1).coerceAtMost(RETRY_BACKOFF_MS.lastIndex)
        if (waitMs <= 0L) {
            doRetrySameSource(reason)
            return
        }
        val at = currentSeekPosition()
        err = null
        loading = true
        stageText = tr("%s 秒后重连…", waitMs / 1000)
        PlaybackLog.log("retry", "等待 ${waitMs}ms 后同源重连 @${at}ms：$reason（退避第 ${step + 1} 档）")
        retryJob = scope.launch {
            delay(waitMs)
            retryJob = null
            doRetrySameSource(reason)
        }
    }

    /** 换下一条线路；线路都试过再跨站找同名资源。换源保持当前进度 */
    fun switchToNextSource(reason: String, fallbackText: String? = null) {
        retryJob?.cancel()
        retryJob = null
        if (mode == "live") {
            val current = channels.getOrNull(channelIndex)
            val failed = rawUrl.orEmpty()
            if (Store.liveAutoSwitch && current != null && failed.isNotBlank()) {
                val nextUrl = LiveApi.fallbackUrls(current.name, failed).firstOrNull { it !in triedLiveUrls }
                if (nextUrl != null) {
                    triedLiveUrls = triedLiveUrls + failed
                    err = null
                    rawUrl = nextUrl
                    sameRetries = 0
                    PlaybackLog.log("switch", "直播换备用源：${PlaybackLog.hostOf(nextUrl)}（$reason）")
                    return
                }
            }
            if (sameRetries < Store.playbackRetryLimit) {
                sameRetries++
                retrySameSource(reason)
            } else {
                err = fallbackText ?: tr("这个频道暂时播不了，按「下一个」换台或稍后再试")
            }
            return
        }
        if (mode != "vod") {
            err = fallbackText ?: tr("播放失败")
            return
        }
        Store.markLineFailed(siteKey, vodId, lineIndex)
        failedLines = failedLines + lineIndex
        val at = currentSeekPosition()
        val remaining = lines.indices
            .filter { it != lineIndex && it !in failedLines && lines[it].episodes.isNotEmpty() }
            // 最近失败过的线路排到最后，别在两个坏线路之间来回跳
            .sortedBy { if (Store.lineFailedRecently(siteKey, vodId, it)) 1 else 0 }
        val next = remaining.firstOrNull()
        if (next != null && switchedSources < Store.sourceSwitchLimit) {
            switchedSources++
            PlaybackLog.log("switch", "换到线路 ${next + 1}，从 ${at}ms 继续（$reason）")
            loadEpisode(next, epIndex.coerceAtMost(lines[next].episodes.size - 1), at)
            return
        }
        if (!crossTried && !crossSearching) {
            crossTried = true
            scope.launch {
                val ok = runCatching { tryCrossSource() }.getOrDefault(false)
                if (!ok) err = fallbackText ?: tr("线路都试过了，换站也没找到可播源")
            }
            return
        }
        err = fallbackText ?: tr("线路都试过了，可以稍后再试或换个站点")
    }

    /** 解码失败/特殊协议时带着进度切 mpv（只自动切一次，避免来回跳） */
    fun switchToMpv(reason: String, userToast: String? = null) {
        val url = playUrl ?: return
        val i = Intent(ctx, MpvPlayerActivity::class.java).apply {
            intent.extras?.let { putExtras(it) }
            putExtra("playUrl", url)
            putExtra("startMs", currentSeekPosition())
            putExtra("speed", speed)
            putExtra("title", title)
            // 当前正在播的线路/集数可能已经不是启动时 intent 里的值（中途切过集或换过线路），
            // 必须覆盖成最新值，否则 mpv 页的集数显示、历史记录和切回 Exo 后的续播都会对错集
            putExtra("lineIndex", lineIndex)
            putExtra("epIndex", epIndex)
            putExtra("headersJson", PlaybackHeaders.toJson(activeHeaders))
            for (h in activeHeaders) {
                if (h.key.equals("User-Agent", true)) putExtra("channelUa", h.value)
                if (h.key.equals("Referer", true)) putExtra("channelReferer", h.value)
            }
            if (mode == "live") {
                // 切台后当前频道已不是 intent 里的初始频道，必须带最新的
                channels.getOrNull(channelIndex)?.let { ch ->
                    putExtra("channelUrl", ch.url)
                    putExtra("sourceUrl", intent.getStringExtra("sourceUrl").orEmpty())
                }
            }
        }
        i.flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        kernelAutoSwitched = true
        PlaybackLog.log("kernel", "切 mpv 内核 @${currentSeekPosition()}ms（$reason）")
        // 手动点「mpv 内核」不弹 Toast；自动切换才提示原因，避免每次手动切都被打扰
        val toast = userToast ?: if (reason == "手动切内核") null else tr("播放异常，已切 mpv 内核")
        if (toast != null) {
            runCatching { android.widget.Toast.makeText(ctx, toast, android.widget.Toast.LENGTH_SHORT).show() }
        }
        ctx.startActivity(i)
        (ctx as? Activity)?.finish()
    }

    /** 预取下一集开头一段到点播缓存：仅开启、仅直链、仅非计费网络 */
    fun startPrefetch() {
        if (mode != "vod" || !Store.preloadNext || Store.exoCacheMb <= 0) return
        val line = lines.getOrNull(lineIndex) ?: return
        val next = line.episodes.getOrNull(epIndex + 1) ?: return
        val parsed = PlaybackHeaders.parse(next.url)
        if (!Resolve.isDirect(parsed.url)) return
        val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as? android.net.ConnectivityManager
        if (cm?.isActiveNetworkMetered == true) return
        // 条件都满足才占坑，避免「先标记已预取、再因为计费网络跳过」导致这一集永远不预取
        val token = lineIndex * 1000 + epIndex
        if (prefetchStartedFor == token) return
        prefetchStartedFor = token
        prefetchJob?.cancel()
        prefetchJob = scope.launch(Dispatchers.IO) {
            runCatching {
                PlaybackPrefetch.run(
                    ctx,
                    parsed.url,
                    PlaybackCache.keyFor(siteKey, vodId, lineIndex, epIndex + 1),
                    parsed.headers
                )
            }
        }
    }

    fun handlePlaybackError(error: PlaybackException) {
        loading = false
        countdown = null
        morePanel = false
        subPanel = false
        val kind = PlaybackRecovery.kindOf(error.errorCode)
        PlaybackLog.log(
            "error",
            "${error.errorCodeName} kind=$kind url=${PlaybackLog.hostOf(playUrl ?: rawUrl.orEmpty())} pos=${currentSeekPosition()}"
        )
        // 16KB 页设备上 librtmp-jni 无法 dlopen：记录损坏并改走 mpv（ffmpeg 自带 RTMP）。
        // 直播/点播都要先救这一类，否则直播会被当成坏源反复换台、点播会走进换线路逻辑。
        if (com.tvbox.os.util.KernelPolicy.isRtmpLinkError(error)) {
            Store.rtmpNativeBroken = true
            if (Store.mpvAvailable && !kernelAutoSwitched) {
                switchToMpv("RTMP 原生库加载失败", tr("RTMP 解码库与本机不兼容，已切 mpv 内核"))
                return
            }
            err = tr("当前设备无法加载 RTMP 解码库，可改用 mpv 内核或更换源")
            return
        }
        if (mode == "live") {
            // 落后于直播窗口不是「源坏了」：播放位置被窗口甩出去了，seek 回直播边缘就能接着播。
            // 以前这里直接整源重连，观感是「放几十秒黑一下、重连、再放几十秒」，其实本地就能救。
            if (error.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW && playUrl != null) {
                PlaybackLog.log("error", "落后于直播窗口，seek 回直播边缘")
                loading = true
                stageText = tr("正在回到直播…")
                behindSeekAt = SystemClock.elapsedRealtime()
                bufferingSince = 0L
                runCatching {
                    player.seekToDefaultPosition()
                    player.play()
                }.onFailure {
                    behindSeekAt = 0L
                    err = tr("直播流已过期，可以重试或换条线路")
                }
                return
            }
            switchToNextSource(error.errorCodeName, PlaybackRecovery.textFor(error))
            return
        }
        if (mode != "vod") {
            err = PlaybackRecovery.textFor(error)
            return
        }
        val hasOther = lines.indices.any { it != lineIndex && lines[it].episodes.isNotEmpty() }
        val canSwitchKernel = Store.mpvAvailable && !kernelAutoSwitched
        val action = PlaybackRecovery.decide(
            kind = kind,
            sameSourceRetries = sameRetries,
            maxSameSourceRetries = Store.playbackRetryLimit,
            kernelCanSwitch = canSwitchKernel,
            hasOtherSource = hasOther
        )
        when (action) {
            PlaybackRecovery.Action.RETRY_SAME -> {
                sameRetries++
                retrySameSource(error.errorCodeName)
            }
            PlaybackRecovery.Action.SWITCH_KERNEL -> switchToMpv(error.errorCodeName)
            PlaybackRecovery.Action.SWITCH_SOURCE ->
                switchToNextSource(error.errorCodeName, PlaybackRecovery.textFor(error))
            PlaybackRecovery.Action.FATAL -> err = PlaybackRecovery.textFor(error)
        }
    }

    // 播放期间保持 WiFi 高性能；退出时释放，不影响省电策略
    DisposableEffect(Unit) {
        PlaybackLocks.acquire(ctx)
        onDispose {
            prefetchJob?.cancel()
            PlaybackLocks.release()
        }
    }

    // 网络掉线/恢复：恢复后从当前位置重试，而不是让用户退出播放器
    DisposableEffect(player) {
        val monitor = if (!Store.netAutoResume) null else NetMonitor.register(
            ctx,
            onLost = {
                netLost = true
                PlaybackLog.log("network", "网络断开")
            },
            onAvailable = {
                when {
                    netLost -> {
                        netLost = false
                        PlaybackLog.log("network", "网络恢复，准备续播")
                        sameRetries = 0
                        retrySameSource("网络恢复")
                    }
                    // WiFi ↔ 移动数据直接切换时系统只给 onAvailable，不给 onLost；
                    // 这时 Exo 常常卡在缓冲，顺手重连一下比干等快
                    player.playbackState == Player.STATE_BUFFERING && loading -> {
                        PlaybackLog.log("network", "网络已切换，重建连接")
                        sameRetries = 0
                        bufferingSince = 0L
                        retrySameSource("网络已切换")
                    }
                    err != null -> {
                        sameRetries = 0
                        retrySameSource("网络恢复")
                    }
                }
            }
        )
        onDispose { runCatching { monitor?.close() } }
    }

    DisposableEffect(player) { onDispose { player.release() } }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
                // 真的在出画了就把「缓冲中/连接源」的转圈收掉：
                // 部分直播流长时间停在 BUFFERING 却能持续播放，只靠状态回调会一直显示缓冲中
                if (playing && loading && err == null) {
                    loading = false
                    stageText = ""
                }
            }

            override fun onTracksChanged(tracks: androidx.media3.common.Tracks) {
                refreshAudio(tracks)
            }

            override fun onRenderedFirstFrame() {
                loading = false
                stageText = ""
                frameSeq = mediaSeq
                if (mediaSeq == readySeq) watchdogRetried = false
                PlaybackLog.log("ready", "首帧已渲染 ${PlaybackLog.hostOf(playUrl.orEmpty())}")
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (player.duration > 0) duration = player.duration
                if (playbackState == Player.STATE_READY) {
                    loading = false
                    readySeq = mediaSeq
                    watchdogRetried = false
                    stallTicks = 0
                    sameRetries = 0
                    // 已成功起播：取消可能残留的退避协程，下次失败重新从 1 秒档开始
                    retryJob?.cancel()
                    retryJob = null
                    backoffStep = 0
                    stageText = ""
                    if (mode == "vod") {
                        val pending = pendingSeekMs
                        pendingSeekMs = null
                        if (pending != null && pending > 1_000 && (duration <= 0 || pending < duration - 5_000)) {
                            player.seekTo(pending)
                            PlaybackLog.log("seek", "换源/重连回到 ${pending}ms")
                        } else if (!introSeekDone && Store.autoSkipIntro && mark.skip && mark.introEndMs > 1_000 &&
                            mark.introEndMs < duration - 1_000 &&
                            player.currentPosition < mark.introEndMs
                        ) {
                            introSeekDone = true
                            player.seekTo(mark.introEndMs)
                        } else if (!resumed) {
                            val r = resumeAt
                            if (r != null && r > 1_000 && r < duration - 5_000) player.seekTo(r)
                        }
                        resumed = true
                        startPrefetch()
                    } else {
                        pendingSeekMs = null
                    }
                }
                if (playbackState == Player.STATE_BUFFERING) {
                    // 不少直播流常年停在 BUFFERING，但画面和声音一直在走。
                    // 这时再盖一层「缓冲中…」会让用户以为卡了，只在真的没在播时才提示
                    if (player.isPlaying) {
                        loading = false
                    } else {
                        loading = true
                        if (readySeq == mediaSeq && bufferingSince == 0L) {
                            bufferingSince = SystemClock.elapsedRealtime()
                            rebufferCount++
                        }
                        stageText = if (readySeq == mediaSeq) tr("缓冲中…") else tr("连接源…")
                    }
                }
                if (playbackState == Player.STATE_READY && bufferingSince > 0) {
                    rebufferMs += SystemClock.elapsedRealtime() - bufferingSince
                    bufferingSince = 0
                    if (!rebufferHintShown && rebufferCount >= 5) {
                        rebufferHintShown = true
                        runCatching {
                            android.widget.Toast.makeText(
                                ctx,
                                tr("网络不稳，已缓冲 %s 次；可在设置里切「稳定」缓冲档或换线路", rebufferCount),
                                android.widget.Toast.LENGTH_LONG
                            ).show()
                        }
                    }
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                handlePlaybackError(error)
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }

    LaunchedEffect(Unit) {
      runCatching {
        if (mode == "local") {
            // 本地下载文件：直接把 file:// 地址交给播放器，跳过联网解析
            val path = intent.getStringExtra("localPath").orEmpty()
            if (path.isNotBlank() && java.io.File(path).exists()) {
                title = intent.getStringExtra("title")?.ifBlank { java.io.File(path).name } ?: java.io.File(path).name
                rawUrl = java.io.File(path).toURI().toString()
            } else {
                err = tr("本地文件不存在或已被删除")
            }
        } else if (mode == "vod") {
            // 切内核带过来的直链：直接起播，详情只在后台补齐（换源/切集仍可用）
            val direct = intent.getStringExtra("playUrl").orEmpty()
            val startMs = intent.getLongExtra("startMs", 0L)
            if (direct.isNotBlank()) {
                rawUrl = direct
                if (startMs > 2_000) pendingSeekMs = startMs
                if (title.isBlank()) title = intent.getStringExtra("title").orEmpty()
                scope.launch(Dispatchers.IO) {
                    val site = Repo.siteByKey(siteKey) ?: return@launch
                    val detail = runCatching { CmsApi.detail(site, vodId) }.getOrNull() ?: return@launch
                    val playable = detail.lines
                        .map { it.copy(episodes = it.episodes.filter { e -> e.url.isNotBlank() }) }
                        .filter { it.episodes.isNotEmpty() }
                    withContext(Dispatchers.Main) {
                        if (playable.isNotEmpty()) lines = playable
                        if (detail.vod.name.isNotBlank() && title.isBlank()) title = detail.vod.name
                        if (picUrl.isBlank()) picUrl = detail.vod.pic
                    }
                }
            } else {
                val site = Repo.siteByKey(siteKey)
                if (site != null) {
                    val detail = runCatching { CmsApi.detail(site, vodId) }.getOrNull()
                    val playable = detail?.lines.orEmpty()
                        .map { it.copy(episodes = it.episodes.filter { e -> e.url.isNotBlank() }) }
                        .filter { it.episodes.isNotEmpty() }
                    if (detail != null && playable.isNotEmpty()) {
                        lines = playable
                        if (detail.vod.name.isNotBlank()) title = detail.vod.name
                        picUrl = detail.vod.pic
                        // Intent 里的线路可能正好是空线路，回落到第一条有内容的线路
                        val li = lineIndex.takeIf { it in playable.indices } ?: 0
                        lineIndex = li
                        epIndex = epIndex.coerceIn(0, playable[li].episodes.size - 1)
                        rawUrl = playable[li].episodes[epIndex].url
                    } else {
                        err = if (detail == null) tr("没拿到播放地址") else tr("这部片没有可播放的线路")
                    }
                } else {
                    err = tr("站点信息丢失，返回重新打开")
                }
            }
        } else {
            val sourceUrl = intent.getStringExtra("sourceUrl").orEmpty()
            val channelUrl = intent.getStringExtra("channelUrl").orEmpty()
            val loaded = if (sourceUrl.isBlank()) emptyList()
            else runCatching { LiveApi.load(LiveSource("直播", sourceUrl)) }.getOrDefault(emptyList())
            // 收藏里的频道可能不属于当前源，直接按传入的频道地址补一条，避免播错台或空列表
            channels = if (channelUrl.isNotBlank() && loaded.none { it.url == channelUrl }) {
                loaded + LiveChannel(title.ifBlank { "直播" }, channelUrl, "", "", "")
            } else {
                loaded
            }
            channelIndex = channels.indexOfFirst { it.url == channelUrl }.coerceAtLeast(0)
            title = channels.getOrNull(channelIndex)?.name ?: title
            rawUrl = channels.getOrNull(channelIndex)?.url
            if (rawUrl == null) { err = tr("这个频道没取到地址") }
            Unit
        }
      }.onFailure { err = friendlyError(it, tr("加载失败")) }
        loading = false
    }

    LaunchedEffect(rawUrl, lineIndex, epIndex, loadTick) {
        val raw = rawUrl ?: return@LaunchedEffect
        loading = true
        err = null
        playUrl = null
        stageText = tr("正在解析地址…")
        if (mode == "local") {
            // 本地文件无需解析，直接播放
            activeHeaders = emptyMap()
            playUrl = raw
            return@LaunchedEffect
        }
        val parsed = if (mode == "live") {
            PlaybackHeaders.forChannel(channels.getOrNull(channelIndex), raw)
        } else {
            PlaybackHeaders.parse(raw)
        }
        activeHeaders = parsed.headers
        stageText = tr("正在连接源…")
        var resolved = true
        val real = runCatching { Resolve.playable(parsed.url) }.getOrElse { e ->
            resolved = false
            err = friendlyError(e, tr("这条线路没法直接播放"))
            parsed.url
        }
        if (resolved) {
            val realParsed = PlaybackHeaders.parse(real)
            if (realParsed.headers.isNotEmpty()) activeHeaders = activeHeaders + realParsed.headers
            playUrl = realParsed.url
            PlaybackLog.log("resolve", "解析完成 ${PlaybackLog.hostOf(realParsed.url)}")
        } else {
            loading = false
        }
    }

    // 关键：以「快照值」作为 key 并捕获到局部变量，effect 体里不再回读 playUrl 状态。
    // 否则当 playUrl 被置空又写回同一个值时（resolve 重入），key 未变而 effect 体读到 null 提前返回，
    // 之后再不会重启加载，画面永久卡在「正在连接源…」。
    val loadTargetUrl = playUrl
    LaunchedEffect(loadTargetUrl, retryTick) {
        val url = loadTargetUrl ?: return@LaunchedEffect
        runCatching {
            val headers = LinkedHashMap<String, String>().apply {
                putAll(switchHeaders)
                putAll(activeHeaders)
            }
            switchHeaders = emptyMap()
            // 记回落盘用的请求头：切内核/重连时还能原样带过去（switchHeaders 只用一次）
            activeHeaders = headers
            // 请求头按当前这一条媒体设置：直播切台不会沿用上一个频道的 UA/Referer
            httpFactory.setHeaders(headers)
            // 特殊协议路由：RTSP 本工程无 Exo 模块；16KB 页/已损坏设备上的 RTMP 原生库不可用。
            // 这两类直接交给内置 ffmpeg 且原生库 16KB 对齐的 mpv，避免 Exo 必败的一次起播。
            if (com.tvbox.os.util.KernelPolicy.shouldRouteToMpv(
                    url, is16KPage, Store.rtmpNativeBroken, Store.mpvAvailable, kernelAutoSwitched
                )
            ) {
                val rtsp = com.tvbox.os.util.KernelPolicy.isRtsp(url)
                PlaybackLog.log(
                    "kernel",
                    if (rtsp) tr("RTSP 协议改走 mpv") else tr("RTMP 原生路径不可用，改走 mpv")
                )
                switchToMpv(
                    if (rtsp) tr("RTSP 协议") else tr("RTMP 兼容"),
                    if (rtsp) tr("RTSP 源使用 mpv 内核播放") else tr("RTMP 解码库与本机不兼容，已切 mpv 内核")
                )
                return@LaunchedEffect
            }
            mediaSeq += 1
            readySeq = -1
            frameSeq = -1
            mediaStartedAt = SystemClock.elapsedRealtime()
            // 注意：这里不能重置 watchdogRetried。看门狗重试会走到这里重载，
            // 若在此清零就会变成「重试 → 清零 → 再重试」的死循环。
            stallTicks = 0
            lastWatchPos = -1
            lastWatchBuf = -1
            loading = true
            stageText = if (mode == "live") tr("正在连接直播源…") else tr("正在连接源…")
            val subtitle = if (mode == "live") {
                channels.getOrNull(channelIndex)?.group.orEmpty()
            } else {
                tr("第 %s 集 · %s", epIndex + 1, lines.getOrNull(lineIndex)?.name.orEmpty())
            }
            val metadata = MediaMetadata.Builder()
                .setTitle(title.ifBlank { tr("正在播放") })
                .setSubtitle(subtitle.ifBlank { null })
                .setArtworkUri(if (picUrl.isNotBlank()) android.net.Uri.parse(picUrl) else null)
                .build()
            val builder = MediaItem.Builder().setUri(url).setMediaMetadata(metadata)
            if (mode == "live") {
                // 直播：主动离直播边缘留 4s 缓冲。默认贴着边缘播，网络一抖就掉出 HLS 窗口
                // （ERROR_CODE_BEHIND_LIVE_WINDOW），观感就是「放几十秒就断一次」
                builder.setLiveConfiguration(
                    MediaItem.LiveConfiguration.Builder()
                        .setTargetOffsetMs(4_000)
                        .build()
                )
            }
            if (mode == "vod" && vodId.isNotBlank()) {
                // 稳定 cache key：同一集换 token 也不会让缓存永远 miss
                builder.setCustomCacheKey(PlaybackCache.keyFor(siteKey, vodId, lineIndex, epIndex))
            }
            player.setMediaItem(builder.build())
            player.setPlaybackSpeed(speed)
            player.prepare()
            player.playWhenReady = true
            PlaybackLog.log("load", "开始加载 ${PlaybackLog.hostOf(url)} headers=${headers.keys}")
        }.onFailure {
            PlaybackLog.log("load", "加载异常", it)
            loading = false
            err = friendlyError(it, tr("播放失败"))
        }
    }

    LaunchedEffect(Unit) {
        while (true) {
            position = player.currentPosition.coerceAtLeast(0)
            if (player.duration > 0) duration = player.duration
            if (player.playbackState != Player.STATE_ENDED) endedNotified = false
            if (player.playbackState == Player.STATE_ENDED) {
                if (mode == "vod") {
                    val eps = lines.getOrNull(lineIndex)?.episodes?.size ?: 0
                    if (epIndex + 1 < eps) {
                        endedNotified = false
                        if (countdown == null) { countdown = 5; outroArmed = true }
                    } else if (!endedNotified) {
                        endedNotified = true
                        // 播完最后一集不是错误：轻提示，不锁死在报错层里
                        gestureHint = tr("已经是最后一集")
                    }
                } else if (!endedNotified) {
                    // 直播流结束不再自动循环换台，避免 800ms 一次无限切源
                    endedNotified = true
                    gestureHint = tr("直播已结束，可按「下一个」换台")
                }
            } else if (
                mode == "vod" && Store.autoSkipIntro && mark.skip && duration > 0 &&
                position >= duration - outroMsOf(mark, duration) &&
                (mark.outroRatio > 0f || mark.outroMs > 0) &&
                countdown == null && !outroArmed
            ) {
                countdown = 5
                outroArmed = true
            }
            val now = SystemClock.elapsedRealtime()
            // 落后直播窗口后的 seek 兜底：6s 还没重新出画就整源重连，避免一直停在「正在回到直播…」
            if (behindSeekAt > 0 && now - behindSeekAt > 6_000 && err == null && !player.isPlaying) {
                behindSeekAt = 0L
                PlaybackLog.log("watchdog", "seek 回直播边缘未恢复，整源重连")
                retrySameSource("回到直播失败")
            }
            // 缓冲超时兜底：断网/切网后 Exo 可能一直停在 BUFFERING，既不出画也不报错，
            // 看起来就是「画面冻住 + 缓冲中」。超过 12s 主动原地重连一次
            if (err == null && loading && bufferingSince > 0 && now - bufferingSince > 12_000 &&
                player.playWhenReady
            ) {
                bufferingSince = 0L
                PlaybackLog.log("watchdog", "缓冲超过 12s，原地重连")
                retrySameSource("缓冲超时")
            }
            // 看门狗：起播超时 + 位置/缓冲都不动，自动救一次再换源
            if (err == null && playUrl != null) {
                val elapsed = if (mediaStartedAt > 0) now - mediaStartedAt else 0L
                // 出过首帧或进过 READY 都算起播成功：只认 READY 会把「常驻缓冲但一直在播」的直播流误杀
                val started = frameSeq == mediaSeq || readySeq == mediaSeq
                // 直播源死链多，起播看门狗用更短的阈值，别让用户在「正在连接」上干等
                val startupTimeout =
                    if (mode == "live") PlaybackWatchdog.LIVE_STARTUP_TIMEOUT_MS else PlaybackWatchdog.STARTUP_TIMEOUT_MS
                if (!started && PlaybackWatchdog.startupTimedOut(elapsed, false, startupTimeout) &&
                    player.playWhenReady && player.playbackState != Player.STATE_IDLE
                ) {
                    if (!watchdogRetried) {
                        watchdogRetried = true
                        PlaybackLog.log("watchdog", "起播超过 ${startupTimeout / 1000}s 未就绪，原地重连")
                        retrySameSource("起播超时")
                    } else {
                        watchdogRetried = false
                        if (mode == "live" && channels.size > 1) {
                            // 原地重连也起不来：这个台基本是死的，直接换下一个台，别陷入重连循环
                            PlaybackLog.log("watchdog", "直播起播连续超时，自动换台")
                            runCatching {
                                android.widget.Toast.makeText(
                                    ctx, tr("这个频道起播超时，已自动换台"), android.widget.Toast.LENGTH_SHORT
                                ).show()
                            }
                            switchChannel(1)
                        } else {
                            switchToNextSource("起播超时")
                        }
                    }
                } else if (started) {
                    if (player.isPlaying) {
                        val pos = player.currentPosition
                        val buf = player.bufferedPosition
                        if (pos != lastWatchPos || buf != lastWatchBuf) {
                            lastWatchPos = pos
                            lastWatchBuf = buf
                            stallTicks = 0
                        } else {
                            stallTicks++
                        }
                        if (PlaybackWatchdog.isStalled(stallTicks * 800L, true, true)) {
                            stallTicks = 0
                            if (!watchdogRetried) {
                                watchdogRetried = true
                                PlaybackLog.log("watchdog", "播放位置和缓冲 10s 未前进，原地重连")
                                retrySameSource("卡死 10 秒")
                            } else {
                                watchdogRetried = false
                                if (mode == "live" && channels.size > 1) {
                                    // 直播卡死且原地重连无效：直接换台，比在坏源上反复重连更快恢复
                                    PlaybackLog.log("watchdog", "直播卡死重连无效，自动换台")
                                    runCatching {
                                        android.widget.Toast.makeText(
                                            ctx, tr("这个频道卡住了，已自动换台"), android.widget.Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                    switchChannel(1)
                                } else {
                                    switchToNextSource("卡死 10 秒")
                                }
                            }
                        }
                    } else {
                        stallTicks = 0
                        lastWatchPos = -1
                        lastWatchBuf = -1
                    }
                }
            }
            delay(800)
        }
    }

    LaunchedEffect(playUrl) {
        cues = emptyList()
        subText = ""
        outroArmed = false
        introSeekDone = false
        countdown = null
        val url = playUrl ?: return@LaunchedEffect
        if (mode != "vod" || !url.startsWith("http")) return@LaunchedEffect
        subMsg = tr("正在找同名字幕…")
        val ok = runCatching { autoFind() }.getOrDefault(false)
        if (!ok) subMsg = ""
    }

    LaunchedEffect(cues, subDelay) {
        if (cues.isEmpty()) {
            subText = ""
            return@LaunchedEffect
        }
        while (true) {
            val txt = Subtitle.cueAt(cues, player.currentPosition + subDelay)
            if (txt != subText) subText = txt
            delay(200)
        }
    }

    LaunchedEffect(inPip) {
        if (inPip) {
            controls = false
            subPanel = false
            dragTarget = null
        } else if (err == null) {
            controls = true
        }
    }

    // 返回键统一规则（手机与 TV、Exo 与 mpv 一致）：
    //   面板打开 → 关面板；错误提示 → 直接退出；控制条打开 → 收起并提示「再按一次退出」；否则退出播放器。
    // 注意：返回键不会自动进画中画（那样容易让用户误以为程序卡住/退不出去），
    // 小窗入口在「更多」面板里显式提供。
    BackHandler(enabled = subPanel || morePanel) {
        if (subPanel) subPanel = false else morePanel = false
    }
    BackHandler(enabled = !subPanel && !morePanel && err == null && controls) {
        controls = false
        gestureHint = tr("再按一次返回键退出")
    }

    LaunchedEffect(countdown) {
        val c = countdown ?: return@LaunchedEffect
        if (c <= 0) {
            countdown = null
            if (mode == "vod") nextEpisode()
        } else {
            delay(1000)
            countdown = c - 1
        }
    }

    // 面板打开（字幕/更多）或下一集倒计时期间不能自动隐藏控制条：
    // 否则面板还开着，底下的控制条已经没了，关掉面板后屏幕空无一物
    LaunchedEffect(controls, isPlaying, dragTarget, subPanel, morePanel, countdown) {
        if (controls && isPlaying && dragTarget == null && !subPanel && !morePanel && countdown == null) {
            delay(4500)
            controls = false
        }
    }

    DisposableEffect(Unit) {
        onDispose { saveProgress() }
    }

    // 每 20 秒落一次进度：后台被杀/崩溃时最多丢 20 秒，而不是整集
    LaunchedEffect(player, lineIndex, epIndex) {
        while (true) {
            delay(20_000)
            saveProgress()
        }
    }

    val focus = remember { FocusRequester() }
    /** 控制条第一颗按钮，控制条出现时把遥控焦点交给它（手机/未聚焦时兜底） */
    val firstChipFocus = remember { FocusRequester() }
    /** TV 控制条左上角的返回按钮：控制条出现时首焦点直接落在这里，不用再按方向键往上找 */
    val backFocus = remember { FocusRequester() }
    /** 下一集倒计时的「立即」按钮 */
    val countdownFocus = remember { FocusRequester() }
    /** 错误提示里的「重试」按钮 */
    val retryFocus = remember { FocusRequester() }
    val subPanelFocus = remember { FocusRequester() }
    val morePanelFocus = remember { FocusRequester() }
    // 等第一帧布局完成再抢焦点；控制条显示时让位给控制条里的按钮
    LaunchedEffect(Unit) {
        delay(80)
        if (!controls) runCatching { focus.requestFocus() }
    }
    // 控制条显示 -> 焦点进控制条（TV 先到「返回」）；隐藏 -> 焦点回播放器，保证方向键继续是快进/快退
    LaunchedEffect(controls, subPanel, morePanel, err, countdown) {
        delay(60)
        when {
            err != null -> runCatching { retryFocus.requestFocus() }
            subPanel -> runCatching { subPanelFocus.requestFocus() }
            morePanel -> runCatching { morePanelFocus.requestFocus() }
            countdown != null -> runCatching { countdownFocus.requestFocus() }
            controls -> runCatching {
                if (ctx.isTvUi() && focusToBack) backFocus.requestFocus() else firstChipFocus.requestFocus()
            }
            else -> runCatching { focus.requestFocus() }
        }
    }
    var startPos by remember { mutableStateOf(0L) }
    var dragAcc by remember { mutableStateOf(0f) }
    // 手机手势状态：亮度 -1 表示跟随系统；锁定时只响应单击解锁
    var bright by remember { mutableStateOf(-1f) }
    var volumeGesture by remember { mutableStateOf(1f) }
    var locked by remember { mutableStateOf(false) }
    var zoom by remember { mutableStateOf(1f) }

    fun applyBrightness(v: Float) {
        val a = ctx as? Activity ?: return
        val lp = a.window.attributes
        lp.screenBrightness = v.coerceIn(0.01f, 1f)
        a.window.attributes = lp
        bright = v.coerceIn(0.01f, 1f)
    }

    LaunchedEffect(gestureHint) {
        if (gestureHint != null) {
            delay(1600)
            gestureHint = null
        }
    }

    // 手机遥控：把网页按钮映射成与遥控器一致的播放器动作
    val remoteHandler = remember { mutableStateOf<(String) -> Unit>({}) }
    remoteHandler.value = { cmd ->
        when (cmd) {
            "up" -> if (mode == "live") switchChannel(-1) else prevEpisode()
            "down" -> if (mode == "live") switchChannel(1) else nextEpisode()
            "left" -> seekBy(-10_000)
            "right" -> seekBy(10_000)
            "ok" -> { if (player.isPlaying) player.pause() else player.play(); focusToBack = false; controls = true }
            "menu" -> { controls = !controls; if (controls) focusToBack = true }
            "back" -> when {
                subPanel -> subPanel = false
                morePanel -> morePanel = false
                err == null && controls -> {
                    controls = false
                    gestureHint = tr("再按一次返回键退出")
                }
                else -> (ctx as? Activity)?.finish()
            }
            "prev" -> if (mode == "live") switchChannel(-1) else prevEpisode()
            "next" -> if (mode == "live") switchChannel(1) else nextEpisode()
            else -> cmd.toIntOrNull()?.let { if (mode == "live") jumpChannel(it) }
        }
    }
    DisposableEffect(Unit) {
        val handler: (String) -> Unit = { msg ->
            if (msg.startsWith("key:")) remoteHandler.value(msg.removePrefix("key:"))
        }
        RemoteBus.register("player", handler)
        onDispose { RemoteBus.unregister("player") }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusRequester(focus)
            .focusable()
            .pointerInput(mode, locked) {
                detectTapGestures(
                    onTap = {
                        if (locked) {
                            gestureHint = tr("已锁定 · 长按解锁")
                        } else {
                            controls = !controls
                            if (controls) focusToBack = true
                        }
                    },
                    onDoubleTap = { offset ->
                        if (!locked && mode == "vod") seekBy(if (offset.x < size.width / 2) -10_000 else 10_000)
                    },
                    onLongPress = {
                        locked = !locked
                        controls = true
                        gestureHint = if (locked) tr("触控已锁定 · 长按解锁") else tr("触控已解锁")
                    }
                )
            }
            .pointerInput(mode, locked) {
                if (locked) return@pointerInput
                var axis = 0 // 0 待定 1 横向进度 2 纵向亮度/音量
                detectDragGestures(
                    onDragStart = {
                        startPos = player.currentPosition
                        dragAcc = 0f
                        axis = 0
                        controls = true
                    },
                    onDragEnd = {
                        if (axis == 1) dragTarget?.let { player.seekTo(it) }
                        dragTarget = null
                    },
                    onDragCancel = { dragTarget = null }
                ) { change, amount ->
                    change.consume()
                    if (axis == 0) {
                        axis = if (kotlin.math.abs(amount.x) >= kotlin.math.abs(amount.y)) 1 else 2
                    }
                    when {
                        axis == 1 && mode == "vod" -> {
                            if (player.duration <= 0) return@detectDragGestures
                            dragAcc += amount.x
                            val delta = (dragAcc / size.width) * player.duration
                            dragTarget = (startPos + delta.toLong()).coerceIn(0, player.duration)
                        }
                        axis == 2 -> {
                            val ratio = -amount.y / size.height
                            if (change.position.x < size.width / 2) {
                                val next = (if (bright < 0) 0.5f else bright) + ratio
                                applyBrightness(next)
                                gestureHint = tr("亮度 %s%%", (bright * 100).toInt())
                            } else {
                                volumeGesture = (volumeGesture + ratio).coerceIn(0f, 1f)
                                player.volume = volumeGesture
                                gestureHint = tr("音量 %s%%", (volumeGesture * 100).toInt())
                            }
                        }
                    }
                }
            }
            .pointerInput(locked) {
                if (locked) return@pointerInput
                detectTransformGestures { _, _, zoomChange, _ ->
                    if (zoomChange > 1f) {
                        zoom = (zoom * zoomChange).coerceIn(1f, 2.5f)
                        gestureHint = tr("缩放 %sx", String.format(Locale.US, "%.1f", zoom))
                    }
                }
            }
            .onKeyEvent { e ->
                if (e.type == KeyEventType.KeyUp) {
                    if (boost && (e.key == Key.DirectionLeft || e.key == Key.DirectionRight)) {
                        boost = false
                        player.setPlaybackSpeed(speed)
                    }
                    if (e.key == holdKey) holdKey = null
                    return@onKeyEvent false
                }
                if (e.type != KeyEventType.KeyDown) return@onKeyEvent false
                val key = e.key

                // 控制条打开 / 面板打开 / 错误提示 / 下一集倒计时出现时，按键必须交给焦点系统，
                // 否则根节点会把按键吃掉，遥控器永远选不到「字幕 / 更多 / 重试 / 立即」这些按钮
                if (key == Key.Menu) {
                    when {
                        subPanel -> subPanel = false
                        morePanel -> morePanel = false
                        countdown != null -> countdown = null
                        else -> {
                            controls = !controls
                            if (controls) focusToBack = true
                        }
                    }
                    return@onKeyEvent true
                }
                if (controls || subPanel || morePanel || err != null || countdown != null) return@onKeyEvent false

                // 直播数字键换台：连按 1.2 秒内的数字拼成频道号。
                // 放在面板/控制条判断之后：在字幕面板里按数字不会再误切台；
                // 输入过程在屏幕上方有回显（见 digitBuf 的 OSD）。
                if (mode == "live") {
                    val d = digitOf(key)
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
                        if (player.isPlaying) player.pause() else player.play()
                        focusToBack = false
                        controls = true
                        true
                    }
                    Key.DirectionLeft, Key.DirectionRight -> {
                        if (holdKey == key) {
                            if (!boost) {
                                boost = true
                                player.setPlaybackSpeed(2f)
                            }
                        } else {
                            holdKey = key
                            seekBy(if (key == Key.DirectionLeft) -10_000 else 10_000)
                        }
                        true
                    }
                    Key.DirectionUp -> {
                        if (mode == "live") switchChannel(-1) else requestEpisodeSwitch(-1)
                        true
                    }
                    Key.DirectionDown -> {
                        if (mode == "live") switchChannel(1) else requestEpisodeSwitch(1)
                        true
                    }
                    else -> false
                }
            }
    ) {
        AndroidView(
            factory = { c ->
                PlayerView(c).apply {
                    useController = false
                    setShutterBackgroundColor(AndroidColor.BLACK)
                    this.player = player
                }
            },
            update = { view ->
                view.player = player
                view.resizeMode = when (aspect) {
                    1 -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                    2 -> AspectRatioFrameLayout.RESIZE_MODE_FILL
                    3 -> AspectRatioFrameLayout.RESIZE_MODE_FIXED_WIDTH
                    else -> AspectRatioFrameLayout.RESIZE_MODE_FIT
                }
            },
            modifier = Modifier.fillMaxSize().graphicsLayer {
                scaleX = zoom; scaleY = zoom
            }
        )

        // 手势提示 / 轻提示 OSD / 数字换台输入回显 / 锁定状态
        // 优先级：正在输入频道号 > 一次性提示 > 锁定提示
        val osdText = when {
            digitBuf.isNotBlank() -> tr("输入频道 %s", digitBuf)
            gestureHint != null -> gestureHint
            locked -> tr("触控已锁定")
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

        // 拖动进度时的浮层
        dragTarget?.let { target ->
            Box(
                Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 80.dp)
                    .background(Color(0xCC000000), RoundedCornerShape(10.dp))
                    .padding(horizontal = 18.dp, vertical = 10.dp)
            ) {
                Text(
                    "${formatDuration(target)} / ${formatDuration(duration)}",
                    color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium
                )
            }
        }

        if (subText.isNotBlank() && !inPip) {
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth(0.92f)
                    .padding(bottom = if (controls) 138.dp else 26.dp)
            ) {
                Text(
                    subText,
                    color = Color.White,
                    fontSize = subSize.sp,
                    lineHeight = (subSize * 1.32f).sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .background(Color(0x99000000), RoundedCornerShape(8.dp))
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                        .fillMaxWidth(),
                    style = TextStyle(shadow = Shadow(Color.Black, blurRadius = 10f))
                )
            }
        }

        AnimatedVisibility(visible = controls, enter = fadeIn(), exit = fadeOut()) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0f to Color(0xB3000000),
                            0.35f to Color(0x00000000),
                            1f to Color(0xCC000000)
                        )
                    )
            ) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        // 竖屏全屏时顶部标题会压在状态栏/挖孔下面，按系统 inset 让开
                        .statusBarsPadding()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    PlayerBackButton(
                        modifier = Modifier.focusRequester(backFocus)
                    ) { (ctx as? Activity)?.finish() }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            title.ifBlank { tr("正在播放") },
                            color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Medium,
                            maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                        val sub = if (mode == "live") {
                            channels.getOrNull(channelIndex)?.group.orEmpty()
                        } else {
                            tr("第 %s 集 · %s", epIndex + 1, lines.getOrNull(lineIndex)?.name.orEmpty())
                        }
                        if (sub.isNotBlank()) Text(sub, color = Color(0xCCFFFFFF), fontSize = 11.sp)
                    }
                    if (loading) {
                        CircularProgressIndicator(
                            color = Brand, strokeWidth = 2.dp, modifier = Modifier.size(18.dp)
                        )
                    }
                }

                if (crossSearching) {
                    Column(
                        Modifier.align(Alignment.Center),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        CircularProgressIndicator(color = Brand, strokeWidth = 3.dp, modifier = Modifier.size(34.dp))
                        Spacer(Modifier.height(8.dp))
                        Text(tr("本片线路不可用，正在其它站点找源…"), color = Color(0xCCFFFFFF), fontSize = 12.sp)
                    }
                } else if (loading && err == null) {
                    // 缓冲/初次起播时给一个明确的居中提示，别只在右上角转小圈
                    Column(
                        Modifier.align(Alignment.Center),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        CircularProgressIndicator(color = Brand, strokeWidth = 3.dp, modifier = Modifier.size(34.dp))
                        Spacer(Modifier.height(8.dp))
                        Text(stageText.ifBlank { tr("缓冲中…") }, color = Color(0xCCFFFFFF), fontSize = 12.sp)
                    }
                } else {
                    Box(
                        Modifier
                            .align(Alignment.Center)
                            .size(66.dp)
                            .background(Color(0x8C000000), RoundedCornerShape(50))
                            .clickable { if (player.isPlaying) player.pause() else player.play() },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(if (isPlaying) "❚❚" else "▶", color = Color.White, fontSize = 22.sp)
                    }
                }

                Column(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        // 底部手势条/导航栏会盖住「退出」按钮，按 inset 抬高
                        .navigationBarsPadding()
                        .padding(horizontal = 18.dp, vertical = 14.dp)
                ) {
                    if (mode == "vod" && duration > 0) {
                        Slider(
                            value = ((dragTarget ?: position).toFloat() / duration).coerceIn(0f, 1f),
                            // 拖动/连按只更新本地预览目标，松手（onValueChangeFinished）再真正 seek 一次：
                            // 原来每一格直接 seekTo，遥控连按一次会连发十几次 seek，画面和缓冲一起抖
                            onValueChange = { v ->
                                dragTarget = (v.toDouble() * duration).toLong().coerceIn(0L, duration)
                            },
                            onValueChangeFinished = {
                                dragTarget?.let { player.seekTo(it) }
                                dragTarget = null
                            },
                            colors = SliderDefaults.colors(
                                thumbColor = Brand,
                                activeTrackColor = Brand,
                                inactiveTrackColor = Color(0x33FFFFFF)
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(formatDuration(dragTarget ?: position), color = Color(0xCCFFFFFF), fontSize = 11.sp)
                            Text(formatDuration(duration), color = Color(0xCCFFFFFF), fontSize = 11.sp)
                        }
                    }
                    Row(
                        Modifier.fillMaxWidth().padding(top = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ControlChip(
                            if (cues.isEmpty()) tr("字幕") else tr("字幕 ✓"),
                            modifier = Modifier.focusRequester(firstChipFocus)
                        ) {
                            focusToBack = false
                            subPanel = true
                            controls = true
                        }
                        ControlChip(tr("更多")) {
                            focusToBack = false
                            morePanel = true
                            controls = true
                        }
                        ControlChip("${speed}x") {
                            val next = SPEEDS[(SPEEDS.indexOf(speed).let { if (it < 0) 0 else it } + 1) % SPEEDS.size]
                            speed = next
                            if (mode == "vod") Store.setSpeedFor(siteKey, next) else Store.speed = next
                            player.setPlaybackSpeed(next)
                        }
                        ControlChip(ASPECT_LABELS[aspect]) {
                            aspect = (aspect + 1) % ASPECT_LABELS.size
                            Store.aspect = aspect
                        }
                        // 一键切换到 mpv 软解内核：带当前进度与已解析地址，不再重新请求详情
                        if (Store.mpvAvailable) {
                            ControlChip(tr("mpv 内核")) { switchToMpv("手动切内核") }
                        }
                    }
                    Row(
                        Modifier.fillMaxWidth().padding(top = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (mode == "live") {
                            ControlChip(tr("上一个")) { switchChannel(-1) }
                            ControlChip(tr("下一个")) { switchChannel(1) }
                        } else {
                            ControlChip(tr("上一集")) { prevEpisode() }
                            ControlChip(tr("下一集")) { nextEpisode() }
                            if (lines.size > 1) {
                                ControlChip(tr("换线路")) {
                                    val at = currentSeekPosition()
                                    val next = lines.indices
                                        .filter { it != lineIndex && it !in failedLines && lines[it].episodes.isNotEmpty() }
                                        .sortedBy { if (Store.lineFailedRecently(siteKey, vodId, it)) 1 else 0 }
                                        .firstOrNull()
                                    if (next != null) {
                                        PlaybackLog.log("switch", "手动换线路 ${next + 1}，从 ${at}ms 继续")
                                        loadEpisode(next, epIndex.coerceAtMost(lines[next].episodes.size - 1), at)
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.weight(1f))
                        ControlChip(tr("退出")) { (ctx as? Activity)?.finish() }
                    }
                }
            }
        }

        countdown?.let { c ->
            var immediateFocused by remember { mutableStateOf(false) }
            var cancelFocused by remember { mutableStateOf(false) }
            Box(
                Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 16.dp, bottom = if (controls) 138.dp else 22.dp)
                    .background(Color(0xE6000000), RoundedCornerShape(10.dp))
                    .padding(horizontal = 12.dp, vertical = 9.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(tr("%ss 后播下一集", c), color = Color.White, fontSize = 12.sp)
                    Spacer(Modifier.width(8.dp))
                    // 倒计时出现时焦点自动落到「立即」：遥控器按 OK 就是立刻下一集，而不是暂停/继续
                    Box(
                        Modifier
                            .focusRequester(countdownFocus)
                            .onFocusChanged { immediateFocused = it.isFocused }
                            .background(
                                if (immediateFocused) Accent.copy(alpha = 0.45f) else Accent.copy(alpha = 0.2f),
                                RoundedCornerShape(7.dp)
                            )
                            .border(if (immediateFocused) 1.5.dp else 0.dp, Accent, RoundedCornerShape(7.dp))
                            .clickable { countdown = null; nextEpisode() }
                            .padding(horizontal = 9.dp, vertical = 5.dp)
                    ) { Text(tr("立即"), color = if (immediateFocused) Color.White else Accent, fontSize = 11.sp) }
                    Spacer(Modifier.width(6.dp))
                    Box(
                        Modifier
                            .onFocusChanged { cancelFocused = it.isFocused }
                            .background(
                                if (cancelFocused) Color(0x55FFFFFF) else Color(0x33FFFFFF),
                                RoundedCornerShape(7.dp)
                            )
                            .border(if (cancelFocused) 1.5.dp else 0.dp, Color.White, RoundedCornerShape(7.dp))
                            .clickable { countdown = null }
                            .padding(horizontal = 9.dp, vertical = 5.dp)
                    ) { Text(tr("取消"), color = Color.White, fontSize = 11.sp) }
                }
            }
        }

        if (morePanel) {
            Box(
                Modifier.fillMaxSize().background(Color(0xCC000000)),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    Modifier
                        .fillMaxWidth(0.9f)
                        .background(Surface1, RoundedCornerShape(16.dp))
                        .pointerInput(Unit) { detectTapGestures { } }
                        // 小屏横屏时面板会超出高度，允许滚动，避免「关闭」点不到
                        .verticalScroll(rememberScrollState())
                        .padding(18.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(tr("播放设置"), color = TextMain, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.weight(1f))
                        Text(
                            tr("关闭"), color = TextSub, fontSize = 12.sp,
                            modifier = Modifier.focusRing(RoundedCornerShape(6.dp)).clickable { morePanel = false }.padding(4.dp)
                        )
                    }

                    Text(tr("音轨"), color = TextSub, fontSize = 11.sp, modifier = Modifier.padding(top = 12.dp))
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(top = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ControlChip(if (audioPick < 0) tr("自动 ✓") else tr("自动"), modifier = Modifier.focusRequester(morePanelFocus)) {
                            audioPick = -1
                            if (mode == "vod") Store.setAudioPref(vodKey, -1)
                            applyAudio()
                        }
                        // 显示全部音轨（最多 12 条，横向滚动），不再只列前三条
                        audioTracks.take(12).forEachIndexed { i, t ->
                            ControlChip(if (audioPick == i) "${t.label} ✓" else t.label) {
                                audioPick = i
                                if (mode == "vod") Store.setAudioPref(vodKey, i)
                                applyAudio()
                            }
                        }
                        if (audioTracks.isEmpty()) Text(tr("当前没有可选音轨"), color = TextSub, fontSize = 11.sp)
                    }

                    if (mode == "vod") {
                    Text(tr("片头片尾"), color = TextSub, fontSize = 11.sp, modifier = Modifier.padding(top = 14.dp))
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(top = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ControlChip(
                            if (mark.introEndMs > 0) tr("片头 %s", formatDuration(mark.introEndMs)) else tr("记片头结束")
                        ) {
                            if (position >= 1000) {
                                mark = mark.copy(introEndMs = position)
                                Store.setMark(vodKey, mark)
                            }
                        }
                        ControlChip(
                            if (mark.outroRatio > 0f || mark.outroMs > 0)
                                tr("片尾 %s", formatDuration(outroMsOf(mark, duration))) else tr("记片尾开始")
                        ) {
                            if (duration > 0 && position < duration) {
                                val left = duration - position
                                mark = mark.copy(
                                    outroMs = left,
                                    outroRatio = (left.toFloat() / duration).coerceIn(0f, 1f)
                                )
                                Store.setMark(vodKey, mark)
                            }
                        }
                        ControlChip(if (mark.skip) tr("自动跳过 ✓") else tr("自动跳过")) {
                            mark = mark.copy(skip = !mark.skip)
                            Store.setMark(vodKey, mark)
                        }
                        ControlChip(tr("清除")) {
                            mark = Store.PlayMark()
                            Store.clearMark(vodKey)
                        }
                    }
                    Text(
                        tr("记在当前播放位置；只对这部片生效。片尾按「距结尾的比例」记，换集时长不同也不会提前跳。"),
                        color = TextSub, fontSize = 10.sp, lineHeight = 15.sp,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                    }

                    Row(
                        Modifier.fillMaxWidth().padding(top = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(tr("画面"), color = TextSub, fontSize = 11.sp)
                        ControlChip(ASPECT_LABELS[aspect]) {
                            aspect = (aspect + 1) % ASPECT_LABELS.size
                            Store.aspect = aspect
                        }
                        Text(tr("长按左右 = 2x，短按 = ±10 秒"), color = TextSub, fontSize = 10.sp)
                    }
                    // 画中画：改为显式入口，用户想边看边做别的事时点这里，不再由返回键强制触发
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !ctx.isTvUi()) {
                        Row(
                            Modifier.fillMaxWidth().padding(top = 14.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ControlChip(tr("画中画小窗")) {
                                morePanel = false
                                enterPip()
                            }
                            Text(tr("边看边用其他应用（手机端）"), color = TextSub, fontSize = 10.sp)
                        }
                    }
                }
            }
        }

        if (subPanel) {
            Box(
                Modifier.fillMaxSize().background(Color(0xCC000000)),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    Modifier
                        .fillMaxWidth(0.9f)
                        .background(Surface1, RoundedCornerShape(16.dp))
                        .pointerInput(Unit) { detectTapGestures { } }
                        // 和「更多」面板一样允许滚动：小屏横屏/软键盘弹出时底部按钮也能滚到
                        .verticalScroll(rememberScrollState())
                        .padding(20.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(tr("字幕"), color = TextMain, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.weight(1f))
                        Text(
                            tr("关闭"), color = TextSub, fontSize = 12.sp,
                            modifier = Modifier.focusRing(RoundedCornerShape(6.dp)).clickable { subPanel = false }.padding(4.dp)
                        )
                    }
                    Text(
                        tr("外挂 srt / ass / vtt 地址，也可以自动找同名文件"),
                        color = TextSub, fontSize = 11.sp, modifier = Modifier.padding(top = 6.dp)
                    )
                    if (ctx.isTvUi()) {
                        // TV 端一般没有输入法，手动输 URL 只会卡在输入框上：
                        // 改为明确指引，首焦点也顺延到「自动查找」
                        Text(
                            tr("电视端不支持手动输入地址：可改用同名字幕自动查找，或在手机端字幕设置里推送。"),
                            color = TextSub, fontSize = 11.sp, lineHeight = 16.sp,
                            modifier = Modifier.padding(top = 10.dp)
                        )
                    } else {
                        BasicTextField(
                            value = subInput,
                            onValueChange = { subInput = it },
                            singleLine = true,
                            textStyle = TextStyle(color = TextMain, fontSize = 13.sp),
                            cursorBrush = SolidColor(Brand),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 10.dp)
                                .background(Surface2, RoundedCornerShape(9.dp))
                                .border(1.dp, Line, RoundedCornerShape(9.dp))
                                .padding(horizontal = 12.dp, vertical = 11.dp)
                        )
                    }
                    Row(
                        Modifier.fillMaxWidth().padding(top = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (!ctx.isTvUi()) {
                            ControlChip(tr("加载"), modifier = Modifier.focusRequester(subPanelFocus)) {
                                val u = subInput.trim()
                                if (u.isBlank() || !u.startsWith("http")) {
                                    subMsg = tr("先填一个 http(s) 字幕地址")
                                } else {
                                    subMsg = tr("加载中…")
                                    scope.launch(Dispatchers.Main) {
                                        val ok = runCatching { loadSub(u) }.getOrDefault(false)
                                        if (!ok) subMsg = tr("没加载到，检查链接或格式")
                                    }
                                }
                            }
                        }
                        ControlChip(
                            tr("自动查找"),
                            modifier = if (ctx.isTvUi()) Modifier.focusRequester(subPanelFocus) else Modifier
                        ) {
                            subMsg = tr("查找中…")
                            scope.launch(Dispatchers.Main) {
                                val ok = runCatching { autoFind() }.getOrDefault(false)
                                if (!ok) subMsg = tr("没找到同名 srt / ass / vtt")
                            }
                        }
                        ControlChip(tr("关闭字幕")) {
                            cues = emptyList()
                            subText = ""
                            subMsg = tr("已关闭")
                        }
                    }
                    Row(
                        Modifier.fillMaxWidth().padding(top = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(tr("字号"), color = TextSub, fontSize = 11.sp)
                        ControlChip("−") {
                            subSize = (subSize - 2).coerceIn(12, 44)
                            Store.subSize = subSize
                        }
                        Text("$subSize", color = TextMain, fontSize = 12.sp)
                        ControlChip("+") {
                            subSize = (subSize + 2).coerceIn(12, 44)
                            Store.subSize = subSize
                        }
                    }
                    Row(
                        Modifier.fillMaxWidth().padding(top = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(tr("延迟"), color = TextSub, fontSize = 11.sp)
                        ControlChip("−1s") {
                            subDelay = (subDelay - 1000).coerceIn(-60_000L, 60_000L)
                            Store.subDelayMs = subDelay
                        }
                        Text(String.format(Locale.US, "%.1fs", subDelay / 1000.0), color = TextMain, fontSize = 12.sp)
                        ControlChip("+1s") {
                            subDelay = (subDelay + 1000).coerceIn(-60_000L, 60_000L)
                            Store.subDelayMs = subDelay
                        }
                    }
                    if (subMsg.isNotBlank()) {
                        Text(subMsg, color = Accent, fontSize = 11.sp, modifier = Modifier.padding(top = 10.dp))
                    }
                }
            }
        }

        err?.let { message ->
            Box(
                Modifier
                    .align(Alignment.Center)
                    .background(Color(0xE6000000), RoundedCornerShape(12.dp))
                    .padding(horizontal = 20.dp, vertical = 16.dp)
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(message, color = Danger, fontSize = 13.sp)
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(
                            Modifier
                                .focusRequester(retryFocus)
                                .focusRing(RoundedCornerShape(8.dp), Color.White)
                                .background(Accent.copy(alpha = 0.18f), RoundedCornerShape(8.dp))
                                .clickable {
                                    controls = true
                                    err = null
                                    sameRetries = 0
                                    switchedSources = 0
                                    failedLines = emptySet()
                                    retrySameSource("用户点重试", immediate = true)
                                }
                                .padding(horizontal = 14.dp, vertical = 8.dp)
                        ) { Text(tr("重试"), color = Accent, fontSize = 12.sp) }
                        // 直播出错时，「下一个频道」比「返回换线路」有用得多：
                        // 文案里说的按钮必须真的存在，否则用户只能退出播放器
                        if (mode == "live" && channels.size > 1) {
                            Box(
                                Modifier
                                    .focusRing(RoundedCornerShape(8.dp), Color.White)
                                    .background(Color(0x33FFFFFF), RoundedCornerShape(8.dp))
                                    .clickable {
                                        controls = true
                                        sameRetries = 0
                                        watchdogRetried = false
                                        switchChannel(1)
                                    }
                                    .padding(horizontal = 14.dp, vertical = 8.dp)
                            ) { Text(tr("下一个频道"), color = Color.White, fontSize = 12.sp) }
                        } else {
                            Box(
                                Modifier
                                    .focusRing(RoundedCornerShape(8.dp), Color.White)
                                    .background(Color(0x33FFFFFF), RoundedCornerShape(8.dp))
                                    .clickable { (ctx as? Activity)?.finish() }
                                    .padding(horizontal = 14.dp, vertical = 8.dp)
                            ) { Text(tr("返回换线路"), color = Color.White, fontSize = 12.sp) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ControlChip(label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Box(
        modifier
            .onFocusChanged { focused = it.isFocused }
            .background(if (focused) Color(0x66FFFFFF) else Color(0x33FFFFFF), RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Text(label, color = Color.White, fontSize = 12.sp)
    }
}

/** 控制条左上角返回按钮：带焦点态（TV 控制条出现时首焦点就在这里，不再需要摸黑往上找） */
@Composable
private fun PlayerBackButton(modifier: Modifier = Modifier, onClick: () -> Unit) {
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
        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = tr("返回"), tint = Color.White)
    }
}
