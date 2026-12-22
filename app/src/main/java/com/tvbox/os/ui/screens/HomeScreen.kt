package com.tvbox.os.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.tvbox.os.data.AppConfig
import com.tvbox.os.data.ConfigRepo
import com.tvbox.os.data.HistoryItem
import com.tvbox.os.data.Site
import com.tvbox.os.data.Store
import com.tvbox.os.data.Vod
import com.tvbox.os.ui.BrandMark
import com.tvbox.os.ui.MediaCard
import com.tvbox.os.ui.PosterCard
import com.tvbox.os.ui.SectionHeader
import com.tvbox.os.ui.theme.Accent
import com.tvbox.os.ui.theme.AppType
import com.tvbox.os.ui.theme.HeroShape
import com.tvbox.os.ui.theme.Radius
import com.tvbox.os.ui.theme.Space
import com.tvbox.os.ui.theme.Brand
import com.tvbox.os.ui.theme.BrandSoft
import com.tvbox.os.ui.theme.Line
import com.tvbox.os.ui.theme.Palette
import com.tvbox.os.ui.theme.Surface1
import com.tvbox.os.ui.theme.Surface2
import com.tvbox.os.ui.theme.TextMain
import com.tvbox.os.ui.theme.TextSub
import com.tvbox.os.ui.theme.softShadow
import com.tvbox.os.util.Crash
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
        Text(value, color = TextMain, fontSize = AppType.body, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.width(5.dp))
        Text(label, color = TextSub, fontSize = AppType.caption)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Hero(config: AppConfig, tv: Boolean, onOpenSearch: () -> Unit, onOpenSettings: () -> Unit) {
    // 连续崩溃后的安全模式：本次启动不加载在线壁纸，其他功能不受影响
    val hasWallpaper = config.wallpaper.isNotBlank() && !Crash.safeMode
    // 有壁纸或深色主题时才用白色文字/深色遮罩；浅色主题无壁纸时用随主题变化的浅色卡片，避免出现大黑块
    val onDark = hasWallpaper || Palette.dark
    val shape = HeroShape
    // 背景直接画在最外层卡片上（而不是内部 fillMaxSize 子节点），圆角裁切后整张卡片颜色连续，
    // 不会再出现浅色主题下内层发灰/发白的方块边界；装饰光晕放进 matchParentSize 容器，也不参与卡片高度测量。
    val bgBrush: Brush? = when {
        hasWallpaper -> null
        Palette.dark -> Brush.linearGradient(listOf(Color(0xFF16233D), Color(0xFF0B1220), Color(0xFF07090D)))
        else -> Brush.linearGradient(listOf(Surface1, Surface2, Surface1))
    }
    Box(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = Space.lg, vertical = 10.dp)
            .heightIn(min = if (tv) 206.dp else 198.dp)
            .softShadow(shape, 8.dp)
            .clip(shape)
            .then(if (bgBrush != null) Modifier.background(bgBrush) else Modifier)
            .border(1.dp, if (onDark) Color.White.copy(alpha = 0.08f) else Line, shape)
    ) {
        if (hasWallpaper) {
            AsyncImage(
                model = config.wallpaper,
                contentDescription = null,
                modifier = Modifier.matchParentSize(),
                contentScale = ContentScale.Crop
            )
        }
        Box(Modifier.matchParentSize()) {
            Box(
                Modifier
                    .size(240.dp)
                    .align(Alignment.TopEnd)
                    .background(
                        Brush.radialGradient(listOf(Brand.copy(alpha = if (Palette.dark) 0.35f else 0.22f), Color.Transparent)),
                        CircleShape
                    )
            )
            Box(
                Modifier
                    .size(200.dp)
                    .align(Alignment.BottomStart)
                    .background(
                        Brush.radialGradient(listOf(Accent.copy(alpha = if (Palette.dark) 0.18f else 0.16f), Color.Transparent)),
                        CircleShape
                    )
            )
            if (onDark) {
                Box(Modifier.matchParentSize().background(Brush.verticalGradient(listOf(Color(0x1A000000), Color(0xF0070A14)))))
            }
        }
        // 居中英雄区：品牌名 + 标语 + 数据胶囊 + 操作按钮
        Column(
            Modifier
                .align(Alignment.Center)
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                "TVbox OS",
                style = TextStyle(
                    brush = Brush.horizontalGradient(
                        listOf(if (onDark) Color(0xFFF8FAFF) else TextMain, Brand)
                    ),
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold
                ),
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(5.dp))
            Text(
                tr("自备源 · 一套代码 · 手机与电视"),
                color = if (onDark) Color(0xFFC3CDE0) else TextSub,
                fontSize = 13.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(14.dp))
            // FlowRow：德语/俄语等长译文 + 系统大字号时自动换行，不挤出卡片边缘
            FlowRow(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                StatPill("${config.playableSites.size}", tr("站点"))
                StatPill("${ConfigRepo.liveSourcesFromConfig(config).size}", tr("直播"))
                StatPill("${config.parses.count { it.usable }}", tr("解析"))
            }
            Spacer(Modifier.height(14.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                HeroButton(tr("搜索"), primary = true, onClick = onOpenSearch)
                if (!tv) HeroButton(tr("设置"), primary = false, onClick = onOpenSettings)
            }
        }
    }
}

/** 首页英雄区/空态卡片使用的胶囊按钮：主按钮品牌填充，次按钮主题表面色 */
@Composable
private fun HeroButton(text: String, primary: Boolean, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(12.dp)
    Box(
        Modifier
            .height(40.dp)
            .onFocusChanged { focused = it.isFocused }
            .clip(shape)
            .background(if (primary) Brand else Surface2)
            .border(if (focused) 2.dp else 1.dp, if (focused) Brand else Line, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 24.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text,
            color = if (primary) Color.White else TextMain,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun QuickCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    modifier: Modifier,
    onClick: () -> Unit
) {
    MediaCard(modifier, onClick = onClick) {
        Row(
            Modifier.fillMaxSize().padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier.size(34.dp).background(accent.copy(alpha = 0.16f), RoundedCornerShape(Radius.sm)),
                contentAlignment = Alignment.Center
            ) { Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(19.dp)) }
            Spacer(Modifier.width(7.dp))
            Column(Modifier.weight(1f)) {
                // 两列卡片较窄：德语/俄语等长标题允许折成两行完整显示，不再被截成 “My favor…”
                Text(title, color = TextMain, fontSize = 14.sp, lineHeight = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(2.dp))
                Text(subtitle, color = TextSub, fontSize = AppType.caption, lineHeight = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null, tint = TextSub, modifier = Modifier.size(16.dp)
            )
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
    val liveCount = remember(config, tick) { ConfigRepo.liveSourcesFromConfig(config).size }

    LazyColumn(
        Modifier.fillMaxSize().statusBarsPadding(),
        state = listState,
        contentPadding = PaddingValues(bottom = 20.dp)
    ) {
        item { Hero(config, tv, onOpenSearch, onOpenSettings) }

        item {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                QuickCard(
                    tr("电视直播"),
                    if (liveCount == 0) tr("还没有直播源") else tr("%s 个源 · m3u / txt", liveCount),
                    Icons.Filled.PlayArrow, Brand, Modifier.weight(1f).height(84.dp), onOpenLive
                )
                QuickCard(
                    tr("我的收藏"),
                    tr("%s 部影片", favCount), Icons.Filled.Star,
                    Accent, Modifier.weight(1f).height(84.dp), onOpenFav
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
                    itemsIndexed(history.take(20), key = { _, h -> "h:${h.siteKey}|${h.vodId}" }) { _, h ->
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
            itemsIndexed(sites.chunked(columns), key = { _, row -> "row:${row.firstOrNull()?.key.orEmpty()}" }) { _, row ->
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
            // 否则用户会以为软件坏了。居中空态卡片 + 直达设置按钮
            item {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                        .softShadow(RoundedCornerShape(Radius.lg))
                        .background(Surface1, RoundedCornerShape(Radius.lg))
                        .border(1.dp, Line, RoundedCornerShape(Radius.lg))
                        .padding(horizontal = 20.dp, vertical = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        Modifier.size(54.dp).background(BrandSoft, RoundedCornerShape(16.dp)),
                        contentAlignment = Alignment.Center
                    ) { BrandMark(34.dp) }
                    Spacer(Modifier.height(12.dp))
                    Text(
                        if (config.unsupportedCount > 0) {
                            tr("当前配置没有可直接播放的站点：其中 %s 个是 JS/JAR 爬虫站，", config.unsupportedCount) +
                                tr("本版本不执行第三方脚本，建议导入含 CMS 接口（type 0/1）的配置")
                        } else if (Store.configUrl.isBlank()) {
                            tr("还没有配置接口地址")
                        } else {
                            tr("当前配置没有站点，去设置里换一个接口地址试试")
                        },
                        color = if (config.unsupportedCount > 0) com.tvbox.os.ui.theme.Warning else TextSub,
                        fontSize = AppType.body,
                        lineHeight = 20.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(16.dp))
                    HeroButton(tr("设置"), primary = true, onClick = onOpenSettings)
                }
            }
        } else if (config.unsupportedCount > 0) {
            item {
                Text(
                    tr("另有 %s 个 JS/JAR 站点暂不支持，可在设置中查看说明", config.unsupportedCount),
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
                    color = TextSub, fontSize = AppType.sub
                )
            }
        }
    }
}

@Composable
private fun SiteCard(site: Site, modifier: Modifier, warning: Int, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(Radius.md)
    Box(
        modifier
            .height(74.dp)
            .onFocusChanged { focused = it.isFocused }
            .softShadow(shape)
            .clip(shape)
            .background(if (focused) Surface2 else Surface1)
            .border(if (focused) 2.dp else 1.dp, if (focused) Brand else Line, shape)
            .clickable(onClick = onClick)
    ) {
        Row(
            Modifier.fillMaxSize().padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier.size(36.dp).background(
                    Brush.linearGradient(listOf(Brand.copy(alpha = 0.22f), Accent.copy(alpha = 0.18f))),
                    RoundedCornerShape(Radius.sm)
                ),
                contentAlignment = Alignment.Center
            ) {
                Text(site.name.take(1), color = Brand, fontSize = AppType.section, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    site.name,
                    color = TextMain, fontSize = AppType.section, fontWeight = FontWeight.Medium,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                Text(
                    buildString {
                        append(if (site.type == 1) tr("JSON 采集") else tr("XML 采集"))
                        if (warning > 0) append(tr(" · 请求失败 %s 次", warning))
                    },
                    color = if (warning > 0) com.tvbox.os.ui.theme.Warning else TextSub,
                    fontSize = AppType.caption, maxLines = 1, overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
