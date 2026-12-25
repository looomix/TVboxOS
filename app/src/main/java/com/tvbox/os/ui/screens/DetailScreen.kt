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
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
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
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.TextUnit
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import kotlinx.coroutines.launch
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.widget.Toast
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import coil.compose.AsyncImage
import com.tvbox.os.data.CmsApi
import com.tvbox.os.data.Downloads
import com.tvbox.os.data.Episode
import com.tvbox.os.data.PlayLine
import com.tvbox.os.data.Site
import com.tvbox.os.data.Store
import com.tvbox.os.data.Tmdb
import com.tvbox.os.data.VodDetail
import com.tvbox.os.ui.EmptyBox
import com.tvbox.os.ui.LoadingBox
import com.tvbox.os.ui.Pill
import com.tvbox.os.ui.theme.AppType
import com.tvbox.os.ui.theme.Brand
import com.tvbox.os.ui.theme.Line
import com.tvbox.os.ui.theme.Palette
import com.tvbox.os.ui.theme.Radius
import com.tvbox.os.ui.theme.Surface1
import com.tvbox.os.ui.theme.Surface2
import com.tvbox.os.ui.theme.TextMain
import com.tvbox.os.ui.theme.TextSub
import com.tvbox.os.ui.theme.softShadow
import com.tvbox.os.util.tr

/** 单次「缓存本片」最多入队的集数，防止上千集的长剧一次堆爆下载队列 */
private const val CACHE_BATCH = 30

@Composable
private fun DetailHero(d: VodDetail, tv: Boolean, onBack: () -> Unit) {
    // 底部圆角 + 浅色主题下改用品牌深蓝收尾：不再出现一条生硬的黑边压在浅色页面上
    val heroShape = RoundedCornerShape(bottomStart = Radius.xl, bottomEnd = Radius.xl)
    val scrimEnd = if (Palette.dark) Color(0xFF0B0E15) else Color(0xFF141C2E)
    Box(
        Modifier
            .fillMaxWidth()
            .height(if (tv) 250.dp else 226.dp)
            .clip(heroShape)
            .background(scrimEnd)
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
                Brush.verticalGradient(listOf(Color(0x99000000), Color(0x22000000), scrimEnd))
            )
        )
        Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(listOf(Color(0x66000000), Color(0x00000000))))
        )
        // 海报背景铺到状态栏下面，返回键必须让开状态栏，否则被系统状态栏盖住点不到
        IconButton(onClick = onBack, modifier = Modifier.statusBarsPadding().padding(6.dp)) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = tr("返回"), tint = Color.White)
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
                    fontSize = if (tv) 22.sp else 20.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(5.dp))
                val meta = listOf(d.vod.year, d.vod.area, d.vod.typeName)
                    .filter { it.isNotBlank() }.joinToString("  ·  ")
                if (meta.isNotBlank()) {
                    Text(meta, color = Color(0xD9FFFFFF), fontSize = AppType.sub, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (d.actor.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        d.actor,
                        color = Color(0xB3FFFFFF), fontSize = AppType.caption,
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
    icon: ImageVector? = null,
    iconTint: Color? = null,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(Radius.sm)
    Row(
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
            .padding(horizontal = 10.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            Icon(
                icon, contentDescription = null,
                tint = iconTint ?: if (primary) Color.White else TextMain,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(6.dp))
        }
        Text(
            text,
            color = if (primary) Color.White else TextMain,
            fontSize = AppType.body, fontWeight = FontWeight.SemiBold,
            maxLines = 1, overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun EpisodeCell(ep: Episode, selected: Boolean, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(Radius.sm)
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
            .padding(vertical = 11.dp, horizontal = 2.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            ep.name,
            color = if (selected) Brand else TextMain,
            fontSize = AppType.sub,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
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
    var tmdb by remember { mutableStateOf<Tmdb.Meta?>(null) }
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    // 从播放器返回时刷新「继续第 N 集」和收藏状态：详情页一直活在播放器下面，
    // 首屏那次 LaunchedEffect 不会重跑，不刷新的话按钮文案和高亮会停在旧集数。
    DisposableEffect(lifecycleOwner, site?.key, vodId) {
        val obs = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && site != null) {
                scope.launch {
                    val h = withContext(Dispatchers.IO) { Store.history() }
                        .firstOrNull { it.siteKey == site.key && it.vodId == vodId }
                    favorite = Store.isFavorite(site.key, vodId)
                    val d = detail ?: return@launch
                    val playable = d.lines
                        .map { line -> line.copy(episodes = line.episodes.filter { e -> e.url.isNotBlank() }) }
                        .filter { line -> line.episodes.isNotEmpty() }
                    val ep = h?.epIndex ?: -1
                    if (h != null) {
                        // 播放页里可能换过线路：以历史记录里的线路为准，否则「继续第 N 集」会停留在旧线路/旧集数上
                        val hitLine = h.lineIndex.takeIf { it in playable.indices }
                        if (hitLine != null && playable[hitLine].episodes.indices.contains(ep)) {
                            if (hitLine != lineIndex) {
                                lineIndex = hitLine
                                epPage = 0
                            }
                            continueEp = ep
                        } else {
                            continueEp = -1
                        }
                    }
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
    }

    LaunchedEffect(site?.key, vodId) {
        if (site == null) {
            error = tr("站点不存在")
            loading = false
            return@LaunchedEffect
        }
        error = null
        loading = true
        val local = withContext(Dispatchers.IO) { Store.history() }
        runCatching { CmsApi.detail(site, vodId) }
            .onSuccess {
                detail = it
                epPage = 0
                if (it == null) {
                    error = tr("详情加载失败")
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
            .onFailure {
                // 加载失败要清掉上一次的详情，否则切到新影片失败时仍显示旧影片内容，误导用户
                detail = null
                lineIndex = 0
                continueEp = -1
                error = it.message ?: tr("详情加载失败")
            }
        loading = false
    }

    // 把当前线路的集数加入离线下载队列（#13）
    // 一部长剧可能有上千集，一次性全入队会瞬间堆出上千个任务、把存储和列表都拖垮，
    // 因此单次最多入队 CAP 集，并明确告知用户实际加入了几集，避免「点了没反应」的误解。
    val ctx = LocalContext.current
    fun cacheLine(name: String, line: PlayLine?, li: Int) {
        if (line == null || site == null) return
        val all = line.episodes.filter { it.url.isNotBlank() }
        if (all.isEmpty()) {
            Toast.makeText(ctx, tr("这条线路没有可缓存的集数"), Toast.LENGTH_SHORT).show()
            return
        }
        val picked = all.take(CACHE_BATCH)
        val items = picked.map { ep ->
            Downloads.Task(
                // 任务 ID 必须带线路：同一集在不同线路上是不同源，否则第二条线路的下载会被判重复
                id = Downloads.taskId(site.key, vodId, li, ep.name),
                title = name,
                epName = ep.name,
                rawUrl = ep.url,
                fileName = Downloads.fileNameFor(name, ep.name, ep.url)
            )
        }
        Downloads.enqueue(items)
        val msg = if (all.size > picked.size) {
            tr("已加入前 %s 集（本线路共 %s 集），可在下载页查看进度", picked.size, all.size)
        } else {
            tr("已加入 %s 集到下载队列", picked.size)
        }
        Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()
    }

    // TMDB 元数据：先读缓存秒开，再后台联网刷新；失败静默，不影响详情主体
    LaunchedEffect(site?.key, vodId, detail?.vod?.name) {
        val d = detail ?: return@LaunchedEffect
        val key = "${site?.key}|$vodId"
        val cached = withContext(Dispatchers.IO) { Tmdb.cached(key) }
        if (cached != null) tmdb = cached
        if (Tmdb.configured() && Store.tmdbEnabled && cached?.isFresh != true) {
            val fresh = Tmdb.lookup(d.vod.name, d.vod.year, key)
            if (fresh != null && fresh.hasValue) tmdb = fresh
        }
    }

    when {
        loading -> Box(Modifier.fillMaxSize()) { LoadingBox() }
        detail == null -> Column(Modifier.fillMaxSize().statusBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(6.dp)) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = tr("返回"), tint = TextMain)
                }
            }
            EmptyBox(error ?: tr("没有取到详情"))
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

                if (tmdb != null && tmdb!!.hasValue) {
                    item { TmdbCard(tmdb!!, tv) }
                }

                item {
                    // 主按钮独占一行，收藏/缓存并排各占一半：长译文和大字号下也不会把按钮文字挤断
                    Column(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        ActionButton(
                            if (canContinue) tr("继续第 %s 集", continueEp + 1) else tr("立即播放"),
                            true, Modifier.fillMaxWidth(), icon = Icons.Filled.PlayArrow
                        ) {
                            if (playLines.isNotEmpty()) {
                                val ep = if (canContinue) continueEp else 0
                                site?.let { onPlay(it.key, d.vod.id, lineIndex, ep) }
                            }
                        }
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            ActionButton(
                                if (favorite) tr("已收藏") else tr("收藏"),
                                false, Modifier.weight(1f),
                                icon = Icons.Filled.Star,
                                iconTint = if (favorite) Brand else TextSub
                            ) { favorite = Store.toggleFavorite(d.vod) }
                            ActionButton(
                                tr("缓存本片"),
                                false, Modifier.weight(1f)
                            ) { cacheLine(d.vod.name, playLines.getOrNull(lineIndex), lineIndex) }
                        }
                    }
                }

                if (favorite && site != null) {
                    item {
                        FlowRow(
                            Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(tr("追剧分组"), color = TextSub, fontSize = AppType.sub, modifier = Modifier.padding(top = 8.dp))
                            val current = remember(groupTick) { Store.favGroup(site.key, d.vod.id) }
                            listOf("在追", "看完", "弃剧").forEach { g ->
                                Pill(tr(g), current == g) {
                                    Store.setFavGroup(site.key, d.vod.id, if (current == g) "" else g)
                                    groupTick += 1
                                }
                            }
                        }
                    }
                    item {
                        FlowRow(
                            Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 2.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(tr("更新日"), color = TextSub, fontSize = AppType.sub, modifier = Modifier.padding(top = 8.dp))
                            val curDay = remember(groupTick) {
                                Store.followDays()["${site.key}|${d.vod.id}"]?.toIntOrNull() ?: 0
                            }
                            val days = listOf("不限", "周一", "周二", "周三", "周四", "周五", "周六", "周日")
                            days.forEachIndexed { idx, label ->
                                Pill(tr(label), curDay == idx) {
                                    if (idx == 0) Store.clearFollowDay(site.key, d.vod.id)
                                    else Store.setFollowDay(site.key, d.vod.id, idx)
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
                                fontSize = AppType.body,
                                lineHeight = 20.sp,
                                maxLines = if (expanded) 60 else 3,
                                overflow = TextOverflow.Ellipsis
                            )
                            DetailTextAction(
                                if (expanded) tr("收起") else tr("展开全部"),
                                modifier = Modifier.padding(top = 6.dp)
                            ) { expanded = !expanded }
                        }
                    }
                }

                if (playLines.isNotEmpty()) {
                    item {
                        Row(
                            Modifier.fillMaxWidth().padding(start = 18.dp, end = 16.dp, top = 16.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(tr("选集"), color = TextMain, fontSize = AppType.section, fontWeight = FontWeight.SemiBold)
                            Text(
                                tr("  共 %s 集", eps.size),
                                color = TextSub, fontSize = AppType.sub
                            )
                            Spacer(Modifier.weight(1f))
                            DetailTextAction(
                                if (reversed) tr("倒序") else tr("正序"),
                                color = TextSub
                            ) { reversed = !reversed; epPage = 0 }
                        }
                    }

                    item {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            itemsIndexed(playLines, key = { i, line -> "$i:${line.name}" }) { idx, line ->
                                val recentFail = site != null && Store.lineFailedRecently(site.key, d.vod.id, idx)
                                val label = "${line.name}（${line.episodes.size}）" + if (recentFail) tr(" · 上次失败") else ""
                                Pill(label, lineIndex == idx) {
                                    lineIndex = idx
                                    // 换线路后集数编号可能变化，「继续第 N 集」必须失效，否则会跳错集
                                    continueEp = -1
                                    epPage = 0
                                }
                            }
                        }
                    }

                    itemsIndexed(pageItems.chunked(perRow), key = { i, row -> "$epPage:$i:${row.firstOrNull()?.name.orEmpty()}" }) { rowIdx, row ->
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
                                Pill(tr("上一页"), false, enabled = epPage > 0) { if (epPage > 0) epPage-- }
                                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                                    Text(
                                        "${epPage + 1} / $pageCount",
                                        color = TextSub, fontSize = AppType.sub
                                    )
                                }
                                Pill(tr("下一页"), false, enabled = epPage < pageCount - 1) { if (epPage < pageCount - 1) epPage++ }
                            }
                        }
                    }
                } else {
                    item { EmptyBox(tr("这个视频没有播放地址（可能是 JS 爬虫站点）")) }
                }
            }
        }
    }
}

/** TMDB 元数据卡：海报 + 评分 + 类型 + 简介。只读展示，TMDB 不可用时不出现。 */
@Composable
private fun TmdbCard(m: Tmdb.Meta, tv: Boolean) {
    val tmdbShape = RoundedCornerShape(Radius.md)
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .softShadow(tmdbShape, 4.dp)
            .clip(tmdbShape)
            .background(Surface1)
            .border(1.dp, Line, tmdbShape)
            .padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (m.poster.isNotBlank()) {
            AsyncImage(
                model = m.poster,
                contentDescription = tr("TMDB 海报"),
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .width(if (tv) 92.dp else 76.dp)
                    .height(if (tv) 138.dp else 114.dp)
                    .clip(RoundedCornerShape(8.dp))
            )
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    tr("TMDB 资料"),
                    color = Brand,
                    fontSize = AppType.caption,
                    fontWeight = FontWeight.SemiBold
                )
                if (m.rating > 0) {
                    Text("★ ${m.ratingText}", color = Color(0xFFFFC107), fontSize = AppType.sub)
                }
                if (m.year.isNotBlank()) {
                    Text(m.year, color = TextSub, fontSize = AppType.caption)
                }
            }
            Text(
                m.title.ifBlank { m.originalTitle },
                color = TextMain,
                fontSize = AppType.section,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (m.genres.isNotEmpty()) {
                Text(
                    m.genres.take(4).joinToString(" · "),
                    color = TextSub,
                    fontSize = AppType.caption,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            val overview = m.overview.replace("\r", "").trim()
            if (overview.isNotBlank()) {
                Text(
                    overview,
                    color = TextSub,
                    fontSize = AppType.caption,
                    lineHeight = 17.sp,
                    maxLines = if (tv) 4 else 3,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/** 详情页的行内文字操作（展开/收起、正序/倒序）：带焦点底色和描边，TV 遥控器能看清焦点 */
@Composable
private fun DetailTextAction(
    text: String,
    color: Color = Brand,
    fontSize: TextUnit = AppType.sub,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(6.dp)
    Text(
        text,
        color = if (focused) Brand else color,
        fontSize = fontSize,
        fontWeight = FontWeight.Medium,
        modifier = modifier
            .onFocusChanged { focused = it.isFocused }
            .clip(shape)
            .background(if (focused) Surface2 else Color.Transparent, shape)
            .border(if (focused) 1.5.dp else 0.dp, if (focused) Brand else Color.Transparent, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp)
    )
}
