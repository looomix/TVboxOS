package com.tvbox.os.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.statusBarsPadding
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed as gridItemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.tvbox.os.data.AppConfig
import com.tvbox.os.data.ConfigRepo
import com.tvbox.os.data.Epg
import com.tvbox.os.data.LiveApi
import com.tvbox.os.data.LiveChannel
import com.tvbox.os.data.LiveSource
import com.tvbox.os.data.Repo
import com.tvbox.os.data.Store
import com.tvbox.os.ui.EmptyBox
import com.tvbox.os.ui.LoadingBox
import com.tvbox.os.ui.PageTitle
import com.tvbox.os.ui.Pill
import com.tvbox.os.ui.ScreenMemory
import com.tvbox.os.ui.TextButtonSmall
import com.tvbox.os.ui.theme.Accent
import com.tvbox.os.ui.theme.AppType
import com.tvbox.os.ui.theme.Brand
import com.tvbox.os.ui.theme.Danger
import com.tvbox.os.ui.theme.Line
import com.tvbox.os.ui.theme.Surface1
import com.tvbox.os.ui.theme.Surface2
import com.tvbox.os.ui.theme.TextMain
import com.tvbox.os.ui.theme.TextSub
import com.tvbox.os.ui.theme.Radius
import com.tvbox.os.ui.theme.softShadow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import com.tvbox.os.util.tr

private const val MEASURE_CONCURRENCY = 32
private const val MEASURE_TIMEOUT_MS = 3000

private val Warn = com.tvbox.os.ui.theme.Warning

@Composable
fun LiveScreen(config: AppConfig, tv: Boolean, onSettings: () -> Unit) {
    val ctx = LocalContext.current
    val sources = remember(config) { ConfigRepo.liveSourcesFromConfig(config) }
    // 切到别的 tab 再回来时直接恢复上次解析出的频道/筛选/测速结果/滚动位置，不再重新联网解析
    val mem = remember { ScreenMemory.live }
    val initSource = mem.selectedSource.coerceIn(0, (sources.size - 1).coerceAtLeast(0))
    val restorable = sources.getOrNull(initSource)?.url == mem.loadedUrl && mem.channels.isNotEmpty()
    var selectedSource by remember(config) { mutableStateOf(initSource) }
    var channels by remember(config) { mutableStateOf(if (restorable) mem.channels else emptyList<LiveChannel>()) }
    var loading by remember { mutableStateOf(!restorable) }
    var error by remember { mutableStateOf<String?>(null) }
    var filter by remember { mutableStateOf(if (restorable) mem.filter else "全部") }
    var latency by remember { mutableStateOf(if (restorable) mem.latency else emptyMap<String, Long>()) }
    var testing by remember { mutableStateOf(false) }
    var testProgress by remember { mutableStateOf(0 to 0) }
    var testJob by remember { mutableStateOf<Job?>(null) }
    var onlyOk by remember { mutableStateOf(if (restorable) mem.onlyOk else false) }
    var sortByLatency by remember { mutableStateOf(if (restorable) mem.sortByLatency else false) }
    var favVersion by remember { mutableStateOf(0) }
    var guideOpen by remember { mutableStateOf(false) }
    var epgReady by remember { mutableStateOf(Epg.isLoaded) }
    // 已经确认「拉不到/没有频道」的源地址：源标签上标出来，别让坏源看起来和好源一样
    var failedSources by remember(config) { mutableStateOf(if (restorable) mem.failedSources else emptySet<String>()) }
    val gridState = rememberLazyGridState(mem.scrollIndex, mem.scrollOffset)

    LaunchedEffect(gridState) {
        snapshotFlow { gridState.firstVisibleItemIndex to gridState.firstVisibleItemScrollOffset }
            .collect { (i, o) -> mem.scrollIndex = i; mem.scrollOffset = o }
    }
    DisposableEffect(Unit) {
        onDispose {
            mem.selectedSource = selectedSource
            mem.channels = channels
            mem.filter = filter
            mem.onlyOk = onlyOk
            mem.sortByLatency = sortByLatency
            mem.latency = latency
            mem.failedSources = failedSources
        }
    }
    // 当前节目靠时间判断，不刷新的话「正在播」会一直停在打开页面那一刻
    var nowTick by remember { mutableStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            kotlinx.coroutines.delay(60_000L)
            nowTick++
        }
    }
    val scope = rememberCoroutineScope()

    val source: LiveSource? = sources.getOrNull(selectedSource)

    LaunchedEffect(source?.url) {
        val s = source ?: run { loading = false; return@LaunchedEffect }
        // 同一份源刚从内存恢复：不重新联网，也不重置筛选/测速结果
        if (mem.loadedUrl == s.url && channels.isNotEmpty()) {
            loading = false
            return@LaunchedEffect
        }
        loading = true
        error = null
        filter = "全部"
        onlyOk = false
        sortByLatency = false
        latency = emptyMap()
        channels = runCatching { LiveApi.load(s) }.getOrElse {
            // 底层异常原文（Failed to connect to …）对用户没有意义，翻译成人话
            error = com.tvbox.os.util.friendlyError(it, tr("直播源加载失败"))
            emptyList()
        }
        if (channels.isEmpty() && error == null) error = tr("这个源没解析出频道")
        failedSources = if (channels.isEmpty()) failedSources + s.url else failedSources - s.url
        mem.loadedUrl = if (channels.isEmpty()) "" else s.url
        mem.channels = channels
        loading = false
        val epg = Store.epgUrl
        if (epg.isNotBlank()) {
            // 自动刷新：仅在开启且上次拉取超过 12 小时（或未拉取）时重新联网，否则用缓存
            val stale = System.currentTimeMillis() - Store.epgFetchedAt > 12 * 3600_000L
            val force = Store.epgAutoRefresh && stale
            val ok = runCatching { Epg.load(epg, force) }.getOrDefault(false)
            if (ok) epgReady = true
        }
    }

    // 直播页与节目单共用的播放入口
    val play: (LiveChannel) -> Unit = { ch ->
        // 测速已知失败的源先试同频道备用地址，避免点开就等超时
        val knownBad = (latency[ch.url] ?: 0L) < 0L
        val target = if (knownBad && Store.liveAutoSwitch) {
            LiveApi.fallbackUrls(ch.name, ch.url).firstOrNull() ?: ch.url
        } else ch.url
        if (knownBad && target == ch.url) {
            android.widget.Toast.makeText(ctx, tr("这个源上次测速失败，仍尝试打开"), android.widget.Toast.LENGTH_SHORT).show()
        }
        com.tvbox.os.util.PlayerLaunch.live(
            ctx, source?.url.orEmpty(), target, ch.name,
            channelUa = ch.ua, channelReferer = ch.referer
        )
    }

    val favorites = remember(favVersion) { Store.liveFavorites() }
    val groups = remember(channels) {
        listOf("全部", "★ 收藏") + channels.map { it.group.ifBlank { "未分组" } }.distinct()
    }
    val shown = when (filter) {
        "全部" -> channels
        "★ 收藏" -> favorites
        else -> channels.filter { it.group.ifBlank { "未分组" } == filter }
    }.let { list ->
        // 「仅看可用」只过滤测速失败（负数），未测速的频道不该凭空消失
        if (onlyOk) list.filter { (latency[it.url] ?: 0L) >= 0L }
        else list
    }
        .let { list ->
            if (sortByLatency && latency.isNotEmpty()) list.sortedBy { latency[it.url] ?: Long.MAX_VALUE }
            else list
        }

    if (guideOpen) {
        EpgGuide(shown, epgReady, onClose = { guideOpen = false }, onPick = { ch ->
            guideOpen = false
            play(ch)
        })
        return
    }

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        PageTitle(
            tr("电视直播"),
            tr("共 %s 个频道 · %s 个源", channels.size, sources.size) +
                (if (failedSources.isNotEmpty()) tr(" · %s 个源没频道", failedSources.size) else "") +
                if (epgReady) tr(" · 已加载节目单") else ""
        )
        // 操作按钮单独一行、可横向滚动：手机上 4 个按钮挤在标题右侧会溢出/压缩标题
        Row(
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            TextButtonSmall(tr("节目单")) { guideOpen = true }
            TextButtonSmall(
                if (testing) tr("取消测速 %s/%s", testProgress.first, testProgress.second) else tr("测速")
            ) {
                if (testing) { testJob?.cancel(); return@TextButtonSmall }
                val target = channels.take(200)
                if (target.isEmpty()) return@TextButtonSmall
                val total = target.size
                val done = java.util.concurrent.atomic.AtomicInteger(0)
                testProgress = 0 to total
                testing = true
                // 200 个频道并发探测，用信号量压住并发数；原来的分批串行要等到 30 秒以上
                testJob = scope.launch {
                    try {
                        val pairs = withContext(Dispatchers.IO) {
                            val sem = Semaphore(MEASURE_CONCURRENCY)
                            coroutineScope {
                                target.map { ch ->
                                    async {
                                        val r = sem.withPermit { ch.url to Repo.net.probe(ch.url, MEASURE_TIMEOUT_MS) }
                                        testProgress = done.incrementAndGet() to total
                                        r
                                    }
                                }.awaitAll()
                            }
                        }
                        latency = latency + pairs.toMap()
                        // 超过 200 个频道时明确告诉用户只测了前 200 个，而不是静默截断
                        if (channels.size > total) {
                            android.widget.Toast.makeText(
                                ctx, tr("已测前 %s 个频道（共 %s 个）", total, channels.size),
                                android.widget.Toast.LENGTH_SHORT
                            ).show()
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } finally {
                        testing = false
                    }
                }
            }
            TextButtonSmall(tr("多画面")) {
                // 把当前筛选后的频道交给多画面页，最多 4 路（#20）
                val picked = shown.take(Store.multiViewMax.coerceIn(2, 4))
                if (picked.size < 2) {
                    android.widget.Toast.makeText(ctx, tr("至少要有 2 个频道才能多画面"), android.widget.Toast.LENGTH_SHORT).show()
                } else {
                    com.tvbox.os.util.PlayerLaunch.multiview(
                        ctx,
                        MultiViewActivity.toJson(picked.map {
                            MultiViewActivity.Channel(it.name, it.url, it.ua, it.referer)
                        }),
                        sources.getOrNull(selectedSource)?.name.orEmpty()
                    )
                }
            }
            TextButtonSmall(tr("设置"), onSettings)
        }

        if (sources.size > 1) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(sources.indices.toList(), key = { "src:${sources[it].url}" }) { i ->
                    val broken = sources[i].url in failedSources
                    Pill(sources[i].name + if (broken) tr(" · 无频道") else "", selectedSource == i) { selectedSource = i }
                }
            }
        }

        if (channels.isNotEmpty()) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                itemsIndexed(groups, key = { _, g -> "g:$g" }) { _, g -> Pill(groupLabel(g), filter == g) { filter = g } }
                if (latency.isNotEmpty()) {
                    item { Pill(tr("仅看可用"), onlyOk) { onlyOk = !onlyOk } }
                    item { Pill(tr("按延迟排序"), sortByLatency) { sortByLatency = !sortByLatency } }
                }
            }
        }

        Box(Modifier.weight(1f).fillMaxWidth()) {
            when {
                loading -> LoadingBox(tr("正在解析直播源…"))
                sources.isEmpty() -> EmptyBox(
                    tr("还没有直播源"), tr("去设置里填 m3u / txt 地址，或换一个带直播的接口"),
                    action = tr("设置"), onAction = onSettings, icon = Icons.Filled.PlayArrow
                )
                channels.isEmpty() -> EmptyBox(error ?: tr("没有频道"), icon = Icons.Filled.PlayArrow)
                shown.isEmpty() -> EmptyBox(
                    tr("没有符合筛选的频道"), tr("试试切换分组或关闭「仅看可用」"),
                    action = tr("重置筛选"), onAction = {
                        filter = "全部"; onlyOk = false; sortByLatency = false
                    }
                )
                else -> LazyVerticalGrid(
                    columns = GridCells.Fixed(if (tv) 4 else 2),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    state = gridState,
                    modifier = Modifier.fillMaxSize()
                ) {
                    gridItemsIndexed(shown, key = { _, ch -> "ch:${ch.url}" }) { _, ch ->
                        ChannelCard(
                            ch = ch,
                            tv = tv,
                            tick = nowTick,
                            isFav = favorites.any { it.url == ch.url },
                            latencyMs = latency[ch.url],
                            onPlay = { play(ch) },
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
    tv: Boolean,
    tick: Int,
    isFav: Boolean,
    latencyMs: Long?,
    onPlay: () -> Unit,
    onToggleFav: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val now = remember(ch.name, ch.tvgId, tick) { Epg.now(ch) }
    val dotColor = when {
        latencyMs == null -> TextSub.copy(alpha = 0.4f)
        latencyMs < 0 -> Danger
        latencyMs < 400 -> Accent
        latencyMs < 1200 -> Warn
        else -> Danger
    }
    val shape = RoundedCornerShape(Radius.md)
    Box(
        Modifier
            .height(68.dp)
            .onFocusChanged { focused = it.isFocused }
            .softShadow(shape, 4.dp)
            .clip(shape)
            .background(if (focused) Surface2 else Surface1)
            .border(if (focused) 2.dp else 1.dp, if (focused) Brand else Line, shape)
            .combinedClickable(onClick = onPlay, onLongClick = onToggleFav)
            .padding(start = 10.dp, end = 4.dp)
    ) {
        Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(40.dp).clip(RoundedCornerShape(Radius.sm)).background(Surface2),
                contentAlignment = Alignment.Center
            ) {
                if (ch.logo.isNotBlank()) {
                    AsyncImage(
                        model = ch.logo, contentDescription = ch.name,
                        modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Fit
                    )
                } else {
                    Text(ch.name.take(1), color = Brand, fontSize = AppType.section, fontWeight = FontWeight.Bold)
                }
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    ch.name,
                    color = TextMain, fontSize = AppType.section, fontWeight = FontWeight.SemiBold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(1.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (latencyMs != null) {
                        Box(Modifier.size(5.dp).background(dotColor, RoundedCornerShape(50)))
                        Spacer(Modifier.width(4.dp))
                        if (latencyMs > 0) {
                            Text("${latencyMs}ms · ", color = TextSub, fontSize = 10.sp, maxLines = 1)
                        }
                    }
                    Text(
                        when {
                            now.isNotBlank() -> now
                            ch.group.isNotBlank() -> ch.group
                            else -> if (tv) tr("按 OK 播放 · 长按收藏") else tr("点按播放")
                        },
                        color = TextSub, fontSize = AppType.caption, maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                }
            }
            // 收藏星标直接可点（保留长按整卡收藏），触摸区放大到 36dp 更好按
            // TV 端星标只做展示、不参与焦点：否则每个频道多一个焦点停靠点，按 OK 会变成收藏而不是播放；
            // 遥控器收藏走整卡长按（onToggleFav）。
            Box(
                Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(50))
                    .then(if (tv) Modifier else Modifier.clickable(onClick = onToggleFav)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Filled.Star, contentDescription = tr("收藏"),
                    tint = if (isFav) Brand else TextSub.copy(alpha = 0.55f),
                    modifier = Modifier.size(19.dp)
                )
            }
        }
    }
}

/** 分组标签：内置分组按当前语言显示，站点自带分组名原样展示；筛选值仍存中文 key，切语言不失效 */
private fun groupLabel(g: String): String = when (g) {
    "全部", "★ 收藏", "未分组" -> tr(g)
    else -> g
}
