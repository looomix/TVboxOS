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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.grid.itemsIndexed as gridItems
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.snapshotFlow
import android.widget.Toast
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tvbox.os.data.CmsApi
import com.tvbox.os.data.SearchMerge
import com.tvbox.os.data.Site
import com.tvbox.os.data.Store
import com.tvbox.os.data.Vod
import com.tvbox.os.ui.EmptyBox
import com.tvbox.os.ui.Pill
import com.tvbox.os.ui.PosterCard
import com.tvbox.os.ui.PosterGridSkeleton
import com.tvbox.os.ui.ScreenMemory
import com.tvbox.os.ui.theme.Danger
import com.tvbox.os.ui.theme.Surface1
import com.tvbox.os.ui.TopBar
import com.tvbox.os.ui.theme.AppType
import com.tvbox.os.ui.theme.Brand
import com.tvbox.os.ui.theme.Line
import com.tvbox.os.ui.theme.Surface1
import com.tvbox.os.ui.theme.TextMain
import com.tvbox.os.ui.theme.TextSub
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import com.tvbox.os.util.tr

/** 并发搜索上限：再多站点并发会把站点封 IP，也救不回结果质量 */
private const val MAX_SEARCH_SITES = 32

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SearchScreen(
    sites: List<Site>,
    tv: Boolean,
    initialKeyword: String = "",
    onBack: () -> Unit,
    onOpenDetail: (Vod) -> Unit
) {
    val ctx = LocalContext.current
    // 从详情返回时从 ScreenMemory 恢复关键词 / 结果 / 筛选 / 滚动，不再对全部站点重搜一遍
    val mem = remember { ScreenMemory.search(initialKeyword) }
    var keyword by remember { mutableStateOf(mem.keyword.ifBlank { initialKeyword }) }
    var results by remember { mutableStateOf(mem.results) }
    var resultKeyword by remember { mutableStateOf(mem.resultKeyword) }
    var searching by remember { mutableStateOf(false) }
    var searched by remember { mutableStateOf(mem.searched) }
    var cancelled by remember { mutableStateOf(mem.cancelled) }
    var history by remember { mutableStateOf<List<String>>(emptyList()) }
    var strict by remember { mutableStateOf(mem.strict) }
    var failedCount by remember { mutableStateOf(mem.failedCount) }
    var searchedCount by remember { mutableStateOf(mem.searchedCount) }
    var autoRan by remember { mutableStateOf(mem.autoRan) }
    var searchBtnFocused by remember { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }
    val gridState = rememberLazyGridState(mem.scrollIndex, mem.scrollOffset)

    val scope = rememberCoroutineScope()
    // 每次搜索领一个序号：重新搜索/切换严格匹配时取消旧任务，旧结果返回也不会覆盖新结果
    val seqRef = remember { intArrayOf(0) }
    val jobRef = remember { arrayOfNulls<Job>(1) }

    LaunchedEffect(Unit) {
        history = withContext(Dispatchers.IO) { Store.searchHistory() }
    }

    LaunchedEffect(gridState) {
        snapshotFlow { gridState.firstVisibleItemIndex to gridState.firstVisibleItemScrollOffset }
            .collect { (i, o) -> mem.scrollIndex = i; mem.scrollOffset = o }
    }

    DisposableEffect(initialKeyword) {
        onDispose {
            mem.keyword = keyword
            mem.results = results
            mem.resultKeyword = resultKeyword
            mem.searched = searched
            mem.strict = strict
            mem.failedCount = failedCount
            mem.searchedCount = searchedCount
            mem.cancelled = cancelled
            mem.autoRan = autoRan
        }
    }

    fun cancelSearch() {
        jobRef[0]?.cancel()
        jobRef[0] = null
        seqRef[0]++
        searching = false
        cancelled = true
    }

    fun doSearch() {
        val kw = keyword.trim()
        if (kw.isBlank()) {
            Toast.makeText(ctx, tr("先输入片名再搜索"), Toast.LENGTH_SHORT).show()
            return
        }
        Store.addSearch(kw)
        history = Store.searchHistory()
        val pool = sites.take(MAX_SEARCH_SITES)
        searchedCount = pool.size
        val strictNow = strict
        jobRef[0]?.cancel()
        val seq = ++seqRef[0]
        searching = true
        searched = true
        cancelled = false
        failedCount = 0
        // 关键词变了才清空旧结果；同词重搜保留旧结果直到新结果返回，避免整页闪成骨架屏
        if (resultKeyword != kw) results = emptyList()
        jobRef[0] = scope.launch {
            try {
                val hits = withContext(Dispatchers.IO) {
                    coroutineScope {
                        val sem = Semaphore(12)
                        pool.map { site ->
                            async {
                                val vods = sem.withPermit {
                                    runCatching {
                                        withTimeoutOrNull(12_000L) { CmsApi.search(site, kw) }
                                    }.getOrNull()
                                }
                                // null = 异常/超时，不再当成「这个站点没结果」
                                if (vods == null) null else site.name to vods
                            }
                        }.awaitAll()
                    }
                }
                if (seq != seqRef[0]) return@launch
                failedCount = hits.count { it == null }
                results = SearchMerge.merge(
                    hits.filterNotNull().flatMap { (name, vods) -> vods.map { SearchMerge.Hit(name, it) } },
                    kw, 300, strict = strictNow
                )
                resultKeyword = kw
            } catch (e: CancellationException) {
                throw e
            } finally {
                if (seq == seqRef[0]) searching = false
            }
        }
    }

    LaunchedEffect(initialKeyword) {
        // 首次进来自动搜一次；从详情返回时 autoRan 已经为 true，不会重复请求几十个站点
        if (!autoRan && initialKeyword.isNotBlank() && keyword == initialKeyword) {
            autoRan = true
            doSearch()
        }
    }

    Column(Modifier.fillMaxSize().statusBarsPadding().imePadding()) {
        TopBar(tr("搜索"), onBack)
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = keyword,
                onValueChange = { keyword = it },
                modifier = Modifier.weight(1f),
                singleLine = true,
                shape = RoundedCornerShape(26.dp),
                leadingIcon = {
                    Icon(Icons.Filled.Search, contentDescription = null, tint = TextSub, modifier = Modifier.width(20.dp))
                },
                trailingIcon = {
                    if (keyword.isNotEmpty()) {
                        IconButton(onClick = { keyword = "" }) {
                            Icon(Icons.Filled.Close, contentDescription = tr("清除"), tint = TextSub)
                        }
                    }
                },
                placeholder = { Text(tr("输入片名，多个站点同时搜"), color = TextSub, fontSize = AppType.sub) },
                textStyle = TextStyle(color = TextMain, fontSize = 14.sp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { doSearch() }),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Brand,
                    unfocusedBorderColor = Line,
                    focusedContainerColor = Surface1,
                    unfocusedContainerColor = Surface1,
                    cursorColor = Brand
                )
            )
            Spacer(Modifier.width(8.dp))
            Box(
                Modifier
                    .onFocusChanged { searchBtnFocused = it.isFocused }
                    .clip(RoundedCornerShape(24.dp))
                    .background(if (searching) Danger.copy(alpha = 0.86f) else Brand)
                    .then(
                        if (searchBtnFocused) Modifier.border(2.dp, Color.White, RoundedCornerShape(24.dp))
                        else Modifier
                    )
                    .clickable { if (searching) cancelSearch() else doSearch() }
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    if (searching) tr("停止") else tr("搜索"),
                    color = Color.White, fontSize = AppType.body, fontWeight = FontWeight.SemiBold
                )
            }
        }

        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(tr("严格匹配"), color = TextSub, fontSize = AppType.sub)
            Spacer(Modifier.width(8.dp))
            Pill(if (strict) tr("已开启") else tr("已关闭"), strict) {
                strict = !strict
                if (searched && keyword.isNotBlank()) doSearch()
            }
        }

        if (history.isNotEmpty() && !searched) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                Text(tr("搜索历史"), color = TextSub, fontSize = AppType.caption, modifier = Modifier.padding(bottom = 8.dp))
                // 历史记录改成自动换行的标签流，不再横向滚动藏住一半
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    history.forEach { kw ->
                        Pill(kw, false) { keyword = kw; doSearch() }
                    }
                    Pill(tr("清空历史"), false) { confirmClear = true }
                }
            }
        }

        if (searching || (searched && results.isNotEmpty())) {
            val sourceCount = results.flatMap { it.sources }.distinct().size
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    if (searching) tr("正在 %s 个站点里搜…（点「停止」可取消）", searchedCount)
                    else tr("来自 %s 个站点 · %s 个结果", sourceCount, results.size),
                    color = TextSub, fontSize = AppType.caption, modifier = Modifier.weight(1f)
                )
                if (!searching && failedCount > 0) {
                    Text(
                        tr("%s/%s 个站点超时或失败，结果可能不全", failedCount, searchedCount),
                        color = TextSub, fontSize = AppType.caption
                    )
                }
            }
        }

        Box(Modifier.weight(1f).fillMaxWidth()) {
            when {
                searching && results.isEmpty() -> PosterGridSkeleton(
                    columns = if (tv) 6 else 3, rows = 2,
                    modifier = Modifier.padding(top = 24.dp)
                )
                cancelled && results.isEmpty() ->
                    EmptyBox(tr("已停止搜索。"), tr("点「搜索」会重新开始，也可以换个关键词"))
                searched && !searching && results.isEmpty() ->
                    EmptyBox(tr("没搜到。换个关键词，或在设置里换一个接口"))
                results.isNotEmpty() -> LazyVerticalGrid(
                    columns = GridCells.Fixed(if (tv) 6 else 3),
                    contentPadding = PaddingValues(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    state = gridState,
                    modifier = Modifier.fillMaxSize()
                ) {
                    gridItems(results, key = { _, item -> "r:${item.vod.siteKey}|${item.vod.id}" }) { _, item ->
                        PosterCard(
                            vod = item.vod,
                            source = item.sourceLabel,
                            focusKey = "search:${item.vod.id}"
                        ) { onOpenDetail(item.vod) }
                    }
                }
                !searched && history.isEmpty() -> EmptyBox(
                    tr("搜片名、演员都行，搜到的结果可以直接播放"),
                    icon = Icons.Filled.Search
                )
            }
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text(tr("清空搜索历史？"), color = TextMain) },
            text = { Text(tr("只清空搜索记录，不影响已收藏和观看历史。"), color = TextSub, fontSize = AppType.sub) },
            confirmButton = {
                TextButton(onClick = {
                    Store.clearSearch()
                    history = emptyList()
                    confirmClear = false
                }) { Text(tr("清空"), color = Danger) }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) { Text(tr("取消"), color = TextSub) }
            },
            containerColor = Surface1
        )
    }

}