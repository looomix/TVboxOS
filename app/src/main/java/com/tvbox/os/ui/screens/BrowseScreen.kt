package com.tvbox.os.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed as gridItems
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tvbox.os.data.CmsApi
import com.tvbox.os.data.Site
import com.tvbox.os.data.Vod
import com.tvbox.os.ui.EmptyBox
import com.tvbox.os.ui.LoadingBox
import com.tvbox.os.ui.Pill
import com.tvbox.os.ui.PosterCard
import com.tvbox.os.ui.TopBar
import com.tvbox.os.ui.theme.Brand
import com.tvbox.os.ui.theme.Line
import com.tvbox.os.ui.theme.Surface1
import com.tvbox.os.ui.theme.TextMain
import com.tvbox.os.ui.theme.TextSub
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
            EmptyBox(tr("这个站点已被接口移除，返回重新选择"))
        }
        return
    }

    var categories by remember(site.key) { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    var selected by remember(site.key) { mutableStateOf("" to "") }
    var list by remember(site.key) { mutableStateOf<List<Vod>>(emptyList()) }
    var page by remember(site.key) { mutableStateOf(1) }
    var pageCount by remember(site.key) { mutableStateOf(1) }
    var loading by remember(site.key) { mutableStateOf(true) }
    var more by remember(site.key) { mutableStateOf(false) }
    var error by remember(site.key) { mutableStateOf<String?>(null) }
    var moreError by remember(site.key) { mutableStateOf<String?>(null) }
    val ctx = LocalContext.current
    var reloadKey by remember(site.key) { mutableStateOf(0) }

    val scope = rememberCoroutineScope()

    LaunchedEffect(site.key, reloadKey) {
        loading = true
        error = null
        if (reloadKey == 0) runCatching { CmsApi.categories(site) }.onSuccess { categories = it }
        runCatching { CmsApi.list(site, selected.first, 1) }
            .onSuccess {
                list = it.items
                page = 1
                pageCount = it.pageCount
                if (it.items.isEmpty()) error = tr("这个分类下没有内容")
            }
            .onFailure { error = it.message ?: tr("站点请求失败") }
        loading = false
    }

    fun switchType(id: String, name: String) {
        if (loading) return
        selected = id to name
        scope.launch {
            loading = true
            error = null
            list = emptyList()
            runCatching { CmsApi.list(site, id, 1) }
                .onSuccess {
                    list = it.items
                    page = 1
                    pageCount = it.pageCount
                    if (it.items.isEmpty()) error = tr("这个分类下没有内容")
                }
                .onFailure { error = it.message }
            loading = false
        }
    }

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        TopBar(site.name, onBack) {
            Text(
                // 之前只显示已加载条数，容易被当成站点总片量
                if (page >= pageCount) tr("共 %s 部", list.size)
                else tr("已加载 %s 部 · %s/%s 页", list.size, page, pageCount),
                color = TextSub,
                fontSize = 12.sp,
                modifier = Modifier.padding(end = 12.dp)
            )
        }

        if (categories.isNotEmpty()) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    Pill(tr("全部"), selected.first.isEmpty()) { switchType("", "") }
                }
                itemsIndexed(categories, key = { i, _ -> "c$i" }) { _, (id, name) ->
                    Pill(name, selected.first == id) { switchType(id, name) }
                }
            }
        }

        Box(Modifier.weight(1f).fillMaxWidth()) {
            when {
                loading -> LoadingBox()
                list.isEmpty() -> EmptyBox(
                    text = error ?: tr("没有内容，换个分类试试"),
                    hint = if (error != null) tr("站点临时不可用时可重试，长期失效请换站点") else "",
                    action = if (error != null) tr("重试") else "",
                    onAction = if (error != null) ({ reloadKey++ }) else null
                )
                else -> LazyVerticalGrid(
                    columns = GridCells.Fixed(if (tv) 6 else 3),
                    contentPadding = PaddingValues(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    gridItems(list, key = { _, vod -> "v:${vod.siteKey}|${vod.id}" }) { _, vod ->
                        PosterCard(vod, width = if (tv) 150.dp else 132.dp) { onOpenDetail(vod) }
                    }
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Row(
                            Modifier.fillMaxWidth().padding(top = 8.dp),
                            horizontalArrangement = Arrangement.Center
                        ) {
                            val canMore = page < pageCount
                            Box(
                                Modifier
                                    .background(Surface1, RoundedCornerShape(10.dp))
                                    .border(1.dp, Line, RoundedCornerShape(10.dp))
                                    .clickable(enabled = canMore && !more) {
                                        scope.launch {
                                            more = true
                                            runCatching { CmsApi.list(site, selected.first, page + 1) }
                                                .onSuccess {
                                                    list = (list + it.items).distinctBy { v -> v.id + v.name }
                                                    page += 1
                                                    pageCount = it.pageCount
                                                    moreError = null
                                                }
                                                .onFailure { e ->
                                                    // 之前静默失败，用户只会觉得按钮没反应
                                                    moreError = e.message ?: tr("加载失败")
                                                    android.widget.Toast.makeText(
                                                        ctx, tr("加载更多失败：%s", e.message ?: tr("网络错误")),
                                                        android.widget.Toast.LENGTH_SHORT
                                                    ).show()
                                                }
                                            more = false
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
                                    color = TextMain, fontSize = 13.sp, fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
