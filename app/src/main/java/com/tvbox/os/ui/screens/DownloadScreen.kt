package com.tvbox.os.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tvbox.os.data.Downloads
import com.tvbox.os.ui.EmptyBox
import com.tvbox.os.ui.PageTitle
import com.tvbox.os.ui.TextButtonSmall
import com.tvbox.os.ui.theme.Accent
import com.tvbox.os.ui.theme.Brand
import com.tvbox.os.ui.theme.Danger
import com.tvbox.os.ui.theme.Line
import com.tvbox.os.ui.theme.Surface1
import com.tvbox.os.ui.theme.Surface2
import com.tvbox.os.ui.theme.TextMain
import com.tvbox.os.ui.theme.TextSub
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** 离线下载列表（#13）：进度、暂停/续传/重试/删除、存储占用、本地播放 */
@Composable
fun DownloadScreen(onPlayLocal: (path: String, title: String) -> Unit, onBack: (() -> Unit)? = null) {
    val tasks by Downloads.tasks.collectAsState()
    // 下载进度每秒都在变，但总占用只需要在「完成数」变化时重算；
    // 原写法每次重组都在主线程 stat 所有文件，任务多时列表明细会明显卡。
    val doneCount = tasks.count { it.status == Downloads.DONE }
    var usedMb by remember { mutableStateOf(0f) }
    LaunchedEffect(doneCount, tasks.size) {
        usedMb = withContext(Dispatchers.IO) { Downloads.downloadedBytes() / 1024f / 1024f }
    }

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        PageTitle(
            title = com.tvbox.os.util.L10n.t("downloads"),
            subtitle = "已缓存 ${"%.1f".format(usedMb)} MB · 最多 2 个同时下载",
            trailing = {
                if (onBack != null) TextButtonSmall(com.tvbox.os.util.L10n.t("back"), onBack)
            }
        )
        if (tasks.isEmpty()) {
            EmptyBox(com.tvbox.os.util.L10n.t("no_downloads"), com.tvbox.os.util.L10n.t("download_hint"))
        } else {
            LazyColumn(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 20.dp)
            ) {
                items(tasks, key = { it.id }) { t ->
                    DownloadRow(task = t, onPlayLocal = onPlayLocal)
                }
                item {
                    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
                        TextButtonSmall("清除已完成") { Downloads.clearDone() }
                    }
                }
            }
        }
    }
}

@Composable
private fun DownloadRow(task: Downloads.Task, onPlayLocal: (String, String) -> Unit) {
    val pct = if (task.total > 0) (task.bytes.toFloat() / task.total).coerceIn(0f, 1f) else 0f
    val statusText = when (task.status) {
        Downloads.DOWNLOADING -> "下载中 ${"%.0f".format(pct * 100)}%"
        Downloads.PAUSED -> "已暂停 ${"%.0f".format(pct * 100)}%"
        Downloads.DONE -> "已完成"
        Downloads.FAILED -> "失败：${task.error}"
        else -> "排队中"
    }
    val statusColor = when (task.status) {
        Downloads.DONE -> Accent
        Downloads.FAILED -> Danger
        Downloads.DOWNLOADING -> Brand
        else -> TextSub
    }
    Column(
        Modifier
            .fillMaxWidth()
            .background(Surface1, RoundedCornerShape(12.dp))
            .border(1.dp, Line, RoundedCornerShape(12.dp))
            .padding(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(task.title, color = TextMain, fontSize = 13.sp, fontWeight = FontWeight.Medium,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(task.epName, color = TextSub, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.width(8.dp))
            Text(statusText, color = statusColor, fontSize = 11.sp)
        }
        Spacer(Modifier.height(10.dp))
        LinearProgressIndicator(
            progress = { if (task.status == Downloads.DONE) 1f else pct },
            modifier = Modifier.fillMaxWidth().height(4.dp),
            color = Brand,
            trackColor = Surface2
        )
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            when (task.status) {
                Downloads.DOWNLOADING -> TextButtonSmall("暂停") { Downloads.pause(task.id) }
                Downloads.PAUSED -> {
                    TextButtonSmall("继续") { Downloads.resume(task.id) }
                    TextButtonSmall("重试") { Downloads.retry(task.id) }
                }
                Downloads.FAILED -> {
                    TextButtonSmall("重试") { Downloads.retry(task.id) }
                }
                else -> {}
            }
            if (task.status == Downloads.DONE && task.exists) {
                TextButtonSmall("播放") { onPlayLocal(task.localFile.absolutePath, task.title + " " + task.epName) }
            }
            Spacer(Modifier.weight(1f))
            TextButtonSmall("删除") { Downloads.remove(task.id) }
        }
    }
}
