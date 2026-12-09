package com.tvbox.os.ui.screens

import android.app.Activity
import android.content.Intent
import android.graphics.Color as AndroidColor
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.tvbox.os.data.CmsApi
import com.tvbox.os.data.HistoryItem
import com.tvbox.os.data.LiveApi
import com.tvbox.os.data.LiveChannel
import com.tvbox.os.data.LiveSource
import com.tvbox.os.data.PlayLine
import com.tvbox.os.data.Repo
import com.tvbox.os.data.Resolve
import com.tvbox.os.data.Store
import com.tvbox.os.ui.theme.Accent
import com.tvbox.os.ui.theme.Brand
import com.tvbox.os.ui.theme.Danger
import com.tvbox.os.ui.theme.TextMain
import com.tvbox.os.ui.theme.TextSub
import com.tvbox.os.ui.theme.TVBoxTheme
import com.tvbox.os.util.formatDuration
import kotlinx.coroutines.delay

class PlayerActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        setContent {
            TVBoxTheme { PlayerScreen(intent) }
        }
    }
}

private val ASPECT_LABELS = listOf("适应", "裁剪", "拉伸", "铺满")
private val SPEEDS = listOf(0.75f, 1f, 1.25f, 1.5f, 2f)

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
private fun PlayerScreen(intent: Intent) {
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
    var controls by remember { mutableStateOf(true) }
    var speed by remember { mutableStateOf(Store.speed.takeIf { it in SPEEDS } ?: 1f) }
    var aspect by remember { mutableStateOf(Store.aspect.coerceIn(0, ASPECT_LABELS.size - 1)) }
    var retryTick by remember { mutableStateOf(0) }
    var autoRetry by remember { mutableStateOf(0) }
    var position by remember { mutableStateOf(0L) }
    var duration by remember { mutableStateOf(0L) }
    var isPlaying by remember { mutableStateOf(false) }
    var resumed by remember { mutableStateOf(false) }
    var dragTarget by remember { mutableStateOf<Long?>(null) }

    val player = remember {
        val ds = DefaultHttpDataSource.Factory()
            .setUserAgent(Store.userAgent)
            .setAllowCrossProtocolRedirects(true)
        ExoPlayer.Builder(ctx)
            .setMediaSourceFactory(DefaultMediaSourceFactory(ds))
            .build()
    }

    fun episodeUrl(li: Int, ei: Int): String? = lines.getOrNull(li)?.episodes?.getOrNull(ei)?.url

    fun loadEpisode(li: Int, ei: Int) {
        val line = lines.getOrNull(li) ?: return
        if (line.episodes.isEmpty()) return
        lineIndex = li
        epIndex = ei.coerceIn(0, line.episodes.size - 1)
        rawUrl = line.episodes[epIndex].url
        playUrl = null
        err = null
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
        title = channels[next].name
        rawUrl = channels[next].url
        playUrl = null
        err = null
    }

    fun seekBy(ms: Long) {
        val d = player.duration
        val target = (player.currentPosition + ms).coerceAtLeast(0).let { if (d > 0) it.coerceAtMost(d) else it }
        player.seekTo(target)
        controls = true
    }

    DisposableEffect(player) { onDispose { player.release() } }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (player.duration > 0) duration = player.duration
                if (playbackState == Player.STATE_READY) {
                    loading = false
                    if (mode == "vod" && !resumed) {
                        resumed = true
                        val siteKey = intent.getStringExtra("siteKey").orEmpty()
                        val vodId = intent.getStringExtra("vodId").orEmpty()
                        val saved = Store.history().firstOrNull { it.siteKey == siteKey && it.vodId == vodId }
                        if (saved != null && saved.lineIndex == lineIndex && saved.epIndex == epIndex &&
                            saved.position > 1000 && saved.position < duration - 5000
                        ) {
                            player.seekTo(saved.position)
                        }
                    }
                }
                if (playbackState == Player.STATE_BUFFERING) loading = true
            }

            override fun onPlayerError(error: PlaybackException) {
                loading = false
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
                err = "播放失败：${error.errorCodeName}"
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }

    LaunchedEffect(Unit) {
        if (mode == "vod") {
            val siteKey = intent.getStringExtra("siteKey").orEmpty()
            val vodId = intent.getStringExtra("vodId").orEmpty()
            val site = Repo.siteByKey(siteKey)
            if (site != null) {
                val detail = runCatching { CmsApi.detail(site, vodId) }.getOrNull()
                if (detail != null && detail.lines.isNotEmpty()) {
                    lines = detail.lines
                    title = detail.vod.name
                    picUrl = detail.vod.pic
                    val li = lineIndex.coerceIn(0, detail.lines.size - 1)
                    lineIndex = li
                    epIndex = epIndex.coerceIn(0, detail.lines[li].episodes.size - 1)
                    rawUrl = episodeUrl(li, epIndex)
                } else {
                    err = "没拿到播放地址"
                }
            } else {
                err = "站点信息丢失，返回重新打开"
            }
        } else {
            val sourceUrl = intent.getStringExtra("sourceUrl").orEmpty()
            val channelUrl = intent.getStringExtra("channelUrl").orEmpty()
            channels = runCatching { LiveApi.load(LiveSource("直播", sourceUrl)) }.getOrDefault(emptyList())
            channelIndex = channels.indexOfFirst { it.url == channelUrl }.coerceAtLeast(0)
            title = channels.getOrNull(channelIndex)?.name ?: title
            rawUrl = channels.getOrNull(channelIndex)?.url
            if (rawUrl == null) err = "这个频道没取到地址"
        }
        loading = false
    }

    LaunchedEffect(rawUrl) {
        val raw = rawUrl ?: return@LaunchedEffect
        loading = true
        err = null
        val real = runCatching { Resolve.playable(raw) }.getOrDefault(raw)
        playUrl = real
    }

    LaunchedEffect(playUrl, retryTick) {
        val url = playUrl ?: return@LaunchedEffect
        runCatching {
            player.setMediaItem(MediaItem.fromUri(url))
            player.setPlaybackSpeed(speed)
            player.prepare()
            player.playWhenReady = true
        }.onFailure { err = it.message }
    }

    LaunchedEffect(Unit) {
        while (true) {
            position = player.currentPosition.coerceAtLeast(0)
            if (player.duration > 0) duration = player.duration
            if (player.playbackState == Player.STATE_ENDED) {
                if (mode == "vod") nextEpisode() else switchChannel(1)
            }
            delay(800)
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
                val siteKey = intent.getStringExtra("siteKey").orEmpty()
                val vodId = intent.getStringExtra("vodId").orEmpty()
                if (vodId.isNotBlank()) {
                    Store.saveHistory(
                        HistoryItem(
                            siteKey = siteKey,
                            vodId = vodId,
                            name = title,
                            pic = picUrl,
                            lineIndex = lineIndex,
                            epIndex = epIndex,
                            position = player.currentPosition,
                            duration = player.duration.coerceAtLeast(0),
                            updatedAt = System.currentTimeMillis()
                        )
                    )
                }
            }
        }
    }

    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    var startPos by remember { mutableStateOf(0L) }
    var lastSeekAt by remember { mutableStateOf(0L) }
    var dragAcc by remember { mutableStateOf(0f) }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusRequester(focus)
            .focusable()
            .pointerInput(mode) {
                detectTapGestures(
                    onTap = { controls = !controls },
                    onDoubleTap = { offset ->
                        if (mode == "vod") seekBy(if (offset.x < size.width / 2) -10_000 else 10_000)
                    }
                )
            }
            .pointerInput(mode) {
                if (mode != "vod") return@pointerInput
                detectHorizontalDragGestures(
                    onDragStart = {
                        startPos = player.currentPosition
                        dragAcc = 0f
                        controls = true
                    },
                    onDragEnd = {
                        dragTarget?.let { player.seekTo(it) }
                        dragTarget = null
                    },
                    onDragCancel = { dragTarget = null }
                ) { change, amount ->
                    change.consume()
                    if (player.duration <= 0) return@detectHorizontalDragGestures
                    dragAcc += amount
                    val delta = (dragAcc / size.width) * player.duration
                    dragTarget = (startPos + delta.toLong()).coerceIn(0, player.duration)
                }
            }
            .onKeyEvent { e ->
                if (e.type != KeyEventType.KeyDown) return@onKeyEvent false
                val now = System.currentTimeMillis()
                val repeat = now - lastSeekAt < 170
                when (e.key) {
                    Key.DirectionCenter, Key.Enter -> {
                        if (player.isPlaying) player.pause() else player.play()
                        controls = true
                        true
                    }
                    Key.DirectionLeft -> {
                        lastSeekAt = now
                        seekBy(if (repeat) -3_000 else -10_000)
                        true
                    }
                    Key.DirectionRight -> {
                        lastSeekAt = now
                        seekBy(if (repeat) 3_000 else 10_000)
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
            modifier = Modifier.fillMaxSize()
        )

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
                        ControlChip("${speed}x") {
                            val next = SPEEDS[(SPEEDS.indexOf(speed).let { if (it < 0) 0 else it } + 1) % SPEEDS.size]
                            speed = next
                            Store.speed = next
                            player.setPlaybackSpeed(next)
                        }
                        ControlChip(ASPECT_LABELS[aspect]) {
                            aspect = (aspect + 1) % ASPECT_LABELS.size
                            Store.aspect = aspect
                        }
                        if (mode == "live") {
                            ControlChip("上一个") { switchChannel(-1) }
                            ControlChip("下一个") { switchChannel(1) }
                        } else {
                            ControlChip("上一集") { prevEpisode() }
                            ControlChip("下一集") { nextEpisode() }
                            if (lines.size > 1) {
                                ControlChip("换线路") {
                                    lineIndex = (lineIndex + 1) % lines.size
                                    epIndex = epIndex.coerceAtMost(lines[lineIndex].episodes.size - 1)
                                    rawUrl = lines[lineIndex].episodes.getOrNull(epIndex)?.url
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
                                .clickable { controls = true; err = null; autoRetry = 0; retryTick += 1 }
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
