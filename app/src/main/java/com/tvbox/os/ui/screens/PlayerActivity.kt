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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.MediaSession
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.tvbox.os.data.CmsApi
import com.tvbox.os.data.HistoryItem
import com.tvbox.os.data.LiveApi
import com.tvbox.os.data.LiveChannel
import com.tvbox.os.data.LiveSource
import com.tvbox.os.data.PlayLine
import com.tvbox.os.data.PlayerTuning
import com.tvbox.os.data.Repo
import com.tvbox.os.data.Resolve
import com.tvbox.os.data.SearchMerge
import com.tvbox.os.data.Site
import com.tvbox.os.data.Vod
import com.tvbox.os.data.Store
import com.tvbox.os.data.Subtitle
import com.tvbox.os.ui.theme.Accent
import com.tvbox.os.ui.theme.Brand
import com.tvbox.os.ui.theme.Danger
import com.tvbox.os.ui.theme.Line
import com.tvbox.os.ui.theme.Surface1
import com.tvbox.os.ui.theme.Surface2
import com.tvbox.os.ui.theme.TextMain
import com.tvbox.os.ui.theme.TextSub
import com.tvbox.os.ui.theme.TVBoxTheme
import com.tvbox.os.util.RemoteBus
import com.tvbox.os.util.formatDuration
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

private val ASPECT_LABELS = listOf("适应", "裁剪", "拉伸", "铺满")
private val SPEEDS = listOf(0.75f, 1f, 1.25f, 1.5f, 2f)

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
    var autoRetry by remember { mutableStateOf(0) }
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
    val scope = rememberCoroutineScope()

    // 断点位置只在进页面读一次；线路/集数变化后不再续播旧位置
    val resumeAt = remember {
        if (mode != "vod") null else runCatching {
            Store.history().firstOrNull {
                it.siteKey == siteKey && it.vodId == vodId &&
                    it.lineIndex == lineIndex && it.epIndex == epIndex
            }?.position
        }.getOrNull()
    }

    val player = remember {
        val http = DefaultHttpDataSource.Factory()
            .setUserAgent(Store.userAgent)
            .setAllowCrossProtocolRedirects(true)
        // DefaultDataSource 认 http/https，同时按 scheme 分派 file / rtmp / udp，
        // 光用 DefaultHttpDataSource 的话直播源里的 rtmp 与本地文件都播不了
        val ds = androidx.media3.datasource.DefaultDataSource.Factory(ctx, http)
        val lowLatency = mode == "live" && Store.liveBuffer == 1
        ExoPlayer.Builder(ctx)
            .setMediaSourceFactory(DefaultMediaSourceFactory(ds))
            .setLoadControl(PlayerTuning.loadControl(lowLatency))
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

    fun loadEpisode(li: Int, ei: Int) {
        val line = lines.getOrNull(li) ?: return
        if (line.episodes.isEmpty()) return
        lineIndex = li
        epIndex = ei.coerceIn(0, line.episodes.size - 1)
        rawUrl = line.episodes[epIndex].url
        playUrl = null
        err = null
        crossTried = false
        position = 0L
        duration = 0L
        loadTick += 1
    }

    fun nextEpisode() {
        val line = lines.getOrNull(lineIndex) ?: return
        autoRetry = 0
        if (epIndex + 1 < line.episodes.size) loadEpisode(lineIndex, epIndex + 1) else err = "已经是最后一集"
    }

    fun prevEpisode() {
        autoRetry = 0
        if (epIndex > 0) loadEpisode(lineIndex, epIndex - 1)
    }

    fun switchChannel(delta: Int) {
        if (channels.isEmpty()) return
        val next = (channelIndex + delta + channels.size) % channels.size
        channelIndex = next
        autoRetry = 0
        triedLiveUrls = emptySet()
        title = channels[next].name
        rawUrl = channels[next].url
        playUrl = null
        err = null
        position = 0L
        duration = 0L
        loadTick += 1
    }

    fun refreshAudio(tracks: androidx.media3.common.Tracks) {
        val list = mutableListOf<AudioTrack>()
        tracks.groups.forEachIndexed { gi, group ->
            if (group.type != androidx.media3.common.C.TRACK_TYPE_AUDIO) return@forEachIndexed
            for (ti in 0 until group.length) {
                val f = group.getTrackFormat(ti)
                val label = f.label?.takeIf { it.isNotBlank() }
                    ?: f.language?.takeIf { it.isNotBlank() && it != "und" }
                    ?: "音轨 ${ti + 1}"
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
        if (channels.isEmpty() || n !in 1..channels.size) return
        val idx = n - 1
        channelIndex = idx
        autoRetry = 0
        triedLiveUrls = emptySet()
        title = channels[idx].name
        rawUrl = channels[idx].url
        playUrl = null
        err = null
        position = 0L
        duration = 0L
        loadTick += 1
    }

    fun seekBy(ms: Long) {
        val d = player.duration
        val target = (player.currentPosition + ms).coerceAtLeast(0).let { if (d > 0) it.coerceAtMost(d) else it }
        player.seekTo(target)
        controls = true
    }

    fun applyCues(list: List<Subtitle.Cue>, from: String) {
        cues = list
        subText = ""
        subMsg = "已加载 ${list.size} 条 · $from"
    }

    suspend fun loadSub(url: String): Boolean {
        val bytes = withContext(Dispatchers.IO) {
            runCatching { Repo.net.getBytes(url, timeoutSec = 15) }.getOrNull()
        } ?: return false
        val list = Subtitle.parse(Subtitle.decode(bytes))
        if (list.isEmpty()) return false
        applyCues(list, "外部地址")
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
        applyCues(found.second, "同名文件")
        return true
    }

    /**
     * 跨站换源：本片所有线路都失败后，用片名在其它可搜索站点并发找同名影片，
     * 命中后把第一个可播的线路灌进播放器。整个过程最多试 8 个站点、单站 10 秒。
     */
    suspend fun tryCrossSource(): Boolean {
        if (mode != "vod" || title.isBlank()) return false
        val sites = Repo.config?.playableSites
            ?.filter { it.searchable && it.key != siteKey }
            ?.take(8) ?: return false
        if (sites.isEmpty()) return false
        crossSearching = true
        val found = withContext(Dispatchers.IO) {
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
        crossSearching = false
        if (found == null) return false
        val (siteName, newLines, newPic) = found
        lines = newLines
        lineIndex = 0
        epIndex = epIndex.coerceAtMost(newLines[0].episodes.size - 1)
        rawUrl = newLines[0].episodes[epIndex].url
        if (picUrl.isBlank()) picUrl = newPic
        crossTried = true
        loadTick += 1
        err = null
        // 用 Toast 提示已从哪个站换源
        runCatching {
            android.widget.Toast.makeText(ctx, "已从「$siteName」换源", android.widget.Toast.LENGTH_SHORT).show()
        }
        return true
    }

    DisposableEffect(player) { onDispose { player.release() } }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onTracksChanged(tracks: androidx.media3.common.Tracks) {
                refreshAudio(tracks)
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (player.duration > 0) duration = player.duration
                if (playbackState == Player.STATE_READY) {
                    loading = false
                    if (mode == "vod") {
                        if (!introSeekDone && mark.skip && mark.introEndMs > 1_000 &&
                            mark.introEndMs < duration - 1_000 &&
                            player.currentPosition < mark.introEndMs
                        ) {
                            introSeekDone = true
                            player.seekTo(mark.introEndMs)
                        } else if (!resumed) {
                            if (resumeAt != null && resumeAt > 1_000 && resumeAt < duration - 5_000) {
                                player.seekTo(resumeAt)
                            }
                        }
                        resumed = true
                    }
                }
                if (playbackState == Player.STATE_BUFFERING) loading = true
            }

            override fun onPlayerError(error: PlaybackException) {
                loading = false
                countdown = null
                // 出错时先收起弹层，避免错误提示压在字幕/设置面板上
                morePanel = false
                subPanel = false
                // 直播：同一频道的备用线路自动切换（FongMi 口碑点），跳过已试过的地址
                if (mode == "live" && Store.liveAutoSwitch) {
                    val current = channels.getOrNull(channelIndex)
                    val failed = rawUrl.orEmpty()
                    if (current != null && failed.isNotBlank()) {
                        val nextUrl = LiveApi.fallbackUrls(current.name, failed)
                            .firstOrNull { it !in triedLiveUrls }
                        if (nextUrl != null) {
                            triedLiveUrls = triedLiveUrls + failed
                            err = null
                            rawUrl = nextUrl
                            return
                        }
                    }
                }
                // 同集换下一条线路再试，最多两次；仍失败才把错误交给用户
                if (mode == "vod" && autoRetry < 2 && lines.size > 1) {
                    val next = (lineIndex + 1) % lines.size
                    if (next != lineIndex && lines[next].episodes.isNotEmpty()) {
                        autoRetry += 1
                        err = null
                        loadEpisode(next, epIndex.coerceAtMost(lines[next].episodes.size - 1))
                        return
                    }
                }
                // 本片线路都试过了：跨站按片名找同名资源再试一次
                if (mode == "vod" && !crossTried && !crossSearching) {
                    crossTried = true
                    scope.launch {
                        val ok = tryCrossSource()
                        if (!ok) err = playerErrorText(error)
                    }
                    return
                }
                err = playerErrorText(error)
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
                err = "本地文件不存在或已被删除"
            }
        } else if (mode == "vod") {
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
                    err = if (detail == null) "没拿到播放地址" else "这部片没有可播放的线路"
                }
            } else {
                err = "站点信息丢失，返回重新打开"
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
            if (rawUrl == null) err = "这个频道没取到地址"
        }
      }.onFailure { err = it.message ?: "加载失败" }
        loading = false
    }

    LaunchedEffect(rawUrl, lineIndex, epIndex, loadTick) {
        val raw = rawUrl ?: return@LaunchedEffect
        loading = true
        err = null
        playUrl = null
        if (mode == "local") {
            // 本地文件无需解析，直接播放
            playUrl = raw
            return@LaunchedEffect
        }
        var resolved = true
        val real = runCatching { Resolve.playable(raw) }.getOrElse { e ->
            resolved = false
            err = e.message ?: "这条线路没法直接播放"
            raw
        }
        if (resolved) {
            playUrl = real
        } else {
            loading = false
        }
    }

    LaunchedEffect(playUrl, retryTick) {
        val url = playUrl ?: return@LaunchedEffect
        runCatching {
            val subtitle = if (mode == "live") {
                channels.getOrNull(channelIndex)?.group.orEmpty()
            } else {
                "第 ${epIndex + 1} 集 · ${lines.getOrNull(lineIndex)?.name.orEmpty()}"
            }
            val metadata = MediaMetadata.Builder()
                .setTitle(title.ifBlank { "正在播放" })
                .setSubtitle(subtitle.ifBlank { null })
                .setArtworkUri(if (picUrl.isNotBlank()) android.net.Uri.parse(picUrl) else null)
                .build()
            player.setMediaItem(MediaItem.Builder().setUri(url).setMediaMetadata(metadata).build())
            player.setPlaybackSpeed(speed)
            player.prepare()
            player.playWhenReady = true
        }.onFailure {
            loading = false
            err = it.message ?: "播放失败"
        }
    }

    LaunchedEffect(Unit) {
        while (true) {
            position = player.currentPosition.coerceAtLeast(0)
            if (player.duration > 0) duration = player.duration
            if (player.playbackState == Player.STATE_ENDED) {
                if (mode == "vod") {
                    val eps = lines.getOrNull(lineIndex)?.episodes?.size ?: 0
                    if (epIndex + 1 < eps) {
                        if (countdown == null) { countdown = 5; outroArmed = true }
                    } else if (err == null) {
                        err = "已经是最后一集"
                    }
                } else if (err == null) {
                    // 直播流结束不再自动循环换台，避免 800ms 一次无限切源
                    err = "直播已结束，按「下一个」换台"
                }
            } else if (
                mode == "vod" && mark.skip && mark.outroMs > 0 && duration > 0 &&
                position >= duration - mark.outroMs && countdown == null && !outroArmed
            ) {
                countdown = 5
                outroArmed = true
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
        subMsg = "正在找同名字幕…"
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

    // 是否支持画中画：仅手机端、正在播放且无错误时可用。
    // 注意：返回键不再自动进画中画（那样容易让用户误以为程序卡住/退不出去），
    // 改为在「更多」面板里提供显式的「画中画小窗」按钮，按需开启。
    val canPip = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !ctx.isTvUi() && isPlaying && err == null
    BackHandler(enabled = subPanel || morePanel) {
        if (subPanel) subPanel = false else morePanel = false
    }
    // 播放中按返回：先收起控制栏，再按一次才退出播放器（符合常见播放器两步返回习惯，
    // 且绝不把小窗强加给用户）。
    BackHandler(enabled = !subPanel && !morePanel && canPip && controls) {
        controls = false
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

    LaunchedEffect(controls, isPlaying, dragTarget) {
        if (controls && isPlaying && dragTarget == null) {
            delay(4500)
            controls = false
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            if (mode == "vod") {
                if (vodId.isNotBlank()) {
                    Store.saveHistory(
                        HistoryItem(
                            siteKey = siteKey,
                            vodId = vodId,
                            name = title,
                            pic = picUrl,
                            lineIndex = lineIndex,
                            epIndex = epIndex,
                            position = position,
                            duration = duration.coerceAtLeast(0),
                            updatedAt = System.currentTimeMillis()
                        )
                    )
                }
            }
        }
    }

    val focus = remember { FocusRequester() }
    // 等第一帧布局完成再抢焦点，避免 FocusRequester 未挂载时抛异常
    LaunchedEffect(Unit) {
        delay(80)
        runCatching { focus.requestFocus() }
    }
    var startPos by remember { mutableStateOf(0L) }
    var dragAcc by remember { mutableStateOf(0f) }
    // 手机手势状态：亮度 -1 表示跟随系统；锁定时只响应单击解锁
    var bright by remember { mutableStateOf(-1f) }
    var volumeGesture by remember { mutableStateOf(1f) }
    var gestureHint by remember { mutableStateOf<String?>(null) }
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
            delay(1200)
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
            "ok" -> { if (player.isPlaying) player.pause() else player.play(); controls = true }
            "menu" -> controls = !controls
            "back" -> (ctx as? Activity)?.finish()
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
                        if (locked) gestureHint = "已锁定 · 长按解锁" else controls = !controls
                    },
                    onDoubleTap = { offset ->
                        if (!locked && mode == "vod") seekBy(if (offset.x < size.width / 2) -10_000 else 10_000)
                    },
                    onLongPress = {
                        locked = !locked
                        controls = true
                        gestureHint = if (locked) "触控已锁定 · 长按解锁" else "触控已解锁"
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
                                gestureHint = "亮度 ${(bright * 100).toInt()}%"
                            } else {
                                volumeGesture = (volumeGesture + ratio).coerceIn(0f, 1f)
                                player.volume = volumeGesture
                                gestureHint = "音量 ${(volumeGesture * 100).toInt()}%"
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
                        gestureHint = "缩放 ${String.format(Locale.US, "%.1f", zoom)}x"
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

                // 直播数字键换台：连按 1.2 秒内的数字拼成频道号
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
                        if (mode == "live") switchChannel(-1) else prevEpisode()
                        true
                    }
                    Key.DirectionDown -> {
                        if (mode == "live") switchChannel(1) else nextEpisode()
                        true
                    }
                    Key.Menu -> { controls = !controls; true }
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

        // 手势提示 / 锁定状态
        if (gestureHint != null || locked) {
            Box(
                Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 56.dp)
                    .background(Color(0xC4000000), RoundedCornerShape(20.dp))
                    .padding(horizontal = 14.dp, vertical = 7.dp)
            ) {
                Text(gestureHint ?: "触控已锁定", color = TextMain, fontSize = 12.sp)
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
                    color = TextMain, fontSize = 14.sp, fontWeight = FontWeight.Medium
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
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        Modifier
                            .size(38.dp)
                            .background(Color(0x66000000), RoundedCornerShape(10.dp))
                            .clickable { (ctx as? Activity)?.finish() },
                        contentAlignment = Alignment.Center
                    ) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回", tint = TextMain) }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            title.ifBlank { "正在播放" },
                            color = TextMain, fontSize = 16.sp, fontWeight = FontWeight.Medium,
                            maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                        val sub = if (mode == "live") {
                            channels.getOrNull(channelIndex)?.group.orEmpty()
                        } else {
                            "第 ${epIndex + 1} 集 · ${lines.getOrNull(lineIndex)?.name.orEmpty()}"
                        }
                        if (sub.isNotBlank()) Text(sub, color = TextSub, fontSize = 11.sp)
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
                        Text("本片线路不可用，正在其它站点找源…", color = TextSub, fontSize = 12.sp)
                    }
                } else if (loading && err == null) {
                    // 缓冲/初次起播时给一个明确的居中提示，别只在右上角转小圈
                    Column(
                        Modifier.align(Alignment.Center),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        CircularProgressIndicator(color = Brand, strokeWidth = 3.dp, modifier = Modifier.size(34.dp))
                        Spacer(Modifier.height(8.dp))
                        Text("缓冲中…", color = TextSub, fontSize = 12.sp)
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
                        Text(if (isPlaying) "❚❚" else "▶", color = TextMain, fontSize = 22.sp)
                    }
                }

                Column(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 14.dp)
                ) {
                    if (mode == "vod" && duration > 0) {
                        Slider(
                            value = ((dragTarget ?: position).toFloat() / duration).coerceIn(0f, 1f),
                            onValueChange = { player.seekTo((it * duration).toLong()) },
                            colors = SliderDefaults.colors(
                                thumbColor = Brand,
                                activeTrackColor = Brand,
                                inactiveTrackColor = Color(0x33FFFFFF)
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(formatDuration(dragTarget ?: position), color = TextSub, fontSize = 11.sp)
                            Text(formatDuration(duration), color = TextSub, fontSize = 11.sp)
                        }
                    }
                    Row(
                        Modifier.fillMaxWidth().padding(top = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ControlChip(if (cues.isEmpty()) "字幕" else "字幕 ✓") {
                            subPanel = true
                            controls = true
                        }
                        ControlChip("更多") {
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
                        // 一键切换到 mpv 软解内核（保留当前集/频道进度参数）
                        if (Store.mpvAvailable) {
                            ControlChip("mpv内核") {
                                val i = android.content.Intent(ctx, com.tvbox.os.ui.screens.MpvPlayerActivity::class.java)
                                intent.extras?.let { i.putExtras(it) }
                                i.flags = android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP or android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP
                                ctx.startActivity(i)
                                // 切内核后必须结束当前播放器，否则返回键会回到仍在播放的旧实例
                                (ctx as? android.app.Activity)?.finish()
                            }
                        }
                    }
                    Row(
                        Modifier.fillMaxWidth().padding(top = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (mode == "live") {
                            ControlChip("上一个") { switchChannel(-1) }
                            ControlChip("下一个") { switchChannel(1) }
                        } else {
                            ControlChip("上一集") { prevEpisode() }
                            ControlChip("下一集") { nextEpisode() }
                            if (lines.size > 1) {
                                ControlChip("换线路") {
                                    val next = lines.indices.firstOrNull { it != lineIndex } ?: lineIndex
                                    lineIndex = next
                                    epIndex = epIndex.coerceIn(0, lines[next].episodes.size - 1)
                                    rawUrl = lines[next].episodes[epIndex].url
                                    playUrl = null
                                    autoRetry = 0
                                }
                            }
                        }
                        Spacer(Modifier.weight(1f))
                        ControlChip("退出") { (ctx as? Activity)?.finish() }
                    }
                }
            }
        }

        countdown?.let { c ->
            Box(
                Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 16.dp, bottom = if (controls) 138.dp else 22.dp)
                    .background(Color(0xE6000000), RoundedCornerShape(10.dp))
                    .padding(horizontal = 12.dp, vertical = 9.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${c}s 后播下一集", color = TextMain, fontSize = 12.sp)
                    Spacer(Modifier.width(8.dp))
                    Box(
                        Modifier
                            .background(Accent.copy(alpha = 0.2f), RoundedCornerShape(7.dp))
                            .clickable { countdown = null; nextEpisode() }
                            .padding(horizontal = 9.dp, vertical = 5.dp)
                    ) { Text("立即", color = Accent, fontSize = 11.sp) }
                    Spacer(Modifier.width(6.dp))
                    Box(
                        Modifier
                            .background(Color(0x33FFFFFF), RoundedCornerShape(7.dp))
                            .clickable { countdown = null }
                            .padding(horizontal = 9.dp, vertical = 5.dp)
                    ) { Text("取消", color = TextSub, fontSize = 11.sp) }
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
                        Text("播放设置", color = TextMain, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.weight(1f))
                        Text("关闭", color = TextSub, fontSize = 12.sp, modifier = Modifier.clickable { morePanel = false })
                    }

                    Text("音轨", color = TextSub, fontSize = 11.sp, modifier = Modifier.padding(top = 12.dp))
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(top = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ControlChip(if (audioPick < 0) "自动 ✓" else "自动") {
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
                        if (audioTracks.isEmpty()) Text("当前没有可选音轨", color = TextSub, fontSize = 11.sp)
                    }

                    if (mode == "vod") {
                    Text("片头片尾", color = TextSub, fontSize = 11.sp, modifier = Modifier.padding(top = 14.dp))
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(top = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ControlChip(
                            if (mark.introEndMs > 0) "片头 ${formatDuration(mark.introEndMs)}" else "记片头结束"
                        ) {
                            if (position >= 1000) {
                                mark = mark.copy(introEndMs = position)
                                Store.setMark(vodKey, mark)
                            }
                        }
                        ControlChip(
                            if (mark.outroMs > 0) "片尾 ${formatDuration(mark.outroMs)}" else "记片尾开始"
                        ) {
                            if (duration > 0 && position < duration) {
                                mark = mark.copy(outroMs = duration - position)
                                Store.setMark(vodKey, mark)
                            }
                        }
                        ControlChip(if (mark.skip) "自动跳过 ✓" else "自动跳过") {
                            mark = mark.copy(skip = !mark.skip)
                            Store.setMark(vodKey, mark)
                        }
                        ControlChip("清除") {
                            mark = Store.PlayMark()
                            Store.clearMark(vodKey)
                        }
                    }
                    Text(
                        "记在当前播放位置；只对这部片生效。片尾按「距结尾的时长」记，换集不用重记。",
                        color = TextSub, fontSize = 10.sp, lineHeight = 15.sp,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                    }

                    Row(
                        Modifier.fillMaxWidth().padding(top = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("画面", color = TextSub, fontSize = 11.sp)
                        ControlChip(ASPECT_LABELS[aspect]) {
                            aspect = (aspect + 1) % ASPECT_LABELS.size
                            Store.aspect = aspect
                        }
                        Text("长按左右 = 2x，短按 = ±10 秒", color = TextSub, fontSize = 10.sp)
                    }
                    // 画中画：改为显式入口，用户想边看边做别的事时点这里，不再由返回键强制触发
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !ctx.isTvUi()) {
                        Row(
                            Modifier.fillMaxWidth().padding(top = 14.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ControlChip("画中画小窗") {
                                morePanel = false
                                enterPip()
                            }
                            Text("边看边用其他应用（手机端）", color = TextSub, fontSize = 10.sp)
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
                        .padding(20.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("字幕", color = TextMain, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.weight(1f))
                        Text("关闭", color = TextSub, fontSize = 12.sp, modifier = Modifier.clickable { subPanel = false })
                    }
                    Text(
                        "外挂 srt / ass / vtt 地址，也可以自动找同名文件",
                        color = TextSub, fontSize = 11.sp, modifier = Modifier.padding(top = 6.dp)
                    )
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
                    Row(
                        Modifier.fillMaxWidth().padding(top = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ControlChip("加载") {
                            val u = subInput.trim()
                            if (u.isBlank() || !u.startsWith("http")) {
                                subMsg = "先填一个 http(s) 字幕地址"
                            } else {
                                subMsg = "加载中…"
                                scope.launch(Dispatchers.Main) {
                                    val ok = runCatching { loadSub(u) }.getOrDefault(false)
                                    if (!ok) subMsg = "没加载到，检查链接或格式"
                                }
                            }
                        }
                        ControlChip("自动查找") {
                            subMsg = "查找中…"
                            scope.launch(Dispatchers.Main) {
                                val ok = runCatching { autoFind() }.getOrDefault(false)
                                if (!ok) subMsg = "没找到同名 srt / ass / vtt"
                            }
                        }
                        ControlChip("关闭字幕") {
                            cues = emptyList()
                            subText = ""
                            subMsg = "已关闭"
                        }
                    }
                    Row(
                        Modifier.fillMaxWidth().padding(top = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("字号", color = TextSub, fontSize = 11.sp)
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
                        Text("延迟", color = TextSub, fontSize = 11.sp)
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
                                .background(Accent.copy(alpha = 0.18f), RoundedCornerShape(8.dp))
                                .clickable { controls = true; err = null; autoRetry = 0; retryTick += 1; loadTick += 1 }
                                .padding(horizontal = 14.dp, vertical = 8.dp)
                        ) { Text("重试", color = Accent, fontSize = 12.sp) }
                        Box(
                            Modifier
                                .background(Color(0x33FFFFFF), RoundedCornerShape(8.dp))
                                .clickable { (ctx as? Activity)?.finish() }
                                .padding(horizontal = 14.dp, vertical = 8.dp)
                        ) { Text("返回换线路", color = TextMain, fontSize = 12.sp) }
                    }
                }
            }
        }
    }
}

/** 把 ExoPlayer 的错误码翻译成能照着操作的提示，码值仍保留在后面方便排查 */
private fun playerErrorText(error: PlaybackException): String {
    // 只给用户看人话；具体错误码打在日志里排查
    android.util.Log.w("TVboxPlayer", "player error: ${error.errorCodeName} / ${error.message}")
    val hint = when (error.errorCode) {
        PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,
        PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND ->
            "源返回了错误状态码（可能是线路失效）"
        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT ->
            "网络连不上这个源，检查网络或换条线路"
        PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
        PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED,
        PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED,
        PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED ->
            "源返回的不是可播放媒体，可能要在站点内解析"
        PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
        PlaybackException.ERROR_CODE_DECODING_FAILED ->
            "本机解码失败，换条线路或换个低码率源"
        else -> "播放中断，可以重试或换条线路"
    }
    return "播放失败：$hint"
}

@Composable
private fun ControlChip(label: String, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Box(
        Modifier
            .onFocusChanged { focused = it.isFocused }
            .background(if (focused) Color(0x66FFFFFF) else Color(0x33FFFFFF), RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Text(label, color = TextMain, fontSize = 12.sp)
    }
}
