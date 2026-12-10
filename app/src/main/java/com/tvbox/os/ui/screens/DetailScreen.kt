package com.tvbox.os.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import coil.compose.AsyncImage
import com.tvbox.os.data.CmsApi
import com.tvbox.os.data.Episode
import com.tvbox.os.data.Site
import com.tvbox.os.data.Store
import com.tvbox.os.data.VodDetail
import com.tvbox.os.ui.EmptyBox
import com.tvbox.os.ui.LoadingBox
import com.tvbox.os.ui.Pill
import com.tvbox.os.ui.theme.Brand
import com.tvbox.os.ui.theme.Line
import com.tvbox.os.ui.theme.Surface1
import com.tvbox.os.ui.theme.Surface2
import com.tvbox.os.ui.theme.TextMain
import com.tvbox.os.ui.theme.TextSub

@Composable
private fun DetailHero(d: VodDetail, tv: Boolean, onBack: () -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(if (tv) 250.dp else 220.dp)
    ) {
        if (d.vod.pic.isNotBlank()) {
            AsyncImage(
                model = d.vod.pic,
                contentDescription = d.vod.name,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
        } else {
            Box(
                Modifier.fillMaxSize().background(
                    Brush.linearGradient(listOf(Color(0xFF1B2740), Color(0xFF0B0E15)))
                )
            )
        }
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(listOf(Color(0x99000000), Color(0x00000000), Color(0xFF07090D)))
            )
        )
        Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(listOf(Color(0x66000000), Color(0x00000000))))
        )
        // 海报背景铺到状态栏下面，返回键必须让开状态栏，否则被系统状态栏盖住点不到
        IconButton(onClick = onBack, modifier = Modifier.statusBarsPadding().padding(6.dp)) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回", tint = Color.White)
        }
        Row(
            Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            Box(
                Modifier
                    .width(if (tv) 108.dp else 88.dp)
                    .aspectRatio(2f / 3f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Surface2)
                    .border(1.dp, Color(0x22FFFFFF), RoundedCornerShape(12.dp))
            ) {
                if (d.vod.pic.isNotBlank()) {
                    AsyncImage(
                        model = d.vod.pic,
                        contentDescription = d.vod.name,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                }
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    d.vod.name,
                    color = Color.White,
                    fontSize = if (tv) 21.sp else 18.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(5.dp))
                val meta = listOf(d.vod.year, d.vod.area, d.vod.typeName)
                    .filter { it.isNotBlank() }.joinToString("  ·  ")
                if (meta.isNotBlank()) {
                    Text(meta, color = Color(0xCCFFFFFF), fontSize = 12.sp, maxLines = 1)
                }
                if (d.actor.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        d.actor,
                        color = Color(0x99FFFFFF), fontSize = 11.sp,
                        maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun ActionButton(
    text: String,
    primary: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier
            .onFocusChanged { focused = it.isFocused }
            .clip(shape)
            .background(if (primary) Brand else Surface1)
            .border(
                if (focused) 2.dp else 1.dp,
                if (primary) Color.White.copy(alpha = 0.15f) else if (focused) Brand else Line,
                shape
            )
            .clickable(onClick = onClick)
            .padding(vertical = 11.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = if (primary) Color.White else TextMain, fontSize = 13.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun EpisodeCell(ep: Episode, selected: Boolean, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(8.dp)
    Box(
        Modifier
            .fillMaxWidth()
            .onFocusChanged { focused = it.isFocused }
            .clip(shape)
            .background(if (selected) Brand.copy(alpha = 0.22f) else if (focused) Surface2 else Surface1)
            .border(
                if (selected) 1.dp else if (focused) 2.dp else 1.dp,
                if (selected) Brand else if (focused) Brand else Line,
                shape
            )
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            ep.name,
            color = if (selected) Brand else TextMain,
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun DetailScreen(
    site: Site?,
    vodId: String,
    tv: Boolean,
    onBack: () -> Unit,
    onPlay: (String, String, Int, Int) -> Unit
) {
    var detail by remember { mutableStateOf<VodDetail?>(null) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var lineIndex by remember { mutableStateOf(0) }
    var expanded by remember { mutableStateOf(false) }
    var groupTick by remember { mutableStateOf(0) }
    var favorite by remember { mutableStateOf(false) }
    var continueEp by remember { mutableStateOf(-1) }
    var reversed by remember { mutableStateOf(false) }
    var epPage by remember { mutableStateOf(0) }

    LaunchedEffect(site?.key, vodId) {
        if (site == null) {
            error = "站点不存在"
            loading = false
            return@LaunchedEffect
        }
        loading = true
        val local = withContext(Dispatchers.IO) { Store.history() }
        runCatching { CmsApi.detail(site, vodId) }
            .onSuccess {
                detail = it
                epPage = 0
                if (it == null) {
                    error = "详情加载失败"
                    lineIndex = 0
                    continueEp = -1
                } else {
                    // 续播要沿用上次的线路，不能固定第一条线路
                    val playable = it.lines
                        .map { line -> line.copy(episodes = line.episodes.filter { e -> e.url.isNotBlank() }) }
                        .filter { line -> line.episodes.isNotEmpty() }
                    val last = local.firstOrNull { h -> h.siteKey == site.key && h.vodId == vodId }
                    lineIndex = if (playable.isEmpty()) 0
                    else (last?.lineIndex ?: 0).coerceIn(0, playable.size - 1)
                    continueEp = last?.epIndex?.takeIf { ep ->
                        playable.getOrNull(lineIndex)?.episodes?.indices?.contains(ep) == true
                    } ?: -1
                }
                favorite = Store.isFavorite(site.key, vodId)
            }
            .onFailure { error = it.message ?: "详情加载失败" }
        loading = false
    }

    when {
        loading -> Box(Modifier.fillMaxSize()) { LoadingBox() }
        detail == null -> Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().padding(6.dp)) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回", tint = TextMain)
                }
            }
            EmptyBox(error ?: "没有取到详情")
        }
        else -> {
            val d = detail!!
            val playLines = d.lines
                .map { line -> line.copy(episodes = line.episodes.filter { it.url.isNotBlank() }) }
                .filter { it.episodes.isNotEmpty() }
            val eps = playLines.getOrNull(lineIndex)?.episodes.orEmpty()
            val ordered = if (reversed) eps.reversed() else eps
            val perRow = if (tv) 9 else 5
            val pageSize = perRow * 6
            val pageCount = if (ordered.isEmpty()) 1 else (ordered.size + pageSize - 1) / pageSize
            val pageItems = ordered.drop(epPage * pageSize).take(pageSize)
            val canContinue = continueEp in 0 until eps.size

            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 26.dp)) {
                item { DetailHero(d, tv, onBack) }

                item {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        ActionButton(
                            if (canContinue) "▶  继续第 ${continueEp + 1} 集" else "▶  立即播放",
                            true, Modifier.weight(1f)
                        ) {
                            if (playLines.isNotEmpty()) {
                                val ep = if (canContinue) continueEp else 0
                                site?.let { onPlay(it.key, d.vod.id, lineIndex, ep) }
                            }
                        }
                        ActionButton(
                            if (favorite) "★ 已收藏" else "☆ 收藏",
                            false, Modifier.width(if (tv) 130.dp else 108.dp)
                        ) { favorite = Store.toggleFavorite(d.vod) }
                    }
                }

                if (favorite && site != null) {
                    item {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("追剧分组", color = TextSub, fontSize = 11.sp)
                            val current = remember(groupTick) { Store.favGroup(site.key, d.vod.id) }
                            listOf("在追", "看完", "弃剧").forEach { g ->
                                Pill(g, current == g) {
                                    Store.setFavGroup(site.key, d.vod.id, if (current == g) "" else g)
                                    groupTick += 1
                                }
                            }
                        }
                    }
                }

                if (d.content.isNotBlank()) {
                    item {
                        Column(Modifier.padding(horizontal = 18.dp)) {
                            Text(
                                d.content.replace("\r", "").trim(),
                                color = TextSub,
                                fontSize = 12.sp,
                                lineHeight = 19.sp,
                                maxLines = if (expanded) 60 else 3,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                if (expanded) "收起" else "展开全部",
                                color = Brand,
                                fontSize = 11.sp,
                                modifier = Modifier
                                    .padding(top = 6.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable { expanded = !expanded }
                                    .padding(vertical = 2.dp)
                            )
                        }
                    }
                }

                if (playLines.isNotEmpty()) {
                    item {
                        Row(
                            Modifier.fillMaxWidth().padding(start = 18.dp, end = 16.dp, top = 16.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("选集", color = TextMain, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            Text(
                                "  共 ${eps.size} 集",
                                color = TextSub, fontSize = 11.sp
                            )
                            Spacer(Modifier.weight(1f))
                            Text(
                                if (reversed) "倒序" else "正序",
                                color = TextSub, fontSize = 11.sp,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable { reversed = !reversed; epPage = 0 }
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }

                    item {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            itemsIndexed(playLines, key = { i, line -> "$i:${line.name}" }) { idx, line ->
                                Pill("${line.name}（${line.episodes.size}）", lineIndex == idx) {
                                    lineIndex = idx
                                    epPage = 0
                                }
                            }
                        }
                    }

                    itemsIndexed(pageItems.chunked(perRow), key = { i, _ -> "$epPage:$i" }) { rowIdx, row ->
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            row.forEachIndexed { col, ep ->
                                val absIndex = epPage * pageSize + rowIdx * perRow + col
                                val realIndex = if (reversed) eps.size - 1 - absIndex else absIndex
                                Box(Modifier.weight(1f)) {
                                    EpisodeCell(ep, realIndex == continueEp) {
                                        if (realIndex in eps.indices) site?.let { onPlay(it.key, d.vod.id, lineIndex, realIndex) }
                                    }
                                }
                            }
                            repeat(perRow - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }

                    if (pageCount > 1) {
                        item {
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Pill("上一页", false) { if (epPage > 0) epPage-- }
                                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                                    Text(
                                        "${epPage + 1} / $pageCount",
                                        color = TextSub, fontSize = 11.sp
                                    )
                                }
                                Pill("下一页", false) { if (epPage < pageCount - 1) epPage++ }
                            }
                        }
                    }
                } else {
                    item { EmptyBox("这个视频没有播放地址（可能是 JS 爬虫站点）") }
                }
            }
        }
    }
}
