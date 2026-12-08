package com.tvbox.os.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tvbox.os.data.AppConfig
import com.tvbox.os.data.Epg
import com.tvbox.os.data.Repo
import com.tvbox.os.data.Store
import com.tvbox.os.ui.TextButtonSmall
import com.tvbox.os.ui.TopBar
import com.tvbox.os.ui.theme.Bg
import com.tvbox.os.ui.theme.Brand
import com.tvbox.os.ui.theme.Line
import com.tvbox.os.ui.theme.Surface1
import com.tvbox.os.ui.theme.TextMain
import com.tvbox.os.ui.theme.TextSub
import com.tvbox.os.util.LanConfigServer
import com.tvbox.os.util.Qr
import com.tvbox.os.util.deviceName
import com.tvbox.os.util.localIpAddress
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(config: AppConfig, onBack: () -> Unit, onReload: () -> Unit) {
    val ctx = LocalContext.current
    val clip = LocalClipboardManager.current
    val scope = rememberCoroutineScope()

    var url by remember { mutableStateOf(Store.configUrl) }
    var extraLive by remember { mutableStateOf(Store.extraLive) }
    var epg by remember { mutableStateOf(Store.epgUrl) }
    var ua by remember { mutableStateOf(Store.userAgent) }
    var msg by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var showLan by remember { mutableStateOf(false) }
    var cacheText by remember { mutableStateOf("缓存 ${"%.1f".format(Store.cacheSize() / 1024f / 1024f)} MB") }

    Column(Modifier.fillMaxSize()) {
        TopBar("设置", onBack)
        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp)
        ) {
            SectionLabel("配置接口")
            OutlinedTextField(
                value = url,
                onValueChange = { url = it.trim() },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text("TVBox JSON 接口地址") },
                textStyle = androidx.compose.ui.text.TextStyle(color = TextMain, fontSize = 13.sp)
            )
            Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButtonSmall(if (busy) "加载中…" else "保存并重新加载") {
                    if (busy) return@TextButtonSmall
                    scope.launch {
                        busy = true
                        msg = null
                        val ok = Repo.loadFromUrl(url)
                        busy = false
                        if (ok) {
                            msg = "加载成功：${Repo.config?.playableSites?.size ?: 0} 个站点"
                            onReload()
                        } else {
                            msg = Repo.error ?: "加载失败"
                        }
                    }
                }
                TextButtonSmall("粘贴剪贴板 JSON") {
                    val text = clip.getText()?.text.orEmpty()
                    val err = Repo.loadFromText(text)
                    msg = if (err == null) "已从剪贴板导入" else err
                }
            }
            msg?.let {
                Text(
                    it,
                    modifier = Modifier.padding(top = 8.dp),
                    color = if (it.contains("成功") || it.contains("导入")) Color(0xFF57C3A7) else Color(0xFFFF6B6B),
                    fontSize = 12.sp
                )
            }
            Text(
                "当前：${config.playableSites.size} 个站点 · ${config.lives.size} 个直播源" +
                    if (config.unsupportedCount > 0) " · ${config.unsupportedCount} 个 JS 站点不支持" else "",
                color = TextSub, fontSize = 11.sp, modifier = Modifier.padding(top = 6.dp)
            )

            SectionLabel("直播源")
            OutlinedTextField(
                value = extraLive,
                onValueChange = { extraLive = it },
                modifier = Modifier.fillMaxWidth().height(96.dp),
                label = { Text("补充直播源，每行一个 m3u / txt 地址") },
                textStyle = androidx.compose.ui.text.TextStyle(color = TextMain, fontSize = 12.sp)
            )
            Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButtonSmall("保存直播源") {
                    Store.extraLive = extraLive
                    msg = "已保存，回到直播页刷新即可"
                }
            }

            SectionLabel("节目单（EPG）")
            OutlinedTextField(
                value = epg,
                onValueChange = { epg = it.trim() },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text("XMLTV 地址（选填）") },
                textStyle = androidx.compose.ui.text.TextStyle(color = TextMain, fontSize = 13.sp)
            )
            Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButtonSmall("保存并拉取") {
                    Store.epgUrl = epg
                    scope.launch {
                        val ok = runCatching { Epg.load(epg, true) }.getOrDefault(false)
                        msg = if (ok) "节目单已加载" else "节目单没拉到，检查地址"
                    }
                }
            }

            SectionLabel("网络")
            OutlinedTextField(
                value = ua,
                onValueChange = { ua = it },
                modifier = Modifier.fillMaxWidth().height(84.dp),
                label = { Text("请求 User-Agent") },
                textStyle = androidx.compose.ui.text.TextStyle(color = TextMain, fontSize = 11.sp)
            )
            Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButtonSmall("保存 UA") {
                    Store.userAgent = ua.trim().ifBlank { Store.DEFAULT_UA }
                    msg = "UA 已保存"
                }
                TextButtonSmall("恢复默认") {
                    ua = Store.DEFAULT_UA
                    Store.userAgent = ua
                }
            }

            SectionLabel("用手机配置电视（推荐）")
            Text(
                "电视上点开下面这个按钮，会出现一个二维码。手机扫码后在网页里填接口地址，电视立刻生效——省得用遥控器一个字母一个字母敲。",
                color = TextSub, fontSize = 12.sp, lineHeight = 18.sp
            )
            Row(Modifier.padding(top = 10.dp)) {
                TextButtonSmall("打开手机配置页") { showLan = true }
            }

            SectionLabel("存储")
            Text(cacheText, color = TextSub, fontSize = 12.sp)
            Row(Modifier.padding(top = 10.dp)) {
                TextButtonSmall("清理缓存与历史") {
                    val n = Store.clearCache()
                    cacheText = "缓存 0.0 MB"
                    msg = "已清理 $n 项本地数据（设置保留）"
                }
            }

            SectionLabel("关于")
            Text(
                "TVbox OS · v1.0.0\n" +
                    "开源（GPL-3.0），只提供播放能力，不含任何影视内容与直播源。\n" +
                    "支持：TVBox 单仓 / 多仓 JSON 接口、XML/JSON CMS 站点、m3u/txt 直播源、XMLTV 节目单。\n" +
                    "暂不支持：JS/JAR 爬虫站点（type=3）、WebView 嗅探解析（parse type=0）。\n" +
                    "设备：${deviceName()}",
                color = TextSub, fontSize = 11.sp, lineHeight = 17.sp
            )
            Spacer(Modifier.height(40.dp))
        }
    }

    if (showLan) {
        LanDialog(
            current = Store.configUrl,
            onSubmit = { newUrl ->
                Store.configUrl = newUrl
                scope.launch {
                    val ok = Repo.reload()
                    msg = if (ok) "手机推送的接口已生效" else (Repo.error ?: "推送的接口加载失败")
                    if (ok) onReload()
                }
            },
            onDismiss = { showLan = false }
        )
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text,
        modifier = Modifier.padding(top = 22.dp, bottom = 8.dp),
        color = Brand, fontSize = 13.sp, fontWeight = FontWeight.SemiBold
    )
}

@Composable
private fun LanDialog(current: String, onSubmit: (String) -> Unit, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val ip = remember { localIpAddress(ctx) }
    val url = if (ip != null) "http://$ip:8899" else ""
    val qr = remember(url) { if (url.isBlank()) null else Qr.bitmap(url, 480) }
    val server = remember { LanConfigServer() }

    DisposableEffect(Unit) {
        server.onSubmit = { onSubmit(it) }
        server.current = { current }
        runCatching { server.start() }
        onDispose { runCatching { server.stop() } }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text("关闭") } },
        title = { Text("手机扫码配置", color = TextMain) },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                if (qr != null) {
                    Image(
                        bitmap = qr.asImageBitmap(),
                        contentDescription = "配置二维码",
                        modifier = Modifier.size(220.dp)
                    )
                    Text(url, color = TextMain, fontSize = 13.sp, modifier = Modifier.padding(top = 10.dp))
                    Text(
                        "手机和电视连同一个 WiFi，扫码打开网页，填接口地址即可。",
                        color = TextSub, fontSize = 11.sp, modifier = Modifier.padding(top = 8.dp)
                    )
                } else {
                    Text("没拿到局域网 IP，请确认电视已连 WiFi/网线", color = Color(0xFFFF6B6B), fontSize = 12.sp)
                }
            }
        },
        containerColor = Surface1
    )
}

@Composable
fun OnboardingScreen(tv: Boolean) {
    val clip = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    var url by remember { mutableStateOf(Store.configUrl) }
    var liveUrl by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf<String?>(null) }

    Box(Modifier.fillMaxSize().background(Bg), contentAlignment = Alignment.Center) {
        Column(
            if (tv) Modifier.width(720.dp) else Modifier.fillMaxWidth().padding(20.dp)
        ) {
            Text("TVbox OS", color = Brand, fontSize = 28.sp, fontWeight = FontWeight.Bold)
            Text(
                "一个空壳。导入接口后才有内容。",
                color = TextMain, fontSize = 15.sp, modifier = Modifier.padding(top = 6.dp)
            )
            Text(
                "支持 TVBox 单仓 / 多仓 JSON 接口，自带 m3u / txt 直播与 EPG 节目单。\n" +
                    "本应用不提供任何影视资源，请使用你有权访问的源。",
                color = TextSub, fontSize = 12.sp, lineHeight = 18.sp,
                modifier = Modifier.padding(top = 14.dp)
            )

            OutlinedTextField(
                value = url,
                onValueChange = { url = it.trim() },
                modifier = Modifier.fillMaxWidth().padding(top = 18.dp),
                singleLine = true,
                label = { Text("接口地址（JSON）") },
                textStyle = androidx.compose.ui.text.TextStyle(color = TextMain, fontSize = 13.sp)
            )
            Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TextButtonSmall(if (busy) "加载中…" else "加载接口") {
                    if (busy) return@TextButtonSmall
                    scope.launch {
                        busy = true
                        msg = null
                        val ok = Repo.loadFromUrl(url)
                        busy = false
                        if (!ok) msg = Repo.error
                    }
                }
                TextButtonSmall("粘贴剪贴板 JSON") {
                    val text = clip.getText()?.text.orEmpty()
                    msg = Repo.loadFromText(text)
                }
            }

            Text("或者，先只放一个直播源", color = TextSub, fontSize = 12.sp, modifier = Modifier.padding(top = 22.dp))
            OutlinedTextField(
                value = liveUrl,
                onValueChange = { liveUrl = it.trim() },
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                singleLine = true,
                label = { Text("m3u / txt 直播源地址") },
                textStyle = androidx.compose.ui.text.TextStyle(color = TextMain, fontSize = 13.sp)
            )
            Row(Modifier.padding(top = 10.dp)) {
                TextButtonSmall("只看直播") {
                    if (liveUrl.startsWith("http")) {
                        val json = """{"lives":[{"name":"默认直播源","url":"$liveUrl"}]}"""
                        msg = Repo.loadFromText(json)
                    } else {
                        msg = "先填一个以 http 开头的直播源地址"
                    }
                }
            }

            msg?.let {
                Text(
                    it,
                    color = Color(0xFFFF6B6B), fontSize = 12.sp,
                    modifier = Modifier.padding(top = 10.dp)
                )
            }

            if (busy) {
                Row(Modifier.padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(color = Brand, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("正在拉取接口…", color = TextSub, fontSize = 12.sp)
                }
            }
        }
    }
}
