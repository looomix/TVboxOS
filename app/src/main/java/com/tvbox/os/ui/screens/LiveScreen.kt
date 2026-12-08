package com.tvbox.os.ui.screens

import android.content.Intent
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tvbox.os.data.AppConfig
import com.tvbox.os.data.ConfigRepo
import com.tvbox.os.data.Epg
import com.tvbox.os.data.LiveApi
import com.tvbox.os.data.LiveChannel
import com.tvbox.os.data.LiveSource
import com.tvbox.os.data.Store
import com.tvbox.os.ui.EmptyBox
import com.tvbox.os.ui.LoadingBox
import com.tvbox.os.ui.Pill
import com.tvbox.os.ui.TextButtonSmall
import com.tvbox.os.ui.theme.Brand
import com.tvbox.os.ui.theme.Line
import com.tvbox.os.ui.theme.Surface1
import com.tvbox.os.ui.theme.Surface2
import com.tvbox.os.ui.theme.TextMain
import com.tvbox.os.ui.theme.TextSub
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun LiveScreen(config: AppConfig, tv: Boolean, onSettings: () -> Unit) {
    val ctx = LocalContext.current
    val sources = remember(config) { ConfigRepo.liveSourcesFromConfig(config) }
    var selectedSource by remember(config) { mutableStateOf(0) }
    var channels by remember(config) { mutableStateOf<List<LiveChannel>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var filter by remember { mutableStateOf("全部") }
    var latency by remember { mutableStateOf<Map<String, Long>>(emptyMap()) }
    var testing by remember { mutableStateOf(false) }
    var favVersion by remember { mutableStateOf(0) }
    val scope = rememberCoroutineScope()

    val source: LiveSource? = sources.getOrNull(selectedSource)

    LaunchedEffect(source?.url) {
        val s = source ?: run {
            loading = false
            return@LaunchedEffect
        }
        loading = true
        error = null
        channels = runCatching { LiveApi.load(s) }.getOrElse {
            error = it.message
            emptyList()
        }
        if (channels.isEmpty() && error == null) error = "这个源没解析出频道"
        loading = false
        // 有 EPG 就顺手拉一次
        val epg = Store.epgUrl
        if (epg.isNotBlank()) runCatching { Epg.load(epg) }
    }

    val favorites = remember(favVersion) { Store.liveFavorites() }
    val groups = remember(channels) { listOf("全部", "★ 收藏") + channels.map { it.group.ifBlank { "未分组" } }.distinct() }
    val shown = when (filter) {
        "全部" -> channels
        "★ 收藏" -> favorites
        else -> channels.filter { it.group.ifBlank { "未分组" } == filter }
    }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 16.dp, top = 20.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text("电视直播", color = TextMain, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                Text(
                    "共 ${channels.size} 个频道 · ${sources.size} 个源" + if (Epg.isLoaded) " · 已加载节目单" else "",
                    color = TextSub, fontSize = 12.sp
                )
            }
            TextButtonSmall(if (testing) "测速中…" else "测速") {
                if (testing) return@TextButtonSmall
                testing = true
                scope.launch {
                    withContext(Dispatchers.IO) {
                        channels.take(400).chunked(10).forEach { chunk ->
                            val pairs = chunk.map { ch -> async { ch.url to com.tvbox.os.data.Repo.net.probe(ch.url) } }.awaitAll()
                            latency = latency + pairs.toMap()
                        }
                        Unit
                    }
                    testing = false
                }
            }
            Spacer(Modifier.width(8.dp))
            TextButtonSmall("设置", onSettings)
        }

        if (sources.size > 1) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(sources.indices.toList(), key = { sources[it].url }) { i ->
                    Pill(sources[i].name, selectedSource == i) { selectedSource = i }
                }
            }
        }

        if (channels.isNotEmpty()) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(groups, key = { it }) { g ->
                    Pill(g, filter == g) { filter = g }
                }
            }
        }

        Box(Modifier.weight(1f).fillMaxWidth()) {
            when {
                loading -> LoadingBox("正在解析直播源…")
                sources.isEmpty() -> EmptyBox("还没有直播源。去设置里填 m3u / txt 地址，或换一个带直播的接口")
                channels.isEmpty() -> EmptyBox(error ?: "没有频道")
                else -> LazyVerticalGrid(
                    columns = GridCells.Fixed(if (tv) 4 else 2),
                    contentPadding = PaddingValues(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    gridItems(shown, key = { it.url + it.name }) { ch ->
                        ChannelCard(
                            ch = ch,
                            isFav = favorites.any { it.url == ch.url },
                            latencyMs = latency[ch.url],
                            onPlay = {
                                ctx.startActivity(Intent(ctx, PlayerActivity::class.java).apply {
                                    putExtra("mode", "live")
                                    putExtra("sourceUrl", source?.url.orEmpty())
                                    putExtra("channelUrl", ch.url)
                                    putExtra("title", ch.name)
                                })
                            },
                            onToggleFav = {
                                Store.toggleLiveFavorite(ch)
                                favVersion += 1
                            }
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ChannelCard(
    ch: LiveChannel,
    isFav: Boolean,
    latencyMs: Long?,
    onPlay: () -> Unit,
    onToggleFav: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val now = remember(ch.name, ch.tvgId) { Epg.now(ch) }
    Box(
        Modifier
            .background(if (focused) Surface2 else Surface1, RoundedCornerShape(10.dp))
            .border(if (focused) 2.dp else 1.dp, if (focused) Brand else Line, RoundedCornerShape(10.dp))
            .onFocusChanged { focused = it.isFocused }
            .combinedClickable(onClick = onPlay, onLongClick = onToggleFav)
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    ch.name,
                    color = TextMain,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (isFav) Text("★", color = Brand, fontSize = 13.sp)
            }
            val desc = when {
                now.isNotBlank() -> "正在播：$now"
                ch.group.isNotBlank() -> ch.group
                else -> "长按收藏"
            }
            Text(desc, color = TextSub, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                val dotColor = when {
                    latencyMs == null -> TextSub
                    latencyMs < 0 -> Color(0xFFE05B5B)
                    latencyMs < 400 -> Color(0xFF57C3A7)
                    latencyMs < 1200 -> Color(0xFFE0B24A)
                    else -> Color(0xFFE05B5B)
                }
                Box(Modifier.width(6.dp).height(6.dp).background(dotColor, RoundedCornerShape(3.dp)))
                Spacer(Modifier.width(6.dp))
                Text(
                    when {
                        latencyMs == null -> "未测速"
                        latencyMs < 0 -> "不可用"
                        else -> "${latencyMs}ms"
                    },
                    color = TextSub, fontSize = 10.sp
                )
            }
        }
    }
}
