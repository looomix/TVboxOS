package com.tvbox.os.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.grid.itemsIndexed as gridItems
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.tvbox.os.data.CmsApi
import com.tvbox.os.data.Site
import com.tvbox.os.data.Vod
import com.tvbox.os.ui.EmptyBox
import com.tvbox.os.ui.Pill
import com.tvbox.os.ui.PosterCard
import com.tvbox.os.ui.PosterGridSkeleton
import com.tvbox.os.ui.ScreenMemory
import com.tvbox.os.ui.TopBar
import com.tvbox.os.ui.theme.AppType
import com.tvbox.os.ui.theme.Line
import com.tvbox.os.ui.theme.Radius
import com.tvbox.os.ui.theme.Surface1
import com.tvbox.os.ui.theme.Surface2
import com.tvbox.os.ui.theme.TextMain
import com.tvbox.os.ui.theme.TextSub
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import com.tvbox.os.util.tr

@Composable
fun BrowseScreen(
    site: Site?,
    tv: Boolean,
    onBack: () -> Unit,
    onOpenDetail: (Vod) -> Unit
) {
    if (site == null) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            TopBar(tr("站点不存在"), onBack)
            EmptyBox(
                tr("这个站点已被接口移除，返回重新选择"),
                icon = Icons.Filled.Warning
            )
        }
        return
    }

    // 进详情再返回时从 ScreenMemory 恢复分类 / 页码 / 已加载列表 / 滚动位置，不重新请求
    val mem = remember(site.key) { ScreenMemory.browse(site.key) }
    var categories by remember { mutableStateOf(mem.categories) }
    var selected by remember { mutableStateOf(mem.selectedId to mem.selectedName) }
    var list by remember { mutableStateOf(mem.list) }
    var page by remember { mutableStateOf(mem.page) }
    var pageCount by remember { mutableStateOf(mem.pageCount) }
    var loading by remember { mutableStateOf(!mem.loaded) }
    var more by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var moreError by remember { mutableStateOf<String?>(null) }
    var moreFocused by remember { mutableStateOf(false) }
    val gridState = rememberLazyGridState(mem.scrollIndex, mem.scrollOffset)
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    // 请求序号 + 可取消 Job：快速切分类时旧请求即使后返回也丢弃，避免结果串台
    val seqRef = remember(site.key) { intArrayOf(0) }
    val jobRef = remember(site.key) { arrayOfNulls<Job>(1) }

    // 滚动位置持续记到内存里（离开页面时组合被销毁，只有内存里的值还在）
    LaunchedEffect(gridState) {
        snapshotFlow { gridState.firstVisibleItemIndex to gridState.firstVisibleItemScrollOffset }
            .collect { (i, o) -> mem.scrollIndex = i; mem.scrollOffset = o }
    }
    // 离开页面（进详情）时保存当前列表状态；加载失败/空列表不保存，返回后重新加载
    DisposableEffect(site.key) {
        onDispose {
            if (!loading && error == null && list.isNotEmpty()) {
                mem.loaded = true
                mem.categories = categories
                mem.selectedId = selected.first
                mem.selectedName = selected.second
                mem.list = list
                mem.page = page
                mem.pageCount = pageCount
            } else {
                mem.loaded = false
            }
        }
    }

    fun loadFirst(typeId: String, force: Boolean = false) {
        jobRef[0]?.cancel()
        val seq = ++seqRef[0]
        loading = true
        error = null
        moreError = null
        more = false
        jobRef[0] = scope.launch {
            try {
                if (force) {
                    runCatching { CmsApi.categories(site, force = true) }
                        .onSuccess { if (seq == seqRef[0]) categories = it }
                }
                val result = CmsApi.list(site, typeId, 1, force = force)
                if (seq != seqRef[0]) return@launch
                list = result.items
                page = 1
                pageCount = result.pageCount.coerceAtLeast(1)
                if (result.items.isEmpty()) error = tr("这个分类下没有内容")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (seq == seqRef[0]) error = e.message ?: tr("站点请求失败")
            } finally {
                if (seq == seqRef[0]) loading = false
            }
        }
    }

    LaunchedEffect(site.key) {
        // 从内存恢复过的页面不再重新请求
        if (mem.loaded && list.isNotEmpty()) return@LaunchedEffect
        // 首次进入：分类失败不阻塞列表，列表失败再看缓存兜底
        runCatching { CmsApi.categories(site) }.onSuccess { categories = it }
        // 上次加载失败后重回本页时 selected 还是上次选的分类，按它加载，避免高亮分类和列表内容对不上
        loadFirst(selected.first)
    }

    fun switchType(id: String, name: String) {
        if (selected.first == id && !loading && error == null) return
        selected = id to name
        list = emptyList()
        loadFirst(id)
    }

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        TopBar(site.name, onBack) {
            Text(
                // 之前只显示已加载条数，容易被当成站点总片量
                if (page >= pageCount) tr("共 %s 部", list.size)
                else tr("已加载 %s 部 · %s/%s 页", list.size, page, pageCount),
                color = TextSub,
                fontSize = AppType.sub,
                modifier = Modifier.padding(end = 12.dp)
            )
        }

        if (categories.isNotEmpty()) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item(key = "cat:all") {
                    Pill(tr("全部"), selected.first.isEmpty()) { switchType("", "") }
                }
                itemsIndexed(categories, key = { _, c -> "cat:${c.first}|${c.second}" }) { _, (id, name) ->
                    Pill(name, selected.first == id) { switchType(id, name) }
                }
            }
        }

        Box(Modifier.weight(1f).fillMaxWidth()) {
            when {
                loading -> PosterGridSkeleton(columns = if (tv) 6 else 3, rows = 3, modifier = Modifier.padding(top = 10.dp))
                list.isEmpty() -> EmptyBox(
                    text = error ?: tr("没有内容，换个分类试试"),
                    hint = if (error != null) tr("站点临时不可用时可重试，长期失效请换站点") else "",
                    action = if (error != null) tr("重试") else "",
                    onAction = if (error != null) ({ loadFirst(selected.first, force = true) }) else null,
                    icon = if (error != null) Icons.Filled.Warning else null
                )
                else -> LazyVerticalGrid(
                    columns = GridCells.Fixed(if (tv) 6 else 3),
                    contentPadding = PaddingValues(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    state = gridState,
                    modifier = Modifier.fillMaxSize()
                ) {
                    gridItems(list, key = { _, vod -> "v:${vod.siteKey}|${vod.id}" }) { _, vod ->
                        PosterCard(vod, focusKey = "browse:${site.key}:${vod.id}") { onOpenDetail(vod) }
                    }
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Row(
                            Modifier.fillMaxWidth().padding(top = 8.dp),
                            horizontalArrangement = Arrangement.Center
                        ) {
                            val canMore = page < pageCount
                            val activeSeq = seqRef[0]
                            Box(
                                Modifier
                                    .alpha(if (canMore || more) 1f else 0.55f)
                                    .onFocusChanged { moreFocused = it.isFocused && canMore }
                                    .background(if (moreFocused) Surface2 else Surface1, RoundedCornerShape(Radius.sm))
                                    .border(
                                        if (moreFocused) 2.dp else 1.dp,
                                        if (moreFocused) com.tvbox.os.ui.theme.Brand else Line,
                                        RoundedCornerShape(Radius.sm)
                                    )
                                    .clickable(enabled = canMore && !more) {
                                        val nextPage = page + 1
                                        val typeId = selected.first
                                        more = true
                                        scope.launch {
                                            try {
                                                val result = CmsApi.list(site, typeId, nextPage)
                                                if (activeSeq != seqRef[0]) return@launch
                                                list = (list + result.items).distinctBy { v -> v.id + v.name }
                                                page = nextPage
                                                pageCount = result.pageCount.coerceAtLeast(1)
                                                moreError = null
                                            } catch (e: CancellationException) {
                                                throw e
                                            } catch (e: Exception) {
                                                if (activeSeq != seqRef[0]) return@launch
                                                // 之前静默失败，用户只会觉得按钮没反应
                                                moreError = e.message ?: tr("加载失败")
                                                android.widget.Toast.makeText(
                                                    ctx, tr("加载更多失败：%s", e.message ?: tr("网络错误")),
                                                    android.widget.Toast.LENGTH_SHORT
                                                ).show()
                                            } finally {
                                                if (activeSeq == seqRef[0]) more = false
                                            }
                                        }
                                    }
                                    .padding(horizontal = 22.dp, vertical = 11.dp)
                            ) {
                                Text(
                                    when {
                                        more -> tr("加载中…")
                                        moreError != null -> tr("加载失败，点这里重试")
                                        canMore -> tr("加载更多（%s / %s）", page, pageCount)
                                        else -> tr("已经到底了 · 共 %s 页", pageCount)
                                    },
                                    color = TextMain, fontSize = AppType.body, fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}