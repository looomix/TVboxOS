package com.tvbox.os.ui.screens

import android.app.Activity
import android.content.Intent
import android.graphics.Color as AndroidColor
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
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
            TVBoxTheme {
                PlayerScreen(intent)
            }
        }
    }
}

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
    var speed by remember { mutableStateOf(1f) }
    var aspect by remember { mutableStateOf(0) }
    var position by remember { mutableStateOf(0L) }
    var duration by remember { mutableStateOf(0L) }
    var isPlaying by remember { mutableStateOf(false) }
    var resumed by remember { mutableStateOf(false) }

    val player = remember {
        val ds = DefaultHttpDataSource.Factory()
            .setUserAgent(Store.userAgent)
            .setAllowCrossProtocolRedirects(true)
        ExoPlayer.Builder(ctx)
            .setMediaSourceFactory(DefaultMediaSourceFactory(ds))
            .build()
    }

    fun episodeUrl(li: Int, ei: Int): String? =
        lines.getOrNull(li)?.episodes?.getOrNull(ei)?.url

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
        if (epIndex + 1 < line.episodes.size) loadEpisode(lineIndex, epIndex + 1) else err = "已经是最后一集"
    }

    fun prevEpisode() {
        if (epIndex > 0) loadEpisode(lineIndex, epIndex - 1)
    }

    fun switchChannel(delta: Int) {
        if (channels.isEmpty()) return
        val next = (channelIndex + delta + channels.size) % channels.size
        channelIndex = next
        title = channels[next].name
        rawUrl = channels[next].url
        playUrl = null
        err = null
    }

    DisposableEffect(player) {
        onDispose { player.release() }
    }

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
                        val saved = Store.history()
                            .firstOrNull { it.vodId == intent.getStringExtra("vodId") }?.position ?: 0L
                        if (saved > 0 && saved < duration - 5000) player.seekTo(saved)
                    }
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                loading = false
                err = "播放失败：${error.errorCodeName}"
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }

    // 初始化数据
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

    LaunchedEffect(playUrl) {
        val url = playUrl ?: return@LaunchedEffect
        runCatching {
            player.setMediaItem(MediaItem.fromUri(url))
            player.prepare()
            player.playWhenReady = true
        }.onFailure { err = it.message }
    }

    LaunchedEffect(Unit) {
        while (true) {
            position = player.currentPosition.coerceAtLeast(0)
            if (player.duration > 0) duration = player.duration
            if (player.playbackState == Player.STATE_ENDED) {
                if (mode == "vod") nextEpisode() else if (mode == "live") switchChannel(1)
            }
            delay(800)
        }
    }

    LaunchedEffect(controls, isPlaying) {
        if (controls && isPlaying) {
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

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusRequester(focus)
            .focusable()
            .onKeyEvent { e ->
                if (e.type != KeyEventType.KeyDown) return@onKeyEvent false
                when (e.key) {
                    Key.DirectionCenter, Key.Enter -> {
                        if (player.isPlaying) player.pause() else player.play()
                        controls = true
                        true
                    }
                    Key.DirectionLeft -> {
                        player.seekTo((player.currentPosition - 10_000).coerceAtLeast(0))
                        controls = true
                        true
                    }
                    Key.DirectionRight -> {
                        val d = player.duration
                        val target = if (d > 0) (player.currentPosition + 10_000).coerceAtMost(d) else player.currentPosition + 10_000
                        player.seekTo(target)
                        controls = true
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
                    Key.Menu -> {
                        controls = !controls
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
            modifier = Modifier.fillMaxSize()
        )

        AnimatedVisibility(visible = controls) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0f to Color(0xB3000000),
                            0.35f to Color(0x00000000),
                            1f to Color(0xC9000000)
                        )
                    )
                    .pointerInput(Unit) { detectTapGestures { controls = false } }
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        Modifier
                            .width(40.dp).height(40.dp)
                            .background(Color(0x66000000), RoundedCornerShape(10.dp))
                            .clickable { (ctx as? Activity)?.finish() },
                        contentAlignment = Alignment.Center
                    ) { Icon(Icons.Filled.ArrowBack, contentDescription = "返回", tint = TextMain) }
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(title.ifBlank { "正在播放" }, color = TextMain, fontSize = 16.sp, maxLines = 1)
                        val sub = if (mode == "live") {
                            channels.getOrNull(channelIndex)?.group.orEmpty()
                        } else {
                            "第 ${epIndex + 1} 集 · ${lines.getOrNull(lineIndex)?.name.orEmpty()}"
                        }
                        if (sub.isNotBlank()) Text(sub, color = TextSub, fontSize = 11.sp)
                    }
                    if (loading) Text("加载中…", color = TextSub, fontSize = 12.sp)
                }

                Box(
                    Modifier
                        .align(Alignment.Center)
                        .width(64.dp).height(64.dp)
                        .background(Color(0x88000000), RoundedCornerShape(32.dp))
                        .clickable { if (player.isPlaying) player.pause() else player.play() },
                    contentAlignment = Alignment.Center
                ) {
                    Text(if (isPlaying) "❚❚" else "▶", color = TextMain, fontSize = 22.sp)
                }

                Column(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 14.dp)
                ) {
                    if (mode == "vod" && duration > 0) {
                        Slider(
                            value = (position.toFloat() / duration).coerceIn(0f, 1f),
                            onValueChange = { player.seekTo((it * duration).toLong()) },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(formatDuration(position), color = TextSub, fontSize = 11.sp)
                            Text(formatDuration(duration), color = TextSub, fontSize = 11.sp)
                        }
                    }
                    Row(
                        Modifier.fillMaxWidth().padding(top = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ControlChip("${speed}x") {
                            speed = when (speed) {
                                1f -> 1.25f
                                1.25f -> 1.5f
                                1.5f -> 2f
                                2f -> 0.75f
                                else -> 1f
                            }
                            player.setPlaybackSpeed(speed)
                        }
                        ControlChip(listOf("适应", "裁剪", "拉伸", "铺满")[aspect]) {
                            aspect = (aspect + 1) % 4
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
                                }
                            }
                        }
                        Spacer(Modifier.weight(1f))
                        ControlChip("退出") { (ctx as? Activity)?.finish() }
                    }
                }
            }
        }

        if (!err.isNullOrBlank()) {
            Box(
                Modifier
                    .align(Alignment.Center)
                    .background(Color(0xE6000000), RoundedCornerShape(12.dp))
                    .padding(horizontal = 20.dp, vertical = 16.dp)
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(err!!, color = Color(0xFFFF8A8A), fontSize = 13.sp)
                    Spacer(Modifier.height(10.dp))
                    Box(
                        Modifier
                            .background(Color(0x33FFFFFF), RoundedCornerShape(8.dp))
                            .clickable { (ctx as? Activity)?.finish() }
                            .padding(horizontal = 14.dp, vertical = 8.dp)
                    ) { Text("返回换条线路", color = TextMain, fontSize = 12.sp) }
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
