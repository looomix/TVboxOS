package com.tvbox.os.ui.screens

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tvbox.os.data.AppConfig
import com.tvbox.os.data.Store
import com.tvbox.os.data.Vod
import com.tvbox.os.ui.MediaCard
import com.tvbox.os.ui.PosterCard
import com.tvbox.os.ui.SectionHeader
import com.tvbox.os.ui.TextButtonSmall
import com.tvbox.os.ui.theme.Brand
import com.tvbox.os.ui.theme.Line
import com.tvbox.os.ui.theme.Surface1
import com.tvbox.os.ui.theme.TextMain
import com.tvbox.os.ui.theme.TextSub

@Composable
fun HomeScreen(
    config: AppConfig,
    tv: Boolean,
    onOpenSite: (com.tvbox.os.data.Site) -> Unit,
    onOpenLive: () -> Unit,
    onOpenDetail: (Vod) -> Unit,
    onOpenSearch: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val history = remember { Store.history() }
    val sites = config.playableSites
    val columns = if (tv) 4 else 2

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 16.dp, top = 20.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text("首页", color = TextMain, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                Text(
                    "已加载 ${sites.size} 个站点 · ${config.lives.size} 个直播源",
                    color = TextSub,
                    fontSize = 12.sp
                )
            }
            TextButtonSmall("搜索", onOpenSearch)
            Spacer(Modifier.width(8.dp))
            TextButtonSmall("设置", onOpenSettings)
        }

        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 24.dp)
        ) {
            if (history.isNotEmpty()) {
                item { SectionHeader("继续观看", "${history.size} 条记录") }
                item {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(history, key = { it.siteKey + it.vodId }) { h ->
                            PosterCard(
                                vod = Vod(h.siteKey, h.vodId, h.name, h.pic, "看到 ${h.epIndex + 1}"),
                                onClick = { onOpenDetail(Vod(h.siteKey, h.vodId, h.name, h.pic)) }
                            )
                        }
                    }
                }
            }

            item {
                Box(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                    MediaCard(Modifier.fillMaxWidth().height(if (tv) 96.dp else 104.dp), onClick = onOpenLive) {
                        Row(
                            Modifier.fillMaxSize().padding(horizontal = 20.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                Modifier.width(44.dp).height(44.dp)
                                    .background(Brand, RoundedCornerShape(12.dp)),
                                contentAlignment = Alignment.Center
                            ) { Text("TV", color = TextMain, fontSize = 15.sp, fontWeight = FontWeight.Bold) }
                            Spacer(Modifier.width(16.dp))
                            Column(Modifier.weight(1f)) {
                                Text("电视直播", color = TextMain, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                                Text(
                                    if (config.lives.isEmpty()) "还没有直播源，去设置里加一个" else "共 ${config.lives.size} 个源 · 支持 m3u / txt 格式与 EPG",
                                    color = TextSub, fontSize = 12.sp, maxLines = 1
                                )
                            }
                            Text("进入 ›", color = Brand, fontSize = 14.sp)
                        }
                    }
                }
            }

            item { SectionHeader("我的站点", "${sites.size} 个可用") }
            items(sites.chunked(columns), key = { row -> row.joinToString(",") { it.key } }) { row ->
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 5.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    row.forEach { site ->
                        MediaCard(
                            Modifier.weight(1f).height(76.dp),
                            onClick = { onOpenSite(site) }
                        ) {
                            Row(
                                Modifier.fillMaxSize().padding(horizontal = 14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        site.name,
                                        color = TextMain,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        if (site.type == 1) "JSON 采集" else "XML 采集",
                                        color = TextSub, fontSize = 11.sp
                                    )
                                }
                                Text("›", color = TextSub, fontSize = 16.sp)
                            }
                        }
                    }
                    repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }

            item {
                if (config.unsupportedCount > 0) {
                    Text(
                        "另有 ${config.unsupportedCount} 个站点使用 JS/JAR 爬虫，本版本暂不支持（见设置里的说明）",
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                        color = TextSub, fontSize = 11.sp
                    )
                }
            }
        }
    }
}
