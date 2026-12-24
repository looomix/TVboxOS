package com.tvbox.os.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tvbox.os.data.Epg
import com.tvbox.os.data.LiveChannel
import com.tvbox.os.ui.Pill
import com.tvbox.os.ui.TextButtonSmall
import com.tvbox.os.ui.theme.Accent
import com.tvbox.os.ui.theme.Bg
import com.tvbox.os.ui.theme.Brand
import com.tvbox.os.ui.theme.BrandSoft
import com.tvbox.os.ui.theme.Line
import com.tvbox.os.ui.theme.Surface1
import com.tvbox.os.ui.theme.TextMain
import com.tvbox.os.ui.theme.TextSub
import java.util.Calendar
import kotlinx.coroutines.delay
import kotlin.math.roundToInt
import com.tvbox.os.util.tr

private const val PAGE_HOURS = 3
private const val DAY_MS = 24 * 60 * 60 * 1000L
private const val PAGE_MS = PAGE_HOURS * 60 * 60 * 1000L
private val NAME_W = 86.dp
private val ROW_H = 44.dp

/** 今明两天的时间轴节目单：一天 24 小时切成 8 页，每页 3 小时，避免横向滚动的拖拽冲突 */
@Composable
fun EpgGuide(
    channels: List<LiveChannel>,
    epgReady: Boolean,
    onClose: () -> Unit,
    onPick: ((LiveChannel) -> Unit)? = null
) {
    // 节目单是直播页内部状态，没有注册返回键时按 BACK 会直接退出整个 App
    BackHandler { onClose() }
    val now = remember { System.currentTimeMillis() }
    val todayStart = remember { startOfDay(now) }
    var clock by remember { mutableStateOf(now) }
    var dayOffset by remember { mutableStateOf(0) }
    val dayStart = todayStart + dayOffset * DAY_MS
    val pageNow = ((now - todayStart) / PAGE_MS).toInt().coerceIn(0, 7)
    var page by remember(dayOffset) { mutableStateOf(if (dayOffset == 0) pageNow else 0) }

    // 频道只保留真正有节目单的，切分组时按传入列表重建
    val allRows = remember(channels, epgReady) {
        channels.filter { Epg.programmes(it).isNotEmpty() }
    }
    // 最多显示 80 行，超出时标题里明确写出来，避免让人以为总共只有 80 个频道
    val rows = remember(allRows) { allRows.take(80) }

    // 时间线要跟着走，30 秒刷新一次就够了
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000)
            clock = System.currentTimeMillis()
        }
    }

    Column(Modifier.fillMaxSize().background(Bg).statusBarsPadding()) {
        Row(
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 16.dp, top = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(tr("节目单"), color = TextMain, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Text(
                    if (rows.isEmpty()) tr("还没有节目单数据")
                    else {
                        val base = if (allRows.size > rows.size) tr("%s 个频道（只显示前 %s 个）", allRows.size, rows.size)
                        else tr("%s 个频道", rows.size)
                        base + (if (onPick != null) tr(" · 今明两天 · 点频道名直接播放") else tr(" · 今明两天"))
                    },
                    color = TextSub, fontSize = 11.sp
                )
            }
            TextButtonSmall(tr("关闭"), onClose)
        }

        Row(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Pill(tr("今天"), dayOffset == 0) { dayOffset = 0 }
            Pill(tr("明天"), dayOffset == 1) { dayOffset = 1 }
        }

        LazyRow(
            contentPadding = PaddingValues(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items((0 until 8).toList()) { p ->
                val h = p * PAGE_HOURS
                Pill(
                    "%02d:00–%02d:00".format(h, h + PAGE_HOURS),
                    page == p
                ) { page = p }
            }
        }

        if (rows.isEmpty()) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text(
                    tr("先在设置里填一个 XMLTV 地址，再回来看时间轴"),
                    color = TextSub, fontSize = 12.sp
                )
            }
            return@Column
        }

        val from = dayStart + page * PAGE_MS
        val to = from + PAGE_MS
        val showNowLine = clock in from until to

        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 16.dp, top = 14.dp, bottom = 6.dp)) {
            Text(tr("频道"), color = TextSub, fontSize = 10.sp, modifier = Modifier.width(NAME_W))
            Row(Modifier.weight(1f)) {
                repeat(6) { i ->
                    val mark = from + i * 30 * 60_000L
                    Text(
                        "%02d:%02d".format(
                            (mark - dayStart) / 3_600_000L,
                            ((mark - dayStart) / 60_000L % 60L)
                        ),
                        color = TextSub, fontSize = 10.sp, modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(start = 20.dp, end = 16.dp, bottom = 12.dp)) {
            val labelPx = with(LocalDensity.current) { NAME_W.toPx() }
            val gridPx = (constraints.maxWidth - labelPx).coerceAtLeast(1f)
            LazyColumn(Modifier.fillMaxSize()) {
                itemsIndexed(rows, key = { i, _ -> "epg:$i" }) { _, ch ->
                    val segs = remember(ch, from) { segments(Epg.slice(Epg.programmes(ch), from, to), from, to) }
                    var nameFocused by remember { mutableStateOf(false) }
                    val nameShape = RoundedCornerShape(6.dp)
                    Row(
                        Modifier.fillMaxWidth().height(ROW_H).padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            Modifier.width(NAME_W).padding(end = 6.dp)
                                .onFocusChanged { nameFocused = it.isFocused }
                                .clip(nameShape)
                                .then(
                                    if (nameFocused) Modifier.background(BrandSoft, nameShape)
                                        .border(1.5.dp, Brand, nameShape)
                                    else Modifier
                                )
                                .then(if (onPick != null) Modifier.clickable { onPick(ch) } else Modifier)
                                .padding(horizontal = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (ch.logo.isNotBlank()) {
                                coil.compose.AsyncImage(
                                    model = ch.logo, contentDescription = ch.name,
                                    modifier = Modifier.width(18.dp).height(18.dp),
                                    contentScale = androidx.compose.ui.layout.ContentScale.Fit
                                )
                                Spacer(Modifier.width(5.dp))
                            }
                            Text(
                                ch.name, color = TextMain, fontSize = 10.sp,
                                maxLines = 1, overflow = TextOverflow.Ellipsis
                            )
                        }
                        Row(Modifier.weight(1f).fillMaxHeight()) {
                            segs.forEach { (mins, prog) ->
                                if (mins <= 0) return@forEach
                                val live = prog != null && clock in prog.start until prog.stop
                                Box(
                                    Modifier
                                        .weight(mins.toFloat())
                                        .fillMaxHeight()
                                        .padding(end = 1.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(
                                            when {
                                                live -> BrandSoft
                                                prog == null -> Color.Transparent
                                                else -> Surface1
                                            }
                                        )
                                        .border(
                                            if (live) 1.dp else 0.5.dp,
                                            if (live) Brand else Line,
                                            RoundedCornerShape(6.dp)
                                        )
                                        .padding(horizontal = 5.dp),
                                    contentAlignment = Alignment.CenterStart
                                ) {
                                    if (prog != null && mins >= 20) {
                                        Text(
                                            prog.title,
                                            color = if (live) TextMain else TextSub,
                                            fontSize = 9.sp,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            if (showNowLine) {
                val frac = ((clock - from).toFloat() / (to - from)).coerceIn(0f, 1f)
                Box(
                    Modifier
                        .offset { IntOffset((labelPx + frac * gridPx).roundToInt(), 0) }
                        .width(2.dp)
                        .fillMaxHeight()
                        .background(Accent)
                )
            }
        }
    }
}

/** 把节目切成「时长 + 节目」的段，空档也占位，保证时间轴比例正确 */
private fun segments(list: List<Epg.Programme>, from: Long, to: Long): List<Pair<Long, Epg.Programme?>> {
    val out = mutableListOf<Pair<Long, Epg.Programme?>>()
    var cursor = from
    list.forEach { p ->
        if (p.start > cursor) out += (p.start - cursor) / 60_000L to null
        val s = maxOf(p.start, cursor)
        if (p.stop > s) {
            out += (p.stop - s) / 60_000L to p.copy(start = s)
            cursor = p.stop
        }
    }
    if (cursor < to) out += (to - cursor) / 60_000L to null
    return out.filter { it.first > 0 }
}

private fun startOfDay(ts: Long): Long {
    val c = Calendar.getInstance()
    c.timeInMillis = ts
    c.set(Calendar.HOUR_OF_DAY, 0)
    c.set(Calendar.MINUTE, 0)
    c.set(Calendar.SECOND, 0)
    c.set(Calendar.MILLISECOND, 0)
    return c.timeInMillis
}
