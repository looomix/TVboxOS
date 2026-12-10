package com.tvbox.os.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.tvbox.os.BuildConfig
import com.tvbox.os.data.AppConfig
import com.tvbox.os.data.Epg
import com.tvbox.os.data.Repo
import com.tvbox.os.data.Store
import com.tvbox.os.ui.Panel
import com.tvbox.os.ui.Pill
import com.tvbox.os.ui.TextButtonSmall
import com.tvbox.os.ui.TopBar
import com.tvbox.os.ui.theme.Accent
import com.tvbox.os.ui.theme.Bg
import com.tvbox.os.ui.theme.Brand
import com.tvbox.os.ui.theme.Danger
import com.tvbox.os.ui.theme.Line
import com.tvbox.os.ui.theme.Surface1
import com.tvbox.os.ui.theme.Surface2
import com.tvbox.os.ui.theme.TextMain
import com.tvbox.os.ui.theme.TextSub
import com.tvbox.os.util.Crash
import com.tvbox.os.util.LanConfigServer
import com.tvbox.os.util.Qr
import com.tvbox.os.util.deviceName
import com.tvbox.os.util.localIpAddress
import kotlinx.coroutines.launch

private const val DEMO_LIVE = "https://iptv-org.github.io/iptv/countries/cn.m3u"

@Composable
private fun Field(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    singleLine: Boolean = true,
    textSize: Int = 13
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.fillMaxWidth(),
        singleLine = singleLine,
        label = { Text(label, fontSize = 11.sp) },
        shape = RoundedCornerShape(10.dp),
        textStyle = TextStyle(color = TextMain, fontSize = textSize.sp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = Brand,
            unfocusedBorderColor = Line,
            focusedLabelColor = TextSub,
            unfocusedLabelColor = TextSub,
            cursorColor = Brand,
            focusedTextColor = TextMain,
            unfocusedTextColor = TextMain
        )
    )
}

@Composable
private fun Hint(text: String, color: Color = TextSub) {
    Text(text, color = color, fontSize = 11.sp, lineHeight = 17.sp, modifier = Modifier.padding(top = 8.dp))
}

@Composable
fun SettingsScreen(config: AppConfig, onBack: () -> Unit, onReload: () -> Unit) {
    val clip = LocalClipboardManager.current
    val scope = rememberCoroutineScope()

    var url by remember { mutableStateOf(Store.configUrl) }
    var extraLive by remember { mutableStateOf(Store.extraLive) }
    var epg by remember { mutableStateOf(Store.epgUrl) }
    var ua by remember { mutableStateOf(Store.userAgent) }
    var msg by remember { mutableStateOf<String?>(null) }
    var msgOk by remember { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }
    var showLan by remember { mutableStateOf(false) }
    var showSites by remember { mutableStateOf(false) }
    var bufferMode by remember { mutableStateOf(Store.liveBuffer) }
    var showHistory by remember { mutableStateOf(Store.homeHistory) }
    var showSitesHome by remember { mutableStateOf(Store.homeSites) }
    var autoUpdate by remember { mutableStateOf(Store.autoUpdate) }
    var cacheText by remember { mutableStateOf("占用计算中…") }
    val ctx = LocalContext.current
    var crashText by remember { mutableStateOf(Crash.read(ctx)) }
    var showCrash by remember { mutableStateOf(false) }
    var clearing by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        val mb = withContext(Dispatchers.IO) { Store.cacheSize() / 1024f / 1024f }
        cacheText = "占用 ${"%.1f".format(mb)} MB"
    }

    fun say(text: String, ok: Boolean = true) {
        msg = text
        msgOk = ok
    }

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        TopBar("设置", onBack)
        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 30.dp)
        ) {
            Panel("配置接口") {
                Field(url, { url = it.trim() }, "TVBox JSON 接口地址")
                Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButtonSmall(if (busy) "加载中…" else "保存并加载") {
                        if (busy) return@TextButtonSmall
                        scope.launch {
                            busy = true
                            val ok = Repo.loadFromUrl(url)
                            busy = false
                            if (ok) {
                                say("加载成功：${Repo.config?.playableSites?.size ?: 0} 个站点")
                                onReload()
                            } else say(Repo.error ?: "加载失败", false)
                        }
                    }
                    TextButtonSmall("粘贴剪贴板 JSON") {
                        val err = Repo.loadFromText(clip.getText()?.text.orEmpty())
                        if (err == null) { say("已从剪贴板导入"); onReload() } else say(err, false)
                    }
                }
                Hint(
                    "当前：${config.playableSites.size} 个站点 · ${config.lives.size} 个直播源" +
                        if (config.unsupportedCount > 0) " · ${config.unsupportedCount} 个 JS 站点不支持" else ""
                )
            }

            Panel("直播源") {
                Field(
                    extraLive, { extraLive = it },
                    "补充直播源，每行一个 m3u / txt 地址",
                    singleLine = false, textSize = 12
                )
                Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButtonSmall("保存") {
                        Store.extraLive = extraLive
                        say("已保存，回直播页刷新即可")
                    }
                    TextButtonSmall("添加演示源") {
                        if (extraLive.contains(DEMO_LIVE)) {
                            say("已经加过了", false)
                        } else {
                            extraLive = listOf(extraLive.trim(), DEMO_LIVE).filter { it.isNotBlank() }.joinToString("\n")
                            Store.extraLive = extraLive
                            say("已添加 iptv-org 公开直播源")
                        }
                    }
                }
                Hint("演示源为 iptv-org 开源频道列表，仅用于验证播放链路。")
            }

            Panel("节目单（EPG）") {
                Field(epg, { epg = it.trim() }, "XMLTV 地址（选填）")
                Row(Modifier.padding(top = 12.dp)) {
                    TextButtonSmall("保存并拉取") {
                        Store.epgUrl = epg
                        scope.launch {
                            val ok = runCatching { Epg.load(epg, true) }.getOrDefault(false)
                            say(if (ok) "节目单已加载" else "节目单没拉到，检查地址", ok)
                        }
                    }
                }
                Hint("直播页「节目单」按今明两天、频道 × 时间轴展示，带当前时间线。")
            }

            Panel("网络") {
                Field(ua, { ua = it }, "请求 User-Agent", singleLine = false, textSize = 11)
                Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButtonSmall("保存") {
                        Store.userAgent = ua.trim().ifBlank { Store.DEFAULT_UA }
                        say("UA 已保存")
                    }
                    TextButtonSmall("恢复默认") {
                        ua = Store.DEFAULT_UA
                        Store.userAgent = ua
                    }
                }
            }

            Panel("播放与首页") {
                Text("直播缓冲", color = TextSub, fontSize = 11.sp)
                Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Pill("稳定", bufferMode == 0) { bufferMode = 0; Store.liveBuffer = 0 }
                    Pill("低延迟", bufferMode == 1) { bufferMode = 1; Store.liveBuffer = 1 }
                }
                Hint("低延迟更跟手，弱网更容易卡；下次打开播放器生效。")

                Text("首页模块", color = TextSub, fontSize = 11.sp, modifier = Modifier.padding(top = 14.dp))
                Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Pill("继续观看", showHistory) { showHistory = !showHistory; Store.homeHistory = showHistory }
                    Pill("站点列表", showSitesHome) { showSitesHome = !showSitesHome; Store.homeSites = showSitesHome }
                }
                Hint("关掉后首页更短，数据仍在「我的」里。")

                Text("接口自动更新", color = TextSub, fontSize = 11.sp, modifier = Modifier.padding(top = 14.dp))
                Row(Modifier.padding(top = 8.dp)) {
                    Pill("每天首次启动自动更新", autoUpdate) { autoUpdate = !autoUpdate; Store.autoUpdate = autoUpdate }
                }
                Hint("上次成功更新：" + if (Store.configAt > 0)
                    java.text.SimpleDateFormat("MM-dd HH:mm", java.util.Locale.US).format(java.util.Date(Store.configAt))
                else "从未")
            }

            Panel("站点管理") {
                Text(
                    "置顶站点排在首页最前；隐藏后首页不再展示，但接口里的配置不会被删除。",
                    color = TextSub, fontSize = 12.sp, lineHeight = 18.sp
                )
                Row(Modifier.padding(top = 12.dp)) {
                    TextButtonSmall("打开站点清单") { showSites = true }
                }
                Hint("共 ${config.playableSites.size} 个可用站点")
            }

            Panel("手机配置电视") {
                Text(
                    "电视上打开二维码，手机扫码后在网页里填接口地址，电视立刻生效——不用拿遥控器敲字母。",
                    color = TextSub, fontSize = 12.sp, lineHeight = 18.sp
                )
                Row(Modifier.padding(top = 12.dp)) {
                    TextButtonSmall("打开手机配置页") { showLan = true }
                }
            }

            Panel("备份与迁移") {
                Text(
                    "把设置、收藏、观看记录打包成一段 JSON，换机或重装后可原样恢复。",
                    color = TextSub, fontSize = 12.sp, lineHeight = 18.sp
                )
                Row(
                    Modifier.padding(top = 12.dp).horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TextButtonSmall("备份到剪贴板") {
                        clip.setText(androidx.compose.ui.text.AnnotatedString(Store.exportBackup()))
                        say("已复制备份内容，粘贴到备忘录保存即可")
                    }
                    TextButtonSmall("导出历史 CSV") {
                        clip.setText(androidx.compose.ui.text.AnnotatedString(Store.historyCsv()))
                        say("已复制 CSV，可直接粘进表格")
                    }
                    TextButtonSmall("导出历史 Markdown") {
                        clip.setText(androidx.compose.ui.text.AnnotatedString(Store.historyMarkdown()))
                        say("已复制 Markdown 表格")
                    }
                    TextButtonSmall("从剪贴板恢复") {
                        val text = clip.getText()?.text.orEmpty()
                        if (text.isBlank()) say("剪贴板是空的", false)
                        else runCatching { Store.importBackup(text) }
                            .onSuccess { n -> say("已恢复 $n 条数据"); onReload() }
                            .onFailure { say(it.message ?: "备份格式不对", false) }
                    }
                }
            }

            Panel("运行状态") {
                val failures = Store.siteFailures()
                if (failures.isEmpty()) {
                    Text("本次运行没有站点请求失败。", color = TextSub, fontSize = 12.sp)
                } else {
                    Text(
                        "有 ${failures.size} 个站点请求失败，优先换源或稍后重试：",
                        color = TextMain, fontSize = 12.sp
                    )
                    failures.entries.sortedByDescending { it.value }.take(6).forEach { (key, count) ->
                        Text(
                            "$key · $count 次",
                            color = TextSub, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                }
                Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButtonSmall("清除失败记录") {
                        Store.clearSiteFailures()
                        say("已清除")
                    }
                    if (crashText != null) {
                        TextButtonSmall("查看上次异常") { showCrash = true }
                    }
                }
                Hint("异常只存在本机 files/last_crash.txt，不会上传。")
            }

            Panel("存储") {
                Text(cacheText, color = TextSub, fontSize = 12.sp)
                Row(Modifier.padding(top = 12.dp)) {
                    TextButtonSmall(if (clearing) "清理中…" else "清理图片缓存") {
                        if (clearing) return@TextButtonSmall
                        clearing = true
                        // 缓存文件可能上万，清理和统计都放到 IO 线程，避免主线程 ANR
                        scope.launch {
                            val n = withContext(Dispatchers.IO) { Store.clearCache() }
                            val mb = withContext(Dispatchers.IO) { Store.cacheSize() / 1024f / 1024f }
                            cacheText = "占用 ${"%.1f".format(mb)} MB"
                            clearing = false
                            say("已清理 $n 个缓存文件，收藏、历史、设置都保留")
                        }
                    }
                }
            }

            Panel("关于") {
                Text(
                    "TVbox OS ${BuildConfig.VERSION_NAME.removeSuffix("-tv")} · 开源（MIT）",
                    color = TextMain, fontSize = 13.sp, fontWeight = FontWeight.SemiBold
                )
                Hint(
                    "只提供播放能力，不含任何影视内容与直播源。\n" +
                        "支持：TVBox 单仓 / 多仓 JSON 接口、XML / JSON CMS 站点、m3u / txt 直播源、XMLTV 时间轴、外挂字幕、手机画中画。\n" +
                        "不支持：JS / JAR 爬虫站点、WebView 嗅探解析。\n" +
                        "设备：${deviceName()}"
                )
            }
        }

        msg?.let {
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(Surface1)
                    .padding(horizontal = 18.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.size(6.dp).background(if (msgOk) Accent else Danger, RoundedCornerShape(50)))
                Spacer(Modifier.width(8.dp))
                Text(it, color = if (msgOk) TextMain else Danger, fontSize = 12.sp)
            }
        }
    }

    if (showCrash) {
        AlertDialog(
            onDismissRequest = { showCrash = false },
            confirmButton = {
                TextButton(onClick = { showCrash = false }) { Text("关闭") }
            },
            dismissButton = {
                TextButton(onClick = {
                    Crash.clear(ctx)
                    crashText = null
                    showCrash = false
                }) { Text("清除记录") }
            },
            title = { Text("上次异常", color = TextMain) },
            text = {
                Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
                    Text(crashText.orEmpty(), color = TextSub, fontSize = 11.sp, lineHeight = 16.sp)
                }
            },
            containerColor = Surface1
        )
    }

    if (showSites) {
        SitesDialog(config) { showSites = false }
    }

    if (showLan) {
        LanDialog(
            current = Store.configUrl,
            onSubmit = { newUrl ->
                Store.configUrl = newUrl
                scope.launch {
                    val ok = Repo.reload()
                    say(if (ok) "手机推送的接口已生效" else (Repo.error ?: "推送的接口加载失败"), ok)
                    if (ok) onReload()
                }
            },
            onDismiss = { showLan = false }
        )
    }
}

@Composable
private fun SitesDialog(config: AppConfig, onDismiss: () -> Unit) {
    var tick by remember { mutableStateOf(0) }
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text("关闭") } },
        title = { Text("站点管理", color = TextMain) },
        text = {
            Column(Modifier.heightIn(max = 430.dp).verticalScroll(rememberScrollState())) {
                config.playableSites.forEach { site ->
                    val pinned = remember(tick, site.key) { site.key in Store.pinnedSites() }
                    val hidden = remember(tick, site.key) { Store.isSiteHidden(site.key) }
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            site.name,
                            color = if (hidden) TextSub else TextMain,
                            fontSize = 12.sp,
                            maxLines = 1,
                            modifier = Modifier.weight(1f)
                        )
                        TextButtonSmall(if (pinned) "取消置顶" else "置顶") {
                            Store.togglePinSite(site.key)
                            tick += 1
                        }
                        Spacer(Modifier.width(6.dp))
                        TextButtonSmall(if (hidden) "显示" else "隐藏") {
                            Store.toggleHiddenSite(site.key)
                            tick += 1
                        }
                    }
                }
                if (config.playableSites.isEmpty()) {
                    Text("接口里还没有可用站点", color = TextSub, fontSize = 12.sp)
                }
            }
        },
        containerColor = Surface1
    )
}

@Composable
private fun LanDialog(current: String, onSubmit: (String) -> Unit, onDismiss: () -> Unit) {
    val ip = remember { localIpAddress() }
    val server = remember { LanConfigServer(LanConfigServer.freePort()) }
    var port by remember { mutableStateOf(0) }
    // 端口要等服务真正起来才知道：8899 被占用时 NanoHTTPD 会抛错，二维码不能指向 -1
    val url = if (ip != null && port > 0) server.urlFor(ip, port) else ""
    val qr = remember(url) { if (url.isBlank()) null else Qr.bitmap(url, 480) }

    DisposableEffect(Unit) {
        server.onSubmit = { onSubmit(it) }
        server.current = { current }
        port = runCatching { server.start(); server.listeningPort }.getOrDefault(0)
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
                        modifier = Modifier.size(220.dp).background(Color.White, RoundedCornerShape(8.dp))
                    )
                    Text(url, color = TextMain, fontSize = 13.sp, modifier = Modifier.padding(top = 10.dp))
                    Text(
                        "手机和电视连同一个 WiFi，扫码后可当遥控器、远程输入搜索词、推送接口地址。会话 5 分钟有效。",
                        color = TextSub, fontSize = 11.sp, modifier = Modifier.padding(top = 8.dp)
                    )
                } else {
                    Text("没拿到局域网 IP，请确认电视已连 WiFi / 网线", color = Danger, fontSize = 12.sp)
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

    Box(
        Modifier
            .fillMaxSize()
            .background(Bg)
            .imePadding(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            if (tv) Modifier.width(680.dp)
            else Modifier.fillMaxWidth().padding(22.dp)
        ) {
            com.tvbox.os.ui.BrandMark(46.dp)
            Spacer(Modifier.height(16.dp))
            Text("TVbox OS", color = TextMain, fontSize = 26.sp, fontWeight = FontWeight.Bold)
            Text(
                "一个空壳，导入接口后才有内容。",
                color = TextSub, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp)
            )

            Field(url, { url = it.trim() }, "TVBox JSON 接口地址", Modifier.padding(top = 22.dp))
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
                TextButtonSmall("粘贴 JSON") {
                    msg = Repo.loadFromText(clip.getText()?.text.orEmpty())
                }
            }

            Text("或者先只放一个直播源", color = TextSub, fontSize = 12.sp, modifier = Modifier.padding(top = 26.dp))
            Field(liveUrl, { liveUrl = it.trim() }, "m3u / txt 直播源地址", Modifier.padding(top = 8.dp))
            Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TextButtonSmall("只看直播") {
                    if (liveUrl.startsWith("http")) {
                        val json = org.json.JSONObject()
                            .put("lives", org.json.JSONArray().put(
                                org.json.JSONObject().put("name", "默认直播源").put("url", liveUrl)
                            ))
                        msg = Repo.loadFromText(json.toString())
                    } else msg = "先填一个以 http 开头的直播源地址"
                }
                TextButtonSmall("填入演示源") {
                    liveUrl = DEMO_LIVE
                    msg = "已填入 iptv-org 演示直播源，点「只看直播」加载"
                }
            }

            msg?.let { Text(it, color = Danger, fontSize = 12.sp, modifier = Modifier.padding(top = 10.dp)) }

            if (busy) {
                Row(Modifier.padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(color = Brand, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("正在拉取接口…", color = TextSub, fontSize = 12.sp)
                }
            }

            Text(
                "本应用不提供任何影视资源，请使用你有权访问的源。",
                color = TextSub.copy(alpha = 0.7f), fontSize = 11.sp,
                modifier = Modifier.padding(top = 28.dp)
            )
        }
    }
}
