package com.tvbox.os.ui.screens

import android.content.Context
import android.os.Bundle
import android.view.ViewGroup
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.tvbox.os.data.Repo
import com.tvbox.os.ui.theme.AppType
import com.tvbox.os.ui.theme.Brand
import com.tvbox.os.ui.theme.BrandSoft
import com.tvbox.os.ui.theme.Line
import com.tvbox.os.ui.theme.Surface1
import com.tvbox.os.ui.theme.TextMain
import com.tvbox.os.ui.theme.TextSub
import com.tvbox.os.ui.theme.TVBoxTheme
import com.tvbox.os.data.Store
import org.json.JSONArray
import org.json.JSONObject
import com.tvbox.os.util.tr

/**
 * 多画面（#20）：同屏最多 4 路直播，点击某路切换声音来源。
 *
 * 实现要点：
 * - 每路一个独立 ExoPlayer + PlayerView，音频只给当前选中的一路（其余 setVolume(0)），避免混音。
 * - 并发路数受 Store.multiViewMax 限制（2~4），低端设备可调低；同时给出弱网提示。
 * - 频道列表由直播页序列化成 JSON 传入，避免重复解析直播源。
 */
class MultiViewActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(com.tvbox.os.util.L10n.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 多画面是纯观看场景，没有播放器内部的 KEEP_SCREEN_ON，这里自己加
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val channelsJson = intent.getStringExtra("channels").orEmpty()
        val sourceName = intent.getStringExtra("sourceName").orEmpty()
        val channels = parseChannels(channelsJson)
        setContent {
            TVBoxTheme {
                com.tvbox.os.ui.theme.RtlProvider {
                    MultiViewScreen(channels, sourceName, onFinish = { finish() })
                }
            }
        }
    }

    companion object {
        fun parseChannels(json: String): List<Channel> {
            val out = mutableListOf<Channel>()
            runCatching {
                val arr = JSONArray(json)
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val url = o.optString("url")
                    if (url.isNotBlank()) {
                        out += Channel(
                            o.optString("name"), url,
                            ua = o.optString("ua"), referer = o.optString("referer")
                        )
                    }
                }
            }
            return out
        }

        fun toJson(channels: List<Channel>): String {
            val arr = JSONArray()
            channels.forEach {
                arr.put(
                    JSONObject().put("name", it.name).put("url", it.url)
                        .put("ua", it.ua).put("referer", it.referer)
                )
            }
            return arr.toString()
        }
    }

    data class Channel(
        val name: String,
        val url: String,
        val ua: String = "",
        val referer: String = ""
    )
}

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
private fun MultiViewScreen(channels: List<MultiViewActivity.Channel>, sourceName: String, onFinish: () -> Unit) {
    val ctx = LocalContext.current
    val max = Store.multiViewMax.coerceIn(2, 4)
    val slots = remember(channels, max) { channels.take(max) }
    var audioSlot by remember { mutableStateOf(0) }
    // 每路独立记录失败原因：原来某一路挂了永远黑屏，用户以为「画面就这么黑」
    var errors by remember { mutableStateOf<Map<Int, String>>(emptyMap()) }

    BackHandler { onFinish() }

    // 4 路播放器统一创建与释放
    val players = remember(slots) {
        slots.mapIndexed { idx, ch ->
            // 每路单独套一层 header：部分直播源要求频道自带的 UA / Referer，共用工厂会串台
            val http = OkHttpDataSource.Factory(Repo.net.client)
                .setUserAgent(ch.ua.ifBlank { Store.userAgent })
            val headers = buildMap {
                if (ch.referer.isNotBlank()) put("Referer", ch.referer)
            }
            if (headers.isNotEmpty()) http.setDefaultRequestProperties(headers)
            val ds = DefaultDataSource.Factory(ctx, http)
            ExoPlayer.Builder(ctx)
                .setMediaSourceFactory(androidx.media3.exoplayer.source.DefaultMediaSourceFactory(ds))
                // 多路同屏时不能让每路都去抢音频焦点，否则会互相暂停；出声由 audioSlot 的音量控制
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(C.USAGE_MEDIA)
                        .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                        .build(),
                    false
                )
                .build()
                .apply {
                    addListener(object : Player.Listener {
                        override fun onPlayerError(error: PlaybackException) {
                            errors = errors + (idx to (error.errorCodeName.ifBlank { tr("播放失败") }))
                        }
                        override fun onPlaybackStateChanged(playbackState: Int) {
                            if (playbackState == Player.STATE_READY) errors = errors - idx
                        }
                    })
                    setMediaItem(MediaItem.fromUri(ch.url))
                    repeatMode = ExoPlayer.REPEAT_MODE_ONE
                    prepare()
                    playWhenReady = true
                }
        }
    }
    DisposableEffect(players) { onDispose { players.forEach { it.release() } } }

    // 只有选中的一路出声
    DisposableEffect(players, audioSlot) {
        players.forEachIndexed { i, p -> p.volume = if (i == audioSlot) 1f else 0f }
        onDispose { }
    }

    // 补上系统栏 inset：之前顶部返回键会被状态栏/刘海盖住，底部画面被手势条压住
    Column(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Row(
            Modifier.fillMaxWidth().background(Surface1).padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            var backFocused by remember { mutableStateOf(false) }
            Box(
                Modifier
                    .size(36.dp)
                    .onFocusChanged { backFocused = it.isFocused }
                    .clip(RoundedCornerShape(9.dp))
                    .then(if (backFocused) Modifier.border(2.dp, Brand, RoundedCornerShape(9.dp)).background(BrandSoft) else Modifier)
                    .clickable { onFinish() },
                contentAlignment = Alignment.Center
            ) { Icon(Icons.AutoMirrored.Filled.ArrowBack, tr("返回"), tint = if (backFocused) Brand else TextMain) }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(tr("多画面 · %s", sourceName.ifBlank { tr("直播") }), color = TextMain, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Text(tr("%s 路同屏 · 点画面或下方「声音」切换 · 弱网可能卡顿", slots.size), color = TextSub, fontSize = 10.sp)
            }
        }

        // 遥控器也能切换声音：顶部一排可聚焦的声音按钮，触摸用户仍然可以点画面
        if (slots.size > 1) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(Surface1)
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(tr("声音"), color = TextSub, fontSize = 10.sp)
                slots.forEachIndexed { i, ch ->
                    AudioChip(
                        text = "%s. %s".format(i + 1, ch.name),
                        selected = i == audioSlot
                    ) { audioSlot = i }
                }
            }
        }

        if (slots.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(tr("没有可播放的频道"), color = TextSub, fontSize = 13.sp)
            }
        } else {
            // 奇数路用 2 列网格，补空格；用全局序号映射播放器，避免同名频道共用同一路
            val rows = slots.chunked(2)
            Column(Modifier.weight(1f).fillMaxWidth().padding(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                rows.forEachIndexed { rowIdx, row ->
                    Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        row.forEachIndexed { colIdx, ch ->
                            val idx = rowIdx * 2 + colIdx
                            Box(Modifier.weight(1f).fillMaxSize()) {
                                MultiViewTile(
                                    player = players[idx],
                                    channel = ch,
                                    audioOn = idx == audioSlot,
                                    error = errors[idx],
                                    onClick = { audioSlot = idx }
                                )
                            }
                        }
                        if (row.size == 1) Spacer(Modifier.weight(1f).fillMaxSize())
                    }
                }
            }
        }
    }
}

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
private fun MultiViewTile(
    player: ExoPlayer,
    channel: MultiViewActivity.Channel,
    audioOn: Boolean,
    error: String?,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(8.dp)
    Box(
        Modifier
            .fillMaxSize()
            .onFocusChanged { focused = it.isFocused }
            .clip(shape)
            .background(Surface1)
            .border(
                if (focused || audioOn) 2.dp else 1.dp,
                if (focused) Color.White else if (audioOn) Brand else Color.Transparent,
                shape
            )
    ) {
        AndroidView(
            factory = { c ->
                PlayerView(c).apply {
                    this.player = player
                    useController = false
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                }
            },
            modifier = Modifier.fillMaxSize()
        )
        // 透明点击层盖在 PlayerView 上：避免画面 View 吞掉点击，也让遥控器能把焦点落到画面上
        Box(Modifier.matchParentSize().clickable { onClick() })
        if (error != null) {
            Box(
                Modifier.fillMaxSize().background(Color(0xCC000000)),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(tr("这一路没播出来"), color = Color(0xFFFF8A80), fontSize = 12.sp)
                    Text(error, color = TextSub, fontSize = 10.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        Row(
            Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .background(Color(0x99000000))
                .padding(horizontal = 8.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                if (audioOn) "♪ " else "",
                color = Brand, fontSize = 12.sp
            )
            Text(
                channel.name,
                color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

/** 顶部声音切换按钮：带焦点态，遥控器左右移动能看到焦点、按 OK 切换 */
@Composable
private fun AudioChip(text: String, selected: Boolean, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(8.dp)
    Box(
        Modifier
            .onFocusChanged { focused = it.isFocused }
            .clip(shape)
            .background(if (selected) Brand else if (focused) BrandSoft else Surface1, shape)
            .border(if (focused) 2.dp else 1.dp, if (focused) Brand else if (selected) Brand else Line, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Text(
            (if (selected) "♪ " else "") + text,
            color = if (selected) Color.White else TextMain,
            fontSize = AppType.caption,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1, overflow = TextOverflow.Ellipsis
        )
    }
}
