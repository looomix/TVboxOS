package com.tvbox.os.ui.screens

import android.widget.Toast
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed as gridItems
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.tvbox.os.data.Store
import com.tvbox.os.data.HistoryItem
import com.tvbox.os.data.Vod
import com.tvbox.os.data.Downloads
import com.tvbox.os.ui.EmptyBox
import com.tvbox.os.ui.PageTitle
import com.tvbox.os.ui.Pill
import com.tvbox.os.ui.PosterCard
import com.tvbox.os.ui.TextButtonSmall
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
fun MineScreen(
    tv: Boolean,
    onOpenDetail: (Vod) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenDownloads: () -> Unit
) {
    var tab by remember { mutableStateOf(0) }
    var favFilter by remember { mutableStateOf("全部") }
    var refresh by remember { mutableStateOf(0) }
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
            Pill(tr("收藏 %s", favorites.size), tab == 0) { tab = 0 }
            Pill(tr("历史 %s", history.size), tab == 1) { tab = 1 }
            Pill(tr("追更日历"), tab == 2) { tab = 2 }
        }

        if (tab == 0 && favorites.isNotEmpty()) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(listOf("全部", "在追", "看完", "弃剧")) { g ->
                    Pill(tr(g), favFilter == g) { favFilter = g }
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
                        else tr("在详情页选「追剧分组」，或者切回全部")
                    )
                tab == 0 -> LazyVerticalGrid(
                    columns = GridCells.Fixed(if (tv) 6 else 3),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    gridItems(shownFavs, key = { _, vod -> "fav:${vod.siteKey}|${vod.id}" }) { _, vod ->
                        PosterCard(
                            vod,
                            width = if (tv) 140.dp else 104.dp,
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
                        val today = java.util.Calendar.getInstance().get(java.util.Calendar.DAY_OF_WEEK)
                            .let { if (it == java.util.Calendar.SUNDAY) 7 else it - 1 }
                        favorites.mapNotNull { vod ->
                            val d = days["${vod.siteKey}|${vod.id}"]?.toIntOrNull() ?: return@mapNotNull null
                            d to vod
                        }.sortedWith(compareBy({ if (it.first == today) 0 else 1 }, { it.first }))
                    }
                    if (follow.isEmpty()) {
                        EmptyBox(
                            tr("还没有设置追更"),
                            tr("在收藏影片的详情页点「更新日」，选好每周几更新，就会显示在这里按星期排列。")
                        )
                    } else {
                        val weekNames = listOf("", tr("周一"), tr("周二"), tr("周三"), tr("周四"), tr("周五"), tr("周六"), tr("周日"))
                        val todayIdx = java.util.Calendar.getInstance().get(java.util.Calendar.DAY_OF_WEEK)
                            .let { if (it == java.util.Calendar.SUNDAY) 7 else it - 1 }
                        LazyColumn(
                            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 24.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(follow, key = { (_, vod) -> "follow:${vod.siteKey}|${vod.id}" }) { (day, vod) ->
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(if (day == todayIdx) Surface2 else Surface1)
                                        .border(1.dp, Line, RoundedCornerShape(12.dp))
                                        .clickable { onOpenDetail(vod) }
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        Modifier.size(38.dp).background(Brand.copy(alpha = 0.16f), RoundedCornerShape(9.dp)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(weekNames.getOrNull(day) ?: "", color = Brand, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }
                                    Spacer(Modifier.width(10.dp))
                                    Text(vod.name, color = TextMain, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    if (day == todayIdx) {
                                        Spacer(Modifier.width(8.dp))
                                        Text(tr("今天"), color = Brand, fontSize = 10.sp)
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
                    modifier = Modifier.fillMaxSize()
                ) {
                            items(history, key = { "h:${it.siteKey}|${it.vodId}" }) { h ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(Surface1)
                                .border(1.dp, Line, RoundedCornerShape(12.dp))
                                .clickable { onOpenDetail(Vod(h.siteKey, h.vodId, h.name, h.pic)) }
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                Modifier.size(30.dp)
                                    .background(Brand.copy(alpha = 0.14f), RoundedCornerShape(8.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(h.name.take(1), color = Brand, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    h.name, color = TextMain, fontSize = 13.sp,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    tr("第 %s 集 · 看到 %s", h.epIndex + 1, com.tvbox.os.util.formatDuration(h.position)),
                                    color = TextSub, fontSize = 10.sp
                                )
                            }
                            Box(
                                Modifier
                                    .size(26.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Surface2)
                                    .clickable {
                                        Store.removeHistory(h.siteKey, h.vodId)
                                        Toast.makeText(ctx, tr("已删除这条记录"), Toast.LENGTH_SHORT).show()
                                        refresh += 1
                                    },
                                contentAlignment = Alignment.Center
                            ) { Text("✕", color = TextSub, fontSize = 13.sp) }
                        }
                    }
                    item {
                        Row(Modifier.padding(top = 6.dp)) {
                            TextButtonSmall(tr("清空播放记录")) {
                                Store.clearHistory()
                                refresh += 1
                            }
                        }
                    }
                }
            }
        }
    }
}
