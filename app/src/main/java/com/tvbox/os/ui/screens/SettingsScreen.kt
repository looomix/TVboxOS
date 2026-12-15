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
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.tvbox.os.BuildConfig
import com.tvbox.os.data.AppConfig
import com.tvbox.os.data.Epg
import com.tvbox.os.data.PlaybackCache
import com.tvbox.os.data.PlaybackLog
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
import com.tvbox.os.ui.theme.Palette
import com.tvbox.os.ui.theme.Surface1
import com.tvbox.os.ui.theme.Surface2
import com.tvbox.os.ui.theme.TextMain
import com.tvbox.os.ui.theme.TextSub
import com.tvbox.os.util.Crash
import com.tvbox.os.util.LanConfigServer
import com.tvbox.os.util.Qr
import com.tvbox.os.util.deviceName
import com.tvbox.os.util.localIpAddress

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
    var themeMode by remember { mutableStateOf(Store.theme) }
    var dnsMode by remember { mutableStateOf(Store.dnsMode) }
    var dnsCustom by remember { mutableStateOf(Store.dnsCustom) }
    var incognito by remember { mutableStateOf(Store.incognito) }
    var epgOffset by remember { mutableStateOf(Store.epgOffsetMin) }
    var epgAuto by remember { mutableStateOf(Store.epgAutoRefresh) }
    var kernel by remember { mutableStateOf(Store.playerKernel) }
    var tmdbEnabled by remember { mutableStateOf(Store.tmdbEnabled) }
    var tmdbBearer by remember { mutableStateOf(Store.tmdbBearerOverride) }
    var lang by remember { mutableStateOf(Store.language) }
    var graphicSubs by remember { mutableStateOf(Store.graphicSubs) }
    var multiMax by remember { mutableStateOf(Store.multiViewMax) }
    var autoSkipIntro by remember { mutableStateOf(Store.autoSkipIntro) }
    var hwDecFallback by remember { mutableStateOf(Store.hwDecFallback) }
    var liveAutoSwitch by remember { mutableStateOf(Store.liveAutoSwitch) }
    // 播放稳定性
    var bufferProfile by remember { mutableStateOf(Store.bufferProfile) }
    var exoCacheMb by remember { mutableStateOf(Store.exoCacheMb) }
    var retryLimit by remember { mutableStateOf(Store.playbackRetryLimit) }
    var switchLimit by remember { mutableStateOf(Store.sourceSwitchLimit) }
    var preloadNext by remember { mutableStateOf(Store.preloadNext) }
    var wifiLock by remember { mutableStateOf(Store.wifiLock) }
    var netResume by remember { mutableStateOf(Store.netAutoResume) }
    var exoCacheText by remember { mutableStateOf("占用计算中…") }
    var cacheText by remember { mutableStateOf("占用计算中…") }
    val ctx = LocalContext.current
    var crashText by remember { mutableStateOf(Crash.read(ctx)) }
    var showCrash by remember { mutableStateOf(false) }
    var clearing by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        val mb = withContext(Dispatchers.IO) { Store.cacheSize() / 1024f / 1024f }
        cacheText = "占用 ${"%.1f".format(mb)} MB"
        val used = withContext(Dispatchers.IO) {
            PlaybackCache.get(ctx)
            PlaybackCache.usedBytes()
        }
        exoCacheText = "已用 ${"%.1f".format(used / 1024f / 1024f)} MB"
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
                        scope.launch {
                            busy = true
                            val err = Repo.loadFromText(clip.getText()?.text.orEmpty())
                            busy = false
                            if (err == null) { say("已从剪贴板导入"); onReload() } else say(err, false)
                        }
                    }
                }
                Hint(
                    "当前：${config.playableSites.size} 个站点 · ${config.lives.size} 个直播源" +
                        (if (config.unsupportedCount > 0) " · ${config.unsupportedCount} 个 JS 站点不支持" else "")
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
                }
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
                Hint("直播页「节目单」按今明两天、频道 × 时间轴展示，带当前时间线。支持 .xml 与 .gz 压缩包。")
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

            Panel("增强功能（对标 FongMi，按需开启）") {
                Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Pill("自动跳过片头片尾", autoSkipIntro) {
                        autoSkipIntro = !autoSkipIntro; Store.autoSkipIntro = autoSkipIntro
                    }
                    Pill("硬解失败转软解", hwDecFallback) {
                        hwDecFallback = !hwDecFallback; Store.hwDecFallback = hwDecFallback
                    }
                }
                Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Pill("直播失效自动换线", liveAutoSwitch) {
                        liveAutoSwitch = !liveAutoSwitch; Store.liveAutoSwitch = liveAutoSwitch
                    }
                }
                Hint("自动跳过需先在播放器「更多 → 片头片尾」标记；其余开关下次打开播放器生效。")
            }

            Panel("外观主题") {
                Text("界面配色", color = TextSub, fontSize = 11.sp)
                Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Pill("深色", themeMode == 0) {
                        themeMode = 0; Store.theme = 0; Palette.applyTheme(0)
                    }
                    Pill("浅色", themeMode == 1) {
                        themeMode = 1; Store.theme = 1; Palette.applyTheme(1)
                    }
                    Pill("跟随系统", themeMode == 2) {
                        themeMode = 2; Store.theme = 2; Palette.applyTheme(2)
                    }
                }
                Hint("切换后立即生效，重启后保留你的选择。")
            }

            Panel("语言 / Language") {
                Text("界面语言", color = TextSub, fontSize = 11.sp)
                Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Pill("跟随系统", lang == 0) { lang = 0; com.tvbox.os.util.L10n.setLanguage(0); say("已切换语言") }
                    Pill("简体中文", lang == 1) { lang = 1; com.tvbox.os.util.L10n.setLanguage(1); say("已切换语言") }
                    Pill("English", lang == 2) { lang = 2; com.tvbox.os.util.L10n.setLanguage(2); say("Language switched") }
                    Pill("العربية", lang == 3) { lang = 3; com.tvbox.os.util.L10n.setLanguage(3); say("تم تبديل اللغة") }
                }
                Hint("阿拉伯语会从右向左排列布局；导航与常用文案已本地化，其余文案逐步翻译。")
            }

            Panel("字幕与图形字幕") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("图形字幕优先（PGS / VobSub）", color = TextMain, fontSize = 12.sp, modifier = Modifier.weight(1f))
                    Pill(if (graphicSubs) "已开启" else "已关闭", graphicSubs) {
                        graphicSubs = !graphicSubs; Store.graphicSubs = graphicSubs
                    }
                }
                Hint("开启后 mpv 内核自动加载内封 PGS / VobSub / DVD 图形字幕；播放页「字幕」按钮可手动切换轨道。需先用 mpv 内核。")
            }

            Panel("多画面") {
                Text("同时播放的路数", color = TextSub, fontSize = 11.sp)
                Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Pill("2 路", multiMax == 2) { multiMax = 2; Store.multiViewMax = 2 }
                    Pill("3 路", multiMax == 3) { multiMax = 3; Store.multiViewMax = 3 }
                    Pill("4 路", multiMax == 4) { multiMax = 4; Store.multiViewMax = 4 }
                }
                Hint("直播页点「多画面」同屏看多个频道、点击某路切换声音。路数越多越吃带宽与解码，弱网可调低。")
            }

            Panel("DNS / DoH") {
                Text("DNS 模式（重启应用生效）", color = TextSub, fontSize = 11.sp)
                Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Pill("系统", dnsMode == 0) { dnsMode = 0; Store.dnsMode = 0 }
                    Pill("Google", dnsMode == 1) { dnsMode = 1; Store.dnsMode = 1 }
                    Pill("Cloudflare", dnsMode == 2) { dnsMode = 2; Store.dnsMode = 2 }
                    Pill("Quad9", dnsMode == 3) { dnsMode = 3; Store.dnsMode = 3 }
                }
                Field(
                    dnsCustom, { dnsCustom = it.trim() },
                    "自定义 DoH 地址（选填，留空用预设）",
                    singleLine = true, textSize = 12
                )
                Row(Modifier.padding(top = 8.dp)) {
                    TextButtonSmall("保存 DNS 设置") {
                        Store.dnsCustom = dnsCustom
                        say("DNS 已保存，重启应用后生效")
                    }
                }
                Hint("部分运营商会劫持 DNS 导致接口/直播源解析失败；DoH 走 HTTPS 查询可绕过劫持。")
            }

            Panel("节目单（EPG）高级") {
                Text("时区偏移（分钟）", color = TextSub, fontSize = 11.sp)
                Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Pill("0（UTC）", epgOffset == 0) { epgOffset = 0; Store.epgOffsetMin = 0 }
                    Pill("+480（北京）", epgOffset == 480) { epgOffset = 480; Store.epgOffsetMin = 480 }
                    Pill("+540（东京）", epgOffset == 540) { epgOffset = 540; Store.epgOffsetMin = 540 }
                }
                Row(Modifier.padding(top = 10.dp)) {
                    Pill("自动刷新节目单", epgAuto) {
                        epgAuto = !epgAuto; Store.epgAutoRefresh = epgAuto
                    }
                }
                Hint(Store.epgFetchedAt.let { t ->
                    if (t > 0) "上次拉取：" + java.text.SimpleDateFormat("MM-dd HH:mm", java.util.Locale.US).format(java.util.Date(t))
                    else "尚未拉取节目单"
                } + "。XMLTV 时间通常按 UTC 标注，选 +480 可对齐北京时间。")
            }

            Panel("播放体验") {
                Text("播放器内核", color = TextMain, fontSize = 12.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Pill("ExoPlayer（硬解优先）", kernel == 0) {
                        kernel = 0; Store.playerKernel = 0
                    }
                    Pill("mpv（兼容内核）", kernel == 1) {
                        if (Store.mpvAvailable) { kernel = 1; Store.playerKernel = 1 }
                        else say(
                            if (Store.mpvNativeBroken) "本机 mpv 原生库加载失败，已使用 ExoPlayer"
                            else "mpv 需要 Android 8.0 及以上",
                            false
                        )
                    }
                }
                Hint(
                    if (Store.mpvAvailable)
                        "mpv 兼容更多格式（H.265 10bit / AV1 / RTSP），默认硬解，播放页可随时切换；默认 ExoPlayer 更省电。"
                    else if (Store.mpvNativeBroken)
                        "mpv 原生库在本机加载失败，已自动使用 ExoPlayer；RTMP/RTSP 源也会优先走 Exo 可用路径。"
                    else "当前系统版本低于 Android 8.0，mpv 不可用，已自动使用 ExoPlayer。"
                )
            }

            Panel("播放稳定性") {
                Text("缓冲档（网络抖动时切「稳定」）", color = TextMain, fontSize = 12.sp)
                Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Pill("省流", bufferProfile == 0) { bufferProfile = 0; Store.bufferProfile = 0 }
                    Pill("标准", bufferProfile == 1) { bufferProfile = 1; Store.bufferProfile = 1 }
                    Pill("稳定", bufferProfile == 2) { bufferProfile = 2; Store.bufferProfile = 2 }
                }
                Hint("省流：1.5s/10s；标准：15s/30s；稳定：30s/120s。直播仍可在直播设置里单独开低延迟。")

                Spacer(Modifier.height(12.dp))
                Text("点播磁盘缓存 · $exoCacheText", color = TextMain, fontSize = 12.sp)
                Row(
                    Modifier.padding(top = 8.dp).horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(0 to "关闭", 256 to "256MB", 512 to "512MB", 1024 to "1GB", 2048 to "2GB").forEach { (mb, label) ->
                        Pill(label, exoCacheMb == mb) {
                            exoCacheMb = mb
                            Store.exoCacheMb = mb
                            say(if (mb == 0) "已关闭点播缓存（立即生效）" else "缓存上限 $label，重启应用后生效")
                        }
                    }
                    TextButtonSmall("清理") {
                        // 删除缓存文件是磁盘操作，放主线程会卡住设置页
                        scope.launch {
                            val used = withContext(Dispatchers.IO) {
                                PlaybackCache.get(ctx)
                                PlaybackCache.clear()
                                PlaybackCache.usedBytes()
                            }
                            exoCacheText = "已用 ${"%.1f".format(used / 1024f / 1024f)} MB"
                            say("点播缓存已清空")
                        }
                    }
                }
                Hint("缓存只存点播，不存直播；回拖、重播、切回同一集可直接读本地。")

                Spacer(Modifier.height(12.dp))
                Text("同源重试次数", color = TextMain, fontSize = 12.sp)
                Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(0, 1, 2, 3).forEach { n ->
                        Pill("$n 次", retryLimit == n) { retryLimit = n; Store.playbackRetryLimit = n }
                    }
                }
                Text("换源次数", color = TextMain, fontSize = 12.sp, modifier = Modifier.padding(top = 10.dp))
                Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(1, 2, 3).forEach { n ->
                        Pill("$n 条", switchLimit == n) { switchLimit = n; Store.sourceSwitchLimit = n }
                    }
                }
                Hint("网络类先原地重连；仍失败才换线路，换源会保留当前进度。解码失败会先尝试切 mpv 内核。")

                Row(
                    Modifier.padding(top = 12.dp).fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Pill(if (preloadNext) "下一集预取：开" else "下一集预取：关", preloadNext) {
                        preloadNext = !preloadNext; Store.preloadNext = preloadNext
                    }
                    Pill(if (wifiLock) "WiFi 保持：开" else "WiFi 保持：关", wifiLock) {
                        wifiLock = !wifiLock; Store.wifiLock = wifiLock
                    }
                    Pill(if (netResume) "断网恢复：开" else "断网恢复：关", netResume) {
                        netResume = !netResume; Store.netAutoResume = netResume
                    }
                }
                Hint("预取只对直链、只在非计费网络生效，最多预取 32MB。")

                Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButtonSmall("导出播放日志") {
                        scope.launch {
                            val file = withContext(Dispatchers.IO) { PlaybackLog.export(ctx) }
                            if (file != null) say("已导出：${file.absolutePath}")
                            else say("没有可导出的日志或存储不可用", false)
                        }
                    }
                    TextButtonSmall("清空日志") { PlaybackLog.clear(); say("播放日志已清空") }
                }
                Hint("日志只记 host + path，不含 URL 参数，可安全发给开发者排查。")
            }

            Panel("TMDB 元数据") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("详情页展示影片资料", color = TextMain, fontSize = 12.sp, modifier = Modifier.weight(1f))
                    Pill(if (tmdbEnabled) "已开启" else "已关闭", tmdbEnabled) {
                        tmdbEnabled = !tmdbEnabled; Store.tmdbEnabled = tmdbEnabled
                    }
                }
                Hint("自动补全海报、评分、类型与简介；无网络或 TMDB 不可用时静默跳过，不影响播放。")
                Spacer(Modifier.height(8.dp))
                Field(tmdbBearer, { tmdbBearer = it.trim() }, "Bearer Token（可选，留空用内置令牌）")
                Row(Modifier.padding(top = 8.dp)) {
                    TextButtonSmall("保存令牌") { Store.tmdbBearerOverride = tmdbBearer; say("TMDB 令牌已保存到本机") }
                    Spacer(Modifier.width(8.dp))
                    TextButtonSmall("清除") { tmdbBearer = ""; Store.tmdbBearerOverride = ""; say("已清除，改用内置令牌") }
                }
                Hint("令牌仅保存在本设备，不会上传；源码提交到 GitHub 时不包含任何密钥。")
            }

            Panel("隐私") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("无痕模式", color = TextMain, fontSize = 12.sp, modifier = Modifier.weight(1f))
                    Pill(if (incognito) "已开启" else "已关闭", incognito) {
                        incognito = !incognito; Store.incognito = incognito
                    }
                }
                Hint("无痕模式下不写入观看历史、收藏与搜索记录；已存在的数据不会被删除。")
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
    var testing by remember { mutableStateOf(false) }
    var testDone by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text("关闭") } },
        title = { Text("站点管理", color = TextMain) },
        text = {
            Column(Modifier.heightIn(max = 430.dp).verticalScroll(rememberScrollState())) {
                Row(
                    Modifier.fillMaxWidth().padding(bottom = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButtonSmall(if (testing) "测速中…" else "测速全部站点") {
                        if (testing) return@TextButtonSmall
                        testing = true
                        scope.launch {
                            val sites = config.playableSites
                            // 并发测速：同时发起，取响应耗时，超时算失败
                            val jobs = sites.map { s ->
                                async(Dispatchers.IO) {
                                    val t0 = System.currentTimeMillis()
                                    val ok = kotlinx.coroutines.withTimeoutOrNull(6000) {
                                        runCatching { com.tvbox.os.data.CmsApi.categories(s) }.isSuccess
                                    } ?: false
                                    val ms = System.currentTimeMillis() - t0
                                    if (ok) Store.setSiteLatency(s.key, ms)
                                    else Store.setSiteLatency(s.key, -1)
                                }
                            }
                            jobs.forEach { it.join() }
                            testing = false
                            testDone = true
                            tick += 1
                        }
                    }
                    if (testDone) Text("测速完成，按延迟排序", color = Accent, fontSize = 11.sp)
                }
                val latencies = remember(tick) { Store.siteLatency() }
                val sorted = remember(tick) {
                    config.playableSites.sortedWith(
                        compareBy<com.tvbox.os.data.Site> { s ->
                            val ms = latencies[s.key]?.toLongOrNull() ?: Long.MAX_VALUE
                            if (ms < 0) Long.MAX_VALUE else ms
                        }.thenBy { it.name }
                    )
                }
                sorted.forEach { site ->
                    val pinned = remember(tick, site.key) { site.key in Store.pinnedSites() }
                    val hidden = remember(tick, site.key) { Store.isSiteHidden(site.key) }
                    val latency = latencies[site.key]?.toLongOrNull()
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                site.name,
                                color = if (hidden) TextSub else TextMain,
                                fontSize = 12.sp,
                                maxLines = 1
                            )
                            if (latency != null) {
                                Text(
                                    if (latency < 0) "超时/失败" else "响应 $latency ms",
                                    color = if (latency in 0..1500) Accent else TextSub,
                                    fontSize = 10.sp
                                )
                            }
                        }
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
    val scope = rememberCoroutineScope()
    // 让 NanoHTTPD 自己挑空闲端口，先 freePort() 再 bind 中间会有被抢占的窗口
    val server = remember { LanConfigServer(port = 0) }
    var port by remember { mutableStateOf(0) }
    // 端口要等服务真正起来才知道：NanoHTTPD.start() 在后台线程 bind，listeningPort 此刻还不可靠
    val url = if (ip != null && port > 0) server.urlFor(ip, port) else ""
    val qr = remember(url) { if (url.isBlank()) null else Qr.bitmap(url, 480) }

    DisposableEffect(Unit) {
        server.onSubmit = { onSubmit(it) }
        server.current = { current }
        val started = runCatching { server.start() }.isSuccess
        if (started) {
            // 用协程轮询，不能 Thread.sleep 阻塞主线程（原先会让对话框卡 2 秒）
            scope.launch {
                val deadline = System.currentTimeMillis() + 2000
                while (server.listeningPort <= 0 && System.currentTimeMillis() < deadline) {
                    kotlinx.coroutines.delay(50)
                }
                port = server.listeningPort
            }
        }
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
                    scope.launch {
                        busy = true
                        msg = Repo.loadFromText(clip.getText()?.text.orEmpty())
                        busy = false
                    }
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
                        scope.launch {
                            val err = Repo.loadFromText(json.toString())
                            msg = err
                            // 记到 extraLive：以后换成普通接口时这条直播源不会被覆盖掉
                            if (err == null) runCatching { Store.extraLive = liveUrl }
                        }
                    } else msg = "先填一个以 http 开头的直播源地址"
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
