package com.tvbox.os.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.ui.draw.clip
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.TextButton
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
import com.tvbox.os.data.Downloads
import com.tvbox.os.ui.EmptyBox
import com.tvbox.os.ui.PageTitle
import com.tvbox.os.ui.TextButtonSmall
import com.tvbox.os.ui.theme.Accent
import com.tvbox.os.ui.theme.AppType
import com.tvbox.os.ui.theme.Brand
import com.tvbox.os.ui.theme.Danger
import com.tvbox.os.ui.theme.Line
import com.tvbox.os.ui.theme.Radius
import com.tvbox.os.ui.theme.Surface1
import com.tvbox.os.ui.theme.Surface2
import com.tvbox.os.ui.theme.TextMain
import com.tvbox.os.ui.theme.TextSub
import com.tvbox.os.ui.theme.softShadow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.tvbox.os.util.tr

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
    // 删除会直接删掉已下载的文件，清空已完成也是批量删文件：都走二次确认
    var pendingDelete by remember { mutableStateOf<Downloads.Task?>(null) }
    var confirmClear by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        PageTitle(
            title = tr("离线下载"),
            subtitle = tr("已缓存 %s MB · 最多 2 个同时下载", "%.1f".format(usedMb)),
            trailing = {
                if (onBack != null) TextButtonSmall(tr("返回"), onBack)
            }
        )
        if (tasks.isEmpty()) {
            EmptyBox(tr("还没有下载任务"), tr("在影片详情页点「缓存本片」添加下载"))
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
                    DownloadRow(task = t, onPlayLocal = onPlayLocal, onDelete = { pendingDelete = t })
                }
                item {
                    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
                        TextButtonSmall(tr("清除已完成")) { confirmClear = true }
                    }
                }
            }
        }
    }

    pendingDelete?.let { t ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text(tr("删除这个下载任务？"), color = TextMain) },
            text = {
                Text(
                    if (t.status == Downloads.DONE) tr("「%s」已下载的文件会一起删除，无法恢复。", t.epName)
                    else tr("「%s」的下载进度和已下载的部分会被删除。", t.epName),
                    color = TextSub, fontSize = AppType.sub
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    Downloads.remove(t.id)
                    pendingDelete = null
                }) { Text(tr("删除"), color = Danger) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text(tr("取消"), color = TextSub) }
            },
            containerColor = Surface1
        )
    }

    if (confirmClear) {
        val doneCountNow = tasks.count { it.status == Downloads.DONE }
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text(tr("清除全部已完成？"), color = TextMain) },
            text = {
                Text(
                    tr("将删除 %s 个已完成任务及其本地文件，无法恢复；未完成的任务不受影响。", doneCountNow),
                    color = TextSub, fontSize = AppType.sub
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    Downloads.clearDone()
                    confirmClear = false
                }) { Text(tr("清除"), color = Danger) }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) { Text(tr("取消"), color = TextSub) }
            },
            containerColor = Surface1
        )
    }
}

@Composable
private fun DownloadRow(task: Downloads.Task, onPlayLocal: (String, String) -> Unit, onDelete: () -> Unit) {
    val pct = if (task.total > 0) (task.bytes.toFloat() / task.total).coerceIn(0f, 1f) else 0f
    val statusText = when (task.status) {
        Downloads.DOWNLOADING -> tr("下载中 %s%%", "%.0f".format(pct * 100))
        Downloads.PAUSED -> tr("已暂停 %s%%", "%.0f".format(pct * 100))
        Downloads.DONE -> tr("已完成")
        Downloads.FAILED -> tr("失败：%s", task.error)
        else -> tr("排队中")
    }
    val statusColor = when (task.status) {
        Downloads.DONE -> Accent
        Downloads.FAILED -> Danger
        Downloads.DOWNLOADING -> Brand
        else -> TextSub
    }
    val shape = RoundedCornerShape(Radius.md)
    Column(
        Modifier
            .fillMaxWidth()
            .softShadow(shape, 4.dp)
            .clip(shape)
            .background(Surface1)
            .border(1.dp, Line, shape)
            .padding(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(task.title, color = TextMain, fontSize = AppType.section, fontWeight = FontWeight.Medium,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(2.dp))
                Text(task.epName, color = TextSub, fontSize = AppType.sub, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.width(8.dp))
            Text(statusText, color = statusColor, fontSize = AppType.sub)
        }
        Spacer(Modifier.height(10.dp))
        LinearProgressIndicator(
            progress = { if (task.status == Downloads.DONE) 1f else pct },
            modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(50)),
            color = Brand,
            trackColor = Surface2
        )
        Spacer(Modifier.height(4.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            when (task.status) {
                Downloads.DOWNLOADING -> TextButtonSmall(tr("暂停")) { Downloads.pause(task.id) }
                Downloads.PAUSED -> {
                    TextButtonSmall(tr("继续")) { Downloads.resume(task.id) }
                    TextButtonSmall(tr("重试")) { Downloads.retry(task.id) }
                }
                Downloads.FAILED -> {
                    TextButtonSmall(tr("重试")) { Downloads.retry(task.id) }
                }
                else -> {}
            }
            if (task.status == Downloads.DONE && task.exists) {
                TextButtonSmall(tr("播放")) { onPlayLocal(task.localFile.absolutePath, task.title + " " + task.epName) }
            }
            Spacer(Modifier.weight(1f))
            TextButtonSmall(tr("删除"), onDelete)
        }
    }
}
