package com.tvbox.os.ui.screens

import android.widget.Toast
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed as gridItems
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import com.tvbox.os.data.HistoryItem
import com.tvbox.os.data.Store
import com.tvbox.os.data.Vod
import com.tvbox.os.ui.EmptyBox
import com.tvbox.os.ui.PageTitle
import com.tvbox.os.ui.Pill
import com.tvbox.os.ui.PosterCard
import com.tvbox.os.ui.TextButtonSmall
import com.tvbox.os.ui.theme.AppType
import com.tvbox.os.ui.theme.Brand
import com.tvbox.os.ui.theme.BrandSoft
import com.tvbox.os.ui.theme.Line
import com.tvbox.os.ui.theme.Radius
import com.tvbox.os.ui.theme.Surface1
import com.tvbox.os.ui.theme.Surface2
import com.tvbox.os.ui.theme.TextMain
import com.tvbox.os.ui.theme.TextSub
import com.tvbox.os.ui.theme.softShadow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import com.tvbox.os.util.tr

@Composable
fun MineScreen(
    tv: Boolean,
    tab: Int,
    onTab: (Int) -> Unit,
    favFilter: String,
    onFavFilter: (String) -> Unit,
    favGridState: LazyGridState,
    historyListState: LazyListState,
    followListState: LazyListState,
    onOpenDetail: (Vod) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenDownloads: () -> Unit
) {
    // tab / 收藏分组 / 列表滚动位置由 MainShell 持有：进详情再返回不会被重置回「收藏」第一页
    var refresh by remember { mutableStateOf(0) }
    var pendingUndo by remember { mutableStateOf<HistoryItem?>(null) }
    var confirmClear by remember { mutableStateOf(false) }
    val ctx = LocalContext.current

    // 从播放器返回时重新读一遍收藏/历史，避免停留在旧列表
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) refresh += 1
        }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }

    // 删除后 4 秒内可撤销；超时自动收起
    LaunchedEffect(pendingUndo) {
        if (pendingUndo != null) {
            delay(4000)
            pendingUndo = null
        }
    }

    // 收藏/历史量大了以后主线程读 JSON 会掉帧：改到 IO 读取后再切回主线程
    var favorites by remember { mutableStateOf<List<Vod>>(emptyList()) }
    var history by remember { mutableStateOf<List<HistoryItem>>(emptyList()) }
    LaunchedEffect(refresh) {
        val snap = withContext(Dispatchers.IO) { Store.favorites() to Store.history() }
        favorites = snap.first
        history = snap.second
    }

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        PageTitle(
            tr("我的"),
            tr("%s 部收藏 · %s 条记录", favorites.size, history.size) +
                if (favorites.isNotEmpty()) tr(" · 长按海报可取消收藏") else ""
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButtonSmall(tr("下载"), onOpenDownloads)
                TextButtonSmall(tr("设置"), onOpenSettings)
            }
        }

        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Pill(tr("收藏 %s", favorites.size), tab == 0) { onTab(0) }
            Pill(tr("历史 %s", history.size), tab == 1) { onTab(1) }
            Pill(tr("追更日历"), tab == 2) { onTab(2) }
        }

        if (tab == 0 && favorites.isNotEmpty()) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(listOf("全部", "在追", "看完", "弃剧")) { g ->
                    Pill(tr(g), favFilter == g) { onFavFilter(g) }
                }
            }
        }

        val shownFavs = remember(favorites, favFilter, refresh) {
            if (favFilter == "全部") favorites
            else favorites.filter { Store.favGroup(it.siteKey, it.id) == favFilter }
        }

        Box(Modifier.weight(1f).fillMaxWidth()) {
            when {
                tab == 0 && shownFavs.isEmpty() ->
                    EmptyBox(
                        if (favorites.isEmpty()) tr("还没有收藏") else tr("这个分组是空的"),
                        if (favorites.isEmpty()) tr("在详情页点一下「☆ 收藏」就会出现在这里")
                        else tr("在详情页选「追剧分组」，或者切回全部"),
                        icon = Icons.Filled.Star
                    )
                tab == 0 -> LazyVerticalGrid(
                    columns = GridCells.Fixed(if (tv) 6 else 3),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    state = favGridState,
                    modifier = Modifier.fillMaxSize()
                ) {
                    gridItems(shownFavs, key = { _, vod -> "fav:${vod.siteKey}|${vod.id}" }) { _, vod ->
                        PosterCard(
                            vod = vod,
                            focusKey = "fav:${vod.id}",
                            onLongClick = {
                                val stillFav = Store.toggleFavorite(vod)
                                Toast.makeText(
                                    ctx, if (stillFav) tr("已收藏") else tr("已取消收藏：%s", vod.name),
                                    Toast.LENGTH_SHORT
                                ).show()
                                refresh += 1
                            }
                        ) { onOpenDetail(vod) }
                    }
                }
                tab == 2 -> {
                    val follow = remember(refresh, favorites) {
                        val days = Store.followDays()
                        favorites.mapNotNull { vod ->
                            val d = days["${vod.siteKey}|${vod.id}"]?.toIntOrNull() ?: return@mapNotNull null
                            d to vod
                        }.sortedWith(compareBy({ if (it.first == todayWeekday()) 0 else 1 }, { it.first }))
                    }
                    if (follow.isEmpty()) {
                        EmptyBox(
                            tr("还没有设置追更"),
                            tr("在收藏影片的详情页点「更新日」，选好每周几更新，就会显示在这里按星期排列。")
                        )
                    } else {
                        val weekNames = listOf("", tr("周一"), tr("周二"), tr("周三"), tr("周四"), tr("周五"), tr("周六"), tr("周日"))
                        val todayIdx = todayWeekday()
                        LazyColumn(
                            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 24.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            state = followListState,
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(follow, key = { (_, vod) -> "follow:${vod.siteKey}|${vod.id}" }) { (day, vod) ->
                                val shape = RoundedCornerShape(Radius.md)
                                var focused by remember { mutableStateOf(false) }
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .onFocusChanged { focused = it.isFocused }
                                        .softShadow(shape, 4.dp)
                                        .clip(shape)
                                        .background(if (focused || day == todayIdx) Surface2 else Surface1)
                                        .border(
                                            if (focused) 2.dp else 1.dp,
                                            if (focused) Brand else if (day == todayIdx) Brand.copy(alpha = 0.45f) else Line,
                                            shape
                                        )
                                        .clickable { onOpenDetail(vod) }
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        Modifier.size(42.dp).background(BrandSoft, RoundedCornerShape(Radius.sm)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(weekNames.getOrNull(day) ?: "", color = Brand, fontSize = AppType.sub, fontWeight = FontWeight.Bold)
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Text(
                                        vod.name, color = TextMain, fontSize = AppType.section, fontWeight = FontWeight.Medium,
                                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)
                                    )
                                    if (day == todayIdx) {
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            tr("今天"), color = Brand, fontSize = AppType.caption, fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier
                                                .background(BrandSoft, RoundedCornerShape(6.dp))
                                                .padding(horizontal = 7.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                history.isEmpty() ->
                    EmptyBox(tr("还没有播放记录"), tr("看过的影片会自动记在这里，下次接着看"))
                else -> LazyColumn(
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    state = historyListState,
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(history, key = { "h:${it.siteKey}|${it.vodId}" }) { h ->
                        val shape = RoundedCornerShape(Radius.md)
                        var focused by remember { mutableStateOf(false) }
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .onFocusChanged { focused = it.isFocused }
                                .softShadow(shape, 4.dp)
                                .clip(shape)
                                .background(if (focused) Surface2 else Surface1)
                                .border(if (focused) 2.dp else 1.dp, if (focused) Brand else Line, shape)
                                .clickable { onOpenDetail(Vod(h.siteKey, h.vodId, h.name, h.pic)) }
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // 44dp 海报缩略图替代纯字母块，有封面时一眼能认出片子
                            Box(
                                Modifier.size(44.dp).clip(RoundedCornerShape(Radius.sm)).background(Surface2),
                                contentAlignment = Alignment.Center
                            ) {
                                if (h.pic.isNotBlank()) {
                                    AsyncImage(
                                        model = h.pic, contentDescription = h.name,
                                        modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop
                                    )
                                } else {
                                    Text(h.name.take(1), color = Brand, fontSize = AppType.section, fontWeight = FontWeight.Bold)
                                }
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    h.name, color = TextMain, fontSize = AppType.section, fontWeight = FontWeight.Medium,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    tr("第 %s 集 · 看到 %s", h.epIndex + 1, com.tvbox.os.util.formatDuration(h.position)),
                                    color = TextSub, fontSize = AppType.sub, maxLines = 1
                                )
                            }
                            // 删除按钮触摸区从 26dp 放大到 36dp，误触和点不中都会少很多
                            Box(
                                Modifier
                                    .size(36.dp)
                                    .clip(RoundedCornerShape(Radius.sm))
                                    .background(Surface2)
                                    .clickable {
                                        Store.removeHistory(h.siteKey, h.vodId)
                                        pendingUndo = h
                                        refresh += 1
                                    },
                                contentAlignment = Alignment.Center
                            ) { Icon(Icons.Filled.Close, contentDescription = tr("删除"), tint = TextSub, modifier = Modifier.size(17.dp)) }
                        }
                    }
                    item {
                        Row(Modifier.padding(top = 6.dp)) {
                            TextButtonSmall(tr("清空播放记录")) { confirmClear = true }
                        }
                    }
                }
            }

            // 删除后的撤销条：4 秒内可恢复，避免手滑丢记录
            pendingUndo?.let { removed ->
                Row(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                        .fillMaxWidth()
                        .softShadow(RoundedCornerShape(Radius.md), 6.dp)
                        .clip(RoundedCornerShape(Radius.md))
                        .background(TextMain)
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        tr("已删除「%s」", removed.name.ifBlank { tr("记录") }),
                        color = Surface1, fontSize = AppType.sub, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        tr("撤销"),
                        color = Brand,
                        fontSize = AppType.body,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(Radius.sm))
                            .clickable {
                                Store.saveHistory(removed)
                                pendingUndo = null
                                refresh += 1
                            }
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text(tr("清空全部播放记录？"), color = TextMain) },
            text = { Text(tr("共 %s 条记录，清空后无法恢复；收藏和设置不受影响。", history.size), color = TextSub, fontSize = AppType.sub) },
            confirmButton = {
                TextButton(onClick = {
                    Store.clearHistory()
                    confirmClear = false
                    pendingUndo = null
                    refresh += 1
                }) { Text(tr("清空"), color = Brand) }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) { Text(tr("取消"), color = TextSub) }
            },
            containerColor = Surface1
        )
    }
}

/** 周一=1 … 周日=7 */
private fun todayWeekday(): Int =
    java.util.Calendar.getInstance().get(java.util.Calendar.DAY_OF_WEEK)
        .let { if (it == java.util.Calendar.SUNDAY) 7 else it - 1 }