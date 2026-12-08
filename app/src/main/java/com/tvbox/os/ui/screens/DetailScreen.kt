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
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.tvbox.os.data.CmsApi
import com.tvbox.os.data.Site
import com.tvbox.os.data.Store
import com.tvbox.os.data.VodDetail
import com.tvbox.os.ui.EmptyBox
import com.tvbox.os.ui.LoadingBox
import com.tvbox.os.ui.Pill
import com.tvbox.os.ui.TopBar
import com.tvbox.os.ui.theme.Brand
import com.tvbox.os.ui.theme.Line
import com.tvbox.os.ui.theme.Surface1
import com.tvbox.os.ui.theme.Surface2
import com.tvbox.os.ui.theme.TextMain
import com.tvbox.os.ui.theme.TextSub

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
    var favorite by remember { mutableStateOf(false) }
    var continueEp by remember { mutableStateOf(-1) }

    LaunchedEffect(site?.key, vodId) {
        if (site == null) {
            error = "站点不存在"
            loading = false
            return@LaunchedEffect
        }
        loading = true
        runCatching { CmsApi.detail(site, vodId) }
            .onSuccess {
                detail = it
                if (it == null) error = "详情加载失败"
                favorite = Store.isFavorite(site.key, vodId)
                continueEp = Store.history()
                    .firstOrNull { h -> h.siteKey == site.key && h.vodId == vodId }?.epIndex ?: -1
            }
            .onFailure { error = it.message }
        loading = false
    }

    Column(Modifier.fillMaxSize()) {
        TopBar(detail?.vod?.name ?: "详情", onBack) {
            val d = detail
            if (d != null) {
                Box(
                    Modifier
                        .padding(end = 8.dp)
                        .background(Surface1, RoundedCornerShape(8.dp))
                        .border(1.dp, Line, RoundedCornerShape(8.dp))
                        .clickable {
                            favorite = Store.toggleFavorite(d.vod)
                        }
                        .padding(horizontal = 12.dp, vertical = 7.dp)
                ) {
                    Text(if (favorite) "★ 已收藏" else "☆ 收藏", color = if (favorite) Brand else TextSub, fontSize = 13.sp)
                }
            }
        }

        when {
            loading -> LoadingBox()
            detail == null -> EmptyBox(error ?: "没有取到详情")
            else -> {
                val d = detail!!
                Column(Modifier.fillMaxSize()) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                        Box(
                            Modifier
                                .width(if (tv) 132.dp else 104.dp)
                                .aspectRatio(2f / 3f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Surface2)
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
                                color = TextMain,
                                fontSize = if (tv) 19.sp else 17.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(6.dp))
                            val meta = listOf(d.vod.year, d.vod.area, d.vod.typeName, d.vod.remarks)
                                .filter { it.isNotBlank() }.joinToString(" · ")
                            if (meta.isNotBlank()) {
                                Text(meta, color = TextSub, fontSize = 12.sp, maxLines = 2)
                            }
                            if (d.director.isNotBlank()) {
                                Spacer(Modifier.height(6.dp))
                                Text("导演：${d.director}", color = TextSub, fontSize = 12.sp, maxLines = 1)
                            }
                            if (d.actor.isNotBlank()) {
                                Text("演员：${d.actor}", color = TextSub, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            if (d.lines.isNotEmpty()) {
                                Spacer(Modifier.height(10.dp))
                                val canContinue = continueEp >= 0 && continueEp < d.lines[lineIndex].episodes.size
                                Box(
                                    Modifier
                                        .background(Brand, RoundedCornerShape(9.dp))
                                        .clickable {
                                            if (canContinue) onPlay(site!!.key, d.vod.id, lineIndex, continueEp)
                                            else onPlay(site!!.key, d.vod.id, 0, 0)
                                        }
                                        .padding(horizontal = 18.dp, vertical = 9.dp)
                                ) {
                                    Text(
                                        if (canContinue) "▶ 继续看第 ${continueEp + 1} 集" else "▶ 从第 1 集播放",
                                        color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                        }
                    }

                    if (d.content.isNotBlank()) {
                        Column(Modifier.padding(horizontal = 18.dp, vertical = 6.dp)) {
                            Text(
                                d.content,
                                color = TextSub,
                                fontSize = 12.sp,
                                maxLines = if (expanded) 40 else 4,
                                overflow = TextOverflow.Ellipsis,
                                lineHeight = 18.sp
                            )
                            Text(
                                if (expanded) "收起" else "展开全部",
                                color = Brand,
                                fontSize = 12.sp,
                                modifier = Modifier
                                    .padding(top = 4.dp)
                                    .clickable { expanded = !expanded }
                            )
                        }
                    }

                    if (d.lines.isNotEmpty()) {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(d.lines, key = { it.name + it.episodes.size }) { line ->
                                val idx = d.lines.indexOf(line)
                                Pill("${line.name}（${line.episodes.size}）", lineIndex == idx) {
                                    lineIndex = idx
                                }
                            }
                        }

                        LazyVerticalGrid(
                            columns = GridCells.Fixed(if (tv) 10 else 5),
                            contentPadding = PaddingValues(16.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            gridItems(d.lines[lineIndex].episodes, key = { it.name + it.url }) { ep ->
                                val idx = d.lines[lineIndex].episodes.indexOf(ep)
                                var focused by remember { mutableStateOf(false) }
                                Box(
                                    Modifier
                                        .background(if (focused) Surface2 else Surface1, RoundedCornerShape(8.dp))
                                        .border(
                                            if (focused) 2.dp else 1.dp,
                                            if (focused) Brand else Line,
                                            RoundedCornerShape(8.dp)
                                        )
                                        .onFocusChanged { focused = it.isFocused }
                                        .clickable { onPlay(site!!.key, d.vod.id, lineIndex, idx) }
                                        .padding(vertical = 11.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        ep.name,
                                        color = TextMain,
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    } else {
                        EmptyBox("这个视频没有播放地址（可能是 JS 爬虫站点）")
                    }
                }
            }
        }
    }
}
