package com.tvbox.os.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.grid.itemsIndexed as gridItems
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.draw.clip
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
    var keyword by remember { mutableStateOf(initialKeyword) }
    var results by remember { mutableStateOf<List<SearchMerge.Merged>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }
    var searched by remember { mutableStateOf(false) }
    var history by remember { mutableStateOf<List<String>>(emptyList()) }
    var strict by remember { mutableStateOf(false) }
    var failedCount by remember { mutableStateOf(0) }
    var searchedCount by remember { mutableStateOf(0) }

    val scope = rememberCoroutineScope()
    // 每次搜索领一个序号：重新搜索/切换严格匹配时取消旧任务，旧结果返回也不会覆盖新结果
    val seqRef = remember { intArrayOf(0) }
    val jobRef = remember { arrayOfNulls<Job>(1) }

    LaunchedEffect(Unit) {
        history = withContext(Dispatchers.IO) { Store.searchHistory() }
    }

    fun doSearch() {
        val kw = keyword.trim()
        if (kw.isBlank()) return
        Store.addSearch(kw)
        history = Store.searchHistory()
        val pool = sites.take(MAX_SEARCH_SITES)
        searchedCount = pool.size
        val strictNow = strict
        jobRef[0]?.cancel()
        val seq = ++seqRef[0]
        searching = true
        searched = true
        results = emptyList()
        failedCount = 0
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
            } catch (e: CancellationException) {
                throw e
            } finally {
                if (seq == seqRef[0]) searching = false
            }
        }
    }

    LaunchedEffect(initialKeyword) {
        if (initialKeyword.isNotBlank() && keyword == initialKeyword) doSearch()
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
                    .clip(RoundedCornerShape(24.dp))
                    .background(if (searching) Brand.copy(alpha = 0.6f) else Brand)
                    .clickable { doSearch() }
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    if (searching) tr("搜索中…") else tr("搜索"),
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
                    Pill(tr("清空历史"), false) {
                        Store.clearSearch()
                        history = emptyList()
                    }
                }
            }
        }

        if (searched && !searching) {
            val sourceCount = results.flatMap { it.sources }.distinct().size
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    tr("来自 %s 个站点 · %s 个结果", sourceCount, results.size),
                    color = TextSub, fontSize = AppType.caption, modifier = Modifier.weight(1f)
                )
                if (failedCount > 0) {
                    Text(
                        tr("%s/%s 个站点超时或失败，结果可能不全", failedCount, searchedCount),
                        color = TextSub, fontSize = AppType.caption
                    )
                }
            }
        }

        Box(Modifier.weight(1f).fillMaxWidth()) {
            when {
                searching -> {
                    Text(
                        tr("正在 %s 个站点里搜…", searchedCount),
                        color = TextSub, fontSize = AppType.sub,
                        modifier = Modifier.align(Alignment.TopCenter).padding(top = 18.dp)
                    )
                    PosterGridSkeleton(
                        columns = if (tv) 6 else 3, rows = 2,
                        modifier = Modifier.padding(top = 52.dp)
                    )
                }
                searched && results.isEmpty() -> EmptyBox(tr("没搜到。换个关键词，或在设置里换一个接口"))
                results.isNotEmpty() -> LazyVerticalGrid(
                    columns = GridCells.Fixed(if (tv) 6 else 3),
                    contentPadding = PaddingValues(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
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
}