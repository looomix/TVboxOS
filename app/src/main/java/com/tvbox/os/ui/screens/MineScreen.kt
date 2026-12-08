package com.tvbox.os.ui.screens

import android.content.Intent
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tvbox.os.data.Store
import com.tvbox.os.data.Vod
import com.tvbox.os.ui.EmptyBox
import com.tvbox.os.ui.Pill
import com.tvbox.os.ui.PosterCard
import com.tvbox.os.ui.TextButtonSmall
import com.tvbox.os.ui.TopBar
import com.tvbox.os.ui.theme.Line
import com.tvbox.os.ui.theme.Surface1
import com.tvbox.os.ui.theme.Surface2
import com.tvbox.os.ui.theme.TextMain
import com.tvbox.os.ui.theme.TextSub

@Composable
fun MineScreen(onOpenDetail: (Vod) -> Unit, onOpenSettings: () -> Unit) {
    val ctx = LocalContext.current
    var tab by remember { mutableStateOf(0) }
    var refresh by remember { mutableStateOf(0) }
    val favorites = remember(refresh) { Store.favorites() }
    val history = remember(refresh) { Store.history() }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 16.dp, top = 20.dp, bottom = 8.dp),
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
        ) {
            Text("我的", color = TextMain, fontSize = 24.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            TextButtonSmall("设置", onOpenSettings)
        }

        Row(Modifier.padding(horizontal = 16.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill("收藏（${favorites.size}）", tab == 0) { tab = 0 }
            Pill("历史（${history.size}）", tab == 1) { tab = 1 }
        }

        if (tab == 0) {
            if (favorites.isEmpty()) {
                EmptyBox("还没有收藏。在详情页点一下“☆ 收藏”")
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    contentPadding = PaddingValues(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    gridItems(favorites, key = { it.siteKey + it.id }) { vod ->
                        PosterCard(vod) { onOpenDetail(vod) }
                    }
                }
            }
        } else {
            if (history.isEmpty()) {
                EmptyBox("还没有播放记录")
            } else {
                Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
                    history.forEach { h ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(vertical = 6.dp)
                                .background(Surface1, RoundedCornerShape(10.dp))
                                .border(1.dp, Line, RoundedCornerShape(10.dp))
                                .clickable { onOpenDetail(Vod(h.siteKey, h.vodId, h.name, h.pic)) }
                                .padding(12.dp),
                            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(h.name, color = TextMain, fontSize = 14.sp, maxLines = 1)
                                Text(
                                    "第 ${h.epIndex + 1} 集 · 看到 ${com.tvbox.os.util.formatDuration(h.position)}",
                                    color = TextSub, fontSize = 11.sp
                                )
                            }
                            Text("›", color = TextSub, fontSize = 16.sp)
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    TextButtonSmall("清空播放记录") {
                        Store.clearHistory()
                        refresh += 1
                    }
                }
            }
        }
        Text(
            "接口：${Store.configUrl.ifBlank { "未配置" }}",
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
            color = TextSub,
            fontSize = 10.sp,
            maxLines = 1
        )
    }
}
