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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.tvbox.os.data.AppConfig
import com.tvbox.os.data.HistoryItem
import com.tvbox.os.data.Site
import com.tvbox.os.data.Store
import com.tvbox.os.data.Vod
import com.tvbox.os.ui.MediaCard
import com.tvbox.os.ui.PosterCard
import com.tvbox.os.ui.SectionHeader
import com.tvbox.os.ui.TextButtonSmall
import com.tvbox.os.ui.theme.Accent
import com.tvbox.os.ui.theme.Brand
import com.tvbox.os.ui.theme.Line
import com.tvbox.os.ui.theme.Surface1
import com.tvbox.os.ui.theme.Surface2
import com.tvbox.os.ui.theme.TextMain
import com.tvbox.os.ui.theme.TextSub
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.tvbox.os.util.tr

@Composable
private fun StatPill(value: String, label: String) {
    Row(
        Modifier
            // 之前固定白色半透明，浅色主题下等于没有底色、数值看不清
            .background(Surface2, RoundedCornerShape(8.dp))
            .border(1.dp, Line, RoundedCornerShape(8.dp))
            .padding(horizontal = 9.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(value, color = TextMain, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.width(4.dp))
        Text(label, color = TextSub, fontSize = 10.sp)
    }
}

@Composable
private fun Hero(config: AppConfig, tv: Boolean, onOpenSearch: () -> Unit, onOpenSettings: () -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .height(if (tv) 200.dp else 184.dp)
            .clip(RoundedCornerShape(18.dp))
    ) {
        if (config.wallpaper.isNotBlank()) {
            AsyncImage(
                model = config.wallpaper,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
        } else {
            Box(
                Modifier.fillMaxSize().background(
                    Brush.linearGradient(listOf(Color(0xFF16233D), Color(0xFF0B1220), Color(0xFF07090D)))
                )
            )
        }
        Box(
            Modifier
                .size(240.dp)
                .align(Alignment.TopEnd)
                .background(
                    Brush.radialGradient(listOf(Brand.copy(alpha = 0.35f), Color.Transparent)),
                    RoundedCornerShape(50)
                )
        )
        Box(
            Modifier
                .size(200.dp)
                .align(Alignment.BottomStart)
                .background(
                    Brush.radialGradient(listOf(com.tvbox.os.ui.theme.Accent.copy(alpha = 0.18f), Color.Transparent)),
                    RoundedCornerShape(50)
                )
        )
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0x1A000000), Color(0xF0070A14)))))
        Column(
            Modifier
                .align(Alignment.BottomStart)
                .padding(horizontal = 18.dp, vertical = 15.dp)
                .fillMaxWidth()
        ) {
            Text("TVbox OS", color = TextMain, fontSize = 27.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(3.dp))
            Text(tr("自备源 · 一套代码 · 手机与电视"), color = TextSub, fontSize = 12.sp)
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                StatPill("${config.playableSites.size}", tr("站点"))
                Spacer(Modifier.width(7.dp))
                StatPill("${config.lives.size}", tr("直播"))
                Spacer(Modifier.width(7.dp))
                StatPill("${config.parses.count { it.usable }}", tr("解析"))
                Spacer(Modifier.weight(1f))
                TextButtonSmall(tr("搜索"), onOpenSearch)
                if (!tv) {
                    Spacer(Modifier.width(8.dp))
                    TextButtonSmall(tr("设置"), onOpenSettings)
                }
            }
        }
    }
}

@Composable
private fun QuickCard(
    title: String,
    subtitle: String,
    glyph: String,
    accent: Color,
    modifier: Modifier,
    onClick: () -> Unit
) {
    MediaCard(modifier, onClick = onClick) {
        Row(
            Modifier.fillMaxSize().padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier.size(40.dp).background(accent.copy(alpha = 0.16f), RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) { Text(glyph, color = accent, fontSize = 15.sp, fontWeight = FontWeight.Bold) }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, color = TextMain, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Text(subtitle, color = TextSub, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Text("›", color = TextSub, fontSize = 16.sp)
        }
    }
}

@Composable
fun HomeScreen(
    config: AppConfig,
    tv: Boolean,
    onOpenSite: (Site) -> Unit,
    onOpenLive: () -> Unit,
    onOpenFav: () -> Unit,
    onOpenDetail: (Vod) -> Unit,
    onOpenSearch: () -> Unit,
    onOpenSettings: () -> Unit,
    listState: LazyListState = rememberLazyListState()
) {
    var tick by remember { mutableStateOf(0) }
    val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, e ->
            if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME) tick += 1
        }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
    // 首页每次回到前台都读历史/收藏：放到 IO 线程，避免首帧卡在 JSON 解析上
    var history by remember { mutableStateOf<List<HistoryItem>>(emptyList()) }
    var favCount by remember { mutableStateOf(0) }
    LaunchedEffect(tick) {
        val snap = withContext(Dispatchers.IO) {
            Store.history() to Store.favorites().size
        }
        history = snap.first
        favCount = snap.second
    }
    val hidden = remember(tick) { Store.hiddenSites() }
    val pinned = remember(tick) { Store.pinnedSites() }
    val sites = remember(config, hidden, pinned) {
        config.playableSites
            .filter { it.key !in hidden }
            .sortedByDescending { it.key in pinned }
    }
    val failures = remember(tick) { Store.siteFailures() }
    val columns = if (tv) 4 else 2

    LazyColumn(
        Modifier.fillMaxSize().statusBarsPadding(),
        state = listState,
        contentPadding = PaddingValues(bottom = 20.dp)
    ) {
        item { Hero(config, tv, onOpenSearch, onOpenSettings) }

        item {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                QuickCard(
                    tr("电视直播"),
                    if (config.lives.isEmpty()) tr("还没有直播源") else tr("%s 个源 · m3u / txt", config.lives.size),
                    "TV", Brand, Modifier.weight(1f).height(72.dp), onOpenLive
                )
                QuickCard(
                    tr("我的收藏"),
                    tr("%s 部影片", favCount), "★",
                    Accent, Modifier.weight(1f).height(72.dp), onOpenFav
                )
            }
        }

        if (history.isNotEmpty() && Store.homeHistory) {
            item { SectionHeader(tr("继续观看"), tr("共 %s 条", history.size)) }
            item {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    itemsIndexed(history.take(20), key = { i, _ -> "h$i" }) { _, h ->
                        PosterCard(
                            vod = Vod(h.siteKey, h.vodId, h.name, h.pic, tr("第 %s 集", h.epIndex + 1)),
                            width = if (tv) 132.dp else 112.dp,
                            focusKey = "home:${h.vodId}",
                            onClick = { onOpenDetail(Vod(h.siteKey, h.vodId, h.name, h.pic, "")) }
                        )
                    }
                }
            }
        }

        if (Store.homeSites && sites.isNotEmpty()) {
            item { SectionHeader(tr("站点"), tr("共 %s 个", sites.size)) }
            itemsIndexed(sites.chunked(columns), key = { i, _ -> "row$i" }) { _, row ->
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 5.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    row.forEach { site ->
                        SiteCard(
                            site = site,
                            modifier = Modifier.weight(1f),
                            warning = failures[site.key] ?: 0,
                            onClick = { onOpenSite(site) }
                        )
                    }
                    repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }

        if (sites.isEmpty()) {
            // 公开接口里很常见「一整份都是 JS 爬虫站」的情况，必须说清楚是没站点还是不支持，
            // 否则用户会以为软件坏了
            item {
                Text(
                    if (config.unsupportedCount > 0) {
                        tr("当前配置没有可直接播放的站点：其中 %s 个是 JS/JAR 爬虫站，", config.unsupportedCount) +
                            tr("本版本不执行第三方脚本，建议导入含 CMS 接口（type 0/1）的配置")
                    } else {
                        tr("当前配置没有站点，去设置里换一个接口地址试试")
                    },
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
                    color = if (config.unsupportedCount > 0) com.tvbox.os.ui.theme.Warning else TextSub,
                    fontSize = 12.sp
                )
            }
        } else if (config.unsupportedCount > 0) {
            item {
                Text(
                    tr("另有 %s 个 JS/JAR 站点暂不支持，可在设置中查看说明", config.unsupportedCount),
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
                    color = TextSub, fontSize = 11.sp
                )
            }
        }
    }
}

@Composable
private fun SiteCard(site: Site, modifier: Modifier, warning: Int, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Box(
        modifier
            .height(70.dp)
            .onFocusChanged { focused = it.isFocused }
            .clip(RoundedCornerShape(14.dp))
            .background(if (focused) Surface2 else Surface1)
            .border(if (focused) 2.dp else 1.dp, if (focused) Brand else Line, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            Modifier.fillMaxSize().padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier.size(34.dp).background(
                    Brush.linearGradient(listOf(Brand.copy(alpha = 0.28f), com.tvbox.os.ui.theme.Accent.copy(alpha = 0.18f))),
                    RoundedCornerShape(10.dp)
                ),
                contentAlignment = Alignment.Center
            ) {
                Text(site.name.take(1), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    site.name,
                    color = TextMain, fontSize = 13.sp, fontWeight = FontWeight.Medium,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                Text(
                    buildString {
                        append(if (site.type == 1) tr("JSON 采集") else tr("XML 采集"))
                        if (warning > 0) append(tr(" · 请求失败 %s 次", warning))
                    },
                    color = if (warning > 0) com.tvbox.os.ui.theme.Warning else TextSub,
                    fontSize = 10.sp
                )
            }
        }
    }
}
