package com.tvbox.os.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.tvbox.os.BuildConfig
import com.tvbox.os.data.AppConfig
import com.tvbox.os.data.ConfigRepo
import com.tvbox.os.data.Epg
import com.tvbox.os.data.PlaybackCache
import com.tvbox.os.data.PlaybackLog
import com.tvbox.os.data.Repo
import com.tvbox.os.data.Store
import com.tvbox.os.ui.Panel
import com.tvbox.os.ui.SelectRow
import com.tvbox.os.ui.TextButtonSmall
import com.tvbox.os.ui.ToggleRow
import com.tvbox.os.ui.TopBar
import com.tvbox.os.ui.theme.Accent
import com.tvbox.os.ui.theme.AppType
import com.tvbox.os.ui.theme.Brand
import com.tvbox.os.ui.theme.Danger
import com.tvbox.os.ui.theme.Line
import com.tvbox.os.ui.theme.Radius
import com.tvbox.os.ui.theme.Palette
import com.tvbox.os.ui.theme.Surface1
import com.tvbox.os.ui.theme.Surface2
import com.tvbox.os.ui.theme.TextMain
import com.tvbox.os.ui.theme.TextSub
import com.tvbox.os.ui.theme.softShadow
import com.tvbox.os.util.AppLanguage
import com.tvbox.os.util.Crash
import com.tvbox.os.util.L10n
import com.tvbox.os.util.LanConfigServer
import com.tvbox.os.util.Qr
import com.tvbox.os.util.localIpAddress
import com.tvbox.os.util.tr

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
        label = { Text(label, fontSize = AppType.caption) },
        shape = RoundedCornerShape(Radius.sm),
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
    Text(text, color = color, fontSize = AppType.sub, lineHeight = 19.sp, modifier = Modifier.padding(top = 8.dp))
}

/** 关于页的可点击链接行：整行可点，点开用系统浏览器 / 邮件处理 */
@Composable
private fun LinkRow(text: String, url: String) {
    val ctx = LocalContext.current
    val uriHandler = LocalUriHandler.current
    Row(
        Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .background(Surface2, RoundedCornerShape(Radius.sm))
            .border(1.dp, Line, RoundedCornerShape(Radius.sm))
            .clickable {
                runCatching { uriHandler.openUri(url) }.onFailure {
                    android.widget.Toast.makeText(ctx, tr("无法打开链接"), android.widget.Toast.LENGTH_SHORT).show()
                }
            }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text,
            color = Accent,
            fontSize = AppType.body,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Spacer(Modifier.width(8.dp))
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = TextSub, modifier = Modifier.size(18.dp))
    }
}

@OptIn(ExperimentalLayoutApi::class)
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
    var msgTick by remember { mutableStateOf(0) }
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
    // 占用大小存数值，显示时再按当前语言格式化，切换语言后不会残留旧文案
    var cacheMb by remember { mutableStateOf<Float?>(null) }
    var exoUsedMb by remember { mutableStateOf<Float?>(null) }
    val ctx = LocalContext.current
    var crashText by remember { mutableStateOf(Crash.read(ctx)) }
    var showCrash by remember { mutableStateOf(false) }
    var clearing by remember { mutableStateOf(false) }
    // 设置项分组折叠：默认只展开最常用的基础项与运行/关于，其余点开再看
    var gLive by rememberSaveable { mutableStateOf(false) }
    var gPlay by rememberSaveable { mutableStateOf(false) }
    var gData by rememberSaveable { mutableStateOf(false) }
    var gAbout by rememberSaveable { mutableStateOf(true) }
    val safeAt = remember { Crash.safeNoticeAt(ctx) }

    LaunchedEffect(Unit) {
        cacheMb = withContext(Dispatchers.IO) { Store.cacheSize() / 1024f / 1024f }
        exoUsedMb = withContext(Dispatchers.IO) {
            PlaybackCache.get(ctx)
            PlaybackCache.usedBytes() / 1024f / 1024f
        }
    }

    fun say(text: String, ok: Boolean = true) {
        msg = text
        msgOk = ok
        msgTick += 1
    }

    // 提示条 4.5 秒后自动收起：之前会一直挂在页面底部，下次操作时分不清是新提示还是旧提示
    LaunchedEffect(msgTick) {
        if (msg != null) {
            delay(4500)
            msg = null
        }
    }

    // 下拉选项：显示文案跟随当前语言实时生成
    val bufferOptions = listOf("0" to tr("稳定"), "1" to tr("低延迟"))
    val themeOptions = listOf(
        Palette.FOLLOW_SYSTEM.toString() to tr("跟随系统"),
        "0" to tr("深色"),
        "1" to tr("浅色"),
        "3" to tr("极夜黑"),
        "4" to tr("墨绿"),
        "5" to tr("琥珀"),
        "6" to tr("紫罗兰"),
        "7" to tr("晨雾白"),
        "8" to tr("暖阳米")
    )
    val languageOptions = AppLanguage.entries.map { l ->
        l.key to if (l == AppLanguage.SYSTEM) tr("跟随系统") else l.endonym
    }
    val multiOptions = listOf("2" to tr("2 路"), "3" to tr("3 路"), "4" to tr("4 路"))
    val dnsOptions = listOf("0" to tr("系统"), "1" to "Google", "2" to "Cloudflare", "3" to "Quad9")
    val epgOffsetOptions = listOf("0" to tr("0（UTC）"), "480" to tr("+480（北京）"), "540" to tr("+540（东京）"))
    val kernelOptions = listOf("0" to tr("ExoPlayer（硬解优先）"), "1" to tr("mpv（兼容内核）"))
    val bufferProfileOptions = listOf("0" to tr("省流"), "1" to tr("标准"), "2" to tr("稳定"))
    val cacheOptions = listOf(
        "0" to tr("不缓存"), "256" to "256MB", "512" to "512MB", "1024" to "1GB", "2048" to "2GB"
    )
    val retryOptions = listOf(0, 1, 2, 3).map { it.toString() to tr("%s 次", it) }
    val switchOptions = listOf(1, 2, 3).map { it.toString() to tr("%s 条", it) }

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        TopBar(tr("设置"), onBack)
        LazyColumn(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .imePadding(),
            contentPadding = PaddingValues(bottom = 30.dp)
        ) {
            // 核心项常驻顶部：接口、主题、语言、播放与首页
            item(key = "grp:core") {
                Column {
            Panel(tr("配置接口")) {
                Field(url, { url = it.trim() }, tr("TVBox JSON 接口地址"))
                Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButtonSmall(if (busy) tr("加载中…") else tr("保存并加载")) {
                        if (busy) return@TextButtonSmall
                        scope.launch {
                            busy = true
                            val ok = Repo.loadFromUrl(url)
                            busy = false
                            if (ok) {
                                say(tr("加载成功：%s 个站点", Repo.config?.playableSites?.size ?: 0))
                                onReload()
                            } else say(Repo.error ?: tr("加载失败"), false)
                        }
                    }
                    TextButtonSmall(tr("粘贴剪贴板 JSON")) {
                        scope.launch {
                            busy = true
                            val err = Repo.loadFromText(clip.getText()?.text.orEmpty())
                            busy = false
                            if (err == null) { say(tr("已从剪贴板导入")); onReload() } else say(err, false)
                        }
                    }
                }
                Hint(
                    tr("当前：%s 个站点 · %s 个直播源", config.playableSites.size, ConfigRepo.liveSourcesFromConfig(config).size) +
                        (if (config.unsupportedCount > 0) tr(" · %s 个 JS 站点不支持", config.unsupportedCount) else "")
                )
            }

            Panel(tr("外观主题")) {
                SelectRow(
                    label = tr("界面配色"),
                    selectedKey = themeMode.toString(),
                    options = themeOptions,
                    onSelect = { v ->
                        val m = v.toIntOrNull() ?: Palette.FOLLOW_SYSTEM
                        themeMode = m; Store.theme = m; Palette.applyTheme(m)
                    }
                )
                Hint(tr("切换后立即生效，重启后保留你的选择。"))
            }

            Panel(tr("语言")) {
                SelectRow(
                    label = tr("界面语言"),
                    selectedKey = lang,
                    options = languageOptions,
                    onSelect = { key ->
                        lang = key
                        L10n.setLanguage(key)
                        say(tr("已切换语言"))
                    }
                )
                Hint(tr("切换后界面立即刷新，并记住你的选择。"))
            }

            Panel(tr("播放与首页")) {
                SelectRow(
                    label = tr("直播缓冲"),
                    selectedKey = bufferMode.toString(),
                    options = bufferOptions,
                    onSelect = { v ->
                        val m = v.toIntOrNull() ?: 0
                        bufferMode = m; Store.liveBuffer = m
                    }
                )
                Hint(tr("低延迟更跟手，弱网更容易卡；下次打开播放器生效。"))

                Text(tr("首页模块"), color = TextSub, fontSize = AppType.caption, modifier = Modifier.padding(top = 14.dp))
                ToggleRow(tr("继续观看"), showHistory) {
                    showHistory = it; Store.homeHistory = it
                }
                ToggleRow(tr("站点列表"), showSitesHome) {
                    showSitesHome = it; Store.homeSites = it
                }
                Hint(tr("关掉后首页更短，数据仍在「我的」里。"))

                Text(tr("接口自动更新"), color = TextSub, fontSize = AppType.caption, modifier = Modifier.padding(top = 14.dp))
                ToggleRow(tr("每天首次启动自动更新"), autoUpdate) {
                    autoUpdate = it; Store.autoUpdate = it
                }
                Hint(tr("上次成功更新：") + if (Store.configAt > 0)
                    java.text.SimpleDateFormat("MM-dd HH:mm", java.util.Locale.US).format(java.util.Date(Store.configAt))
                else tr("从未"))
            }

                }
            }
            item(key = "hdr:live") {
                GroupHeader(tr("直播与网络"), tr("直播源、节目单、代理与 DNS"), gLive) { gLive = !gLive }
            }
            if (gLive) {
                item(key = "grp:live") {
                    Column {
            Panel(tr("直播源")) {
                Field(
                    extraLive, { extraLive = it },
                    tr("补充直播源，每行一个 m3u / txt 地址"),
                    singleLine = false, textSize = 12
                )
                Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButtonSmall(tr("保存")) {
                        Store.extraLive = extraLive
                        say(tr("已保存，回直播页刷新即可"))
                    }
                }
            }

            Panel(tr("节目单（EPG）")) {
                Field(epg, { epg = it.trim() }, tr("XMLTV 地址（选填）"))
                Row(Modifier.padding(top = 12.dp)) {
                    TextButtonSmall(tr("保存并拉取")) {
                        Store.epgUrl = epg
                        scope.launch {
                            val ok = runCatching { Epg.load(epg, true) }.getOrDefault(false)
                            say(if (ok) tr("节目单已加载") else tr("节目单没拉到，检查地址"), ok)
                        }
                    }
                }
                Hint(tr("直播页「节目单」按今明两天、频道 × 时间轴展示，带当前时间线。支持 .xml 与 .gz 压缩包。"))
            }

            Panel(tr("节目单（EPG）高级")) {
                SelectRow(
                    label = tr("时区偏移（分钟）"),
                    selectedKey = epgOffset.toString(),
                    options = epgOffsetOptions,
                    onSelect = { v ->
                        val m = v.toIntOrNull() ?: 0
                        epgOffset = m; Store.epgOffsetMin = m
                        // 节目单时间是按偏移量在解析时算好的，改完必须重新解析一次才能生效；
                        // 已配置 EPG 地址时顺手拉一遍（直播页内存里缓存的旧时间表也会被这次结果替换）
                        val epgTarget = Store.epgUrl.ifBlank { epg }
                        if (epgTarget.isNotBlank()) {
                            scope.launch {
                                val ok = runCatching { Epg.load(epgTarget, true) }.getOrDefault(false)
                                say(if (ok) tr("节目单已加载") else tr("节目单没拉到，检查地址"), ok)
                            }
                        }
                    }
                )
                ToggleRow(tr("自动刷新节目单"), epgAuto) {
                    epgAuto = it; Store.epgAutoRefresh = it
                }
                Hint(Store.epgFetchedAt.let { t ->
                    if (t > 0) tr("上次拉取：") + java.text.SimpleDateFormat("MM-dd HH:mm", java.util.Locale.US).format(java.util.Date(t))
                    else tr("尚未拉取节目单")
                } + tr("。XMLTV 时间通常按 UTC 标注，选 +480 可对齐北京时间。"))
            }

            Panel(tr("网络")) {
                Field(ua, { ua = it }, tr("请求 User-Agent"), singleLine = false, textSize = 11)
                Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButtonSmall(tr("保存")) {
                        Store.userAgent = ua.trim().ifBlank { Store.DEFAULT_UA }
                        say(tr("UA 已保存"))
                    }
                    TextButtonSmall(tr("恢复默认")) {
                        ua = Store.DEFAULT_UA
                        Store.userAgent = ua
                    }
                }
            }

            Panel(tr("DNS / DoH")) {
                SelectRow(
                    label = tr("DNS 模式（重启应用生效）"),
                    selectedKey = dnsMode.toString(),
                    options = dnsOptions,
                    onSelect = { v ->
                        val m = v.toIntOrNull() ?: 0
                        dnsMode = m; Store.dnsMode = m
                    }
                )
                Field(
                    dnsCustom, { dnsCustom = it.trim() },
                    tr("自定义 DoH 地址（选填，留空用预设）"),
                    singleLine = true, textSize = 12
                )
                Row(Modifier.padding(top = 8.dp)) {
                    TextButtonSmall(tr("保存 DNS 设置")) {
                        Store.dnsCustom = dnsCustom
                        say(tr("DNS 已保存，重启应用后生效"))
                    }
                }
                Hint(tr("部分运营商会劫持 DNS 导致接口/直播源解析失败；DoH 走 HTTPS 查询可绕过劫持。"))
            }

                    }
                }
            }
            item(key = "hdr:play") {
                GroupHeader(tr("播放与字幕"), tr("内核、缓冲、增强开关、多画面、TMDB"), gPlay) { gPlay = !gPlay }
            }
            if (gPlay) {
                item(key = "grp:play") {
                    Column {
            Panel(tr("播放体验")) {
                SelectRow(
                    label = tr("播放器内核"),
                    selectedKey = kernel.toString(),
                    options = kernelOptions,
                    onSelect = { v ->
                        val k = v.toIntOrNull() ?: 0
                        if (k == 0) {
                            kernel = 0; Store.playerKernel = 0
                        } else if (Store.mpvAvailable) {
                            kernel = 1; Store.playerKernel = 1
                        } else {
                            say(
                                if (Store.mpvNativeBroken) tr("本机 mpv 原生库加载失败，已使用 ExoPlayer")
                                else tr("mpv 需要 Android 8.0 及以上"),
                                false
                            )
                        }
                    }
                )
                Hint(
                    if (Store.mpvAvailable)
                        tr("mpv 兼容更多格式（H.265 10bit / AV1 / RTSP），默认硬解，播放页可随时切换；默认 ExoPlayer 更省电。")
                    else if (Store.mpvNativeBroken)
                        tr("mpv 原生库在本机加载失败，已自动使用 ExoPlayer；RTMP/RTSP 源也会优先走 Exo 可用路径。")
                    else tr("当前系统版本低于 Android 8.0，mpv 不可用，已自动使用 ExoPlayer。")
                )
            }

            Panel(tr("播放稳定性")) {
                SelectRow(
                    label = tr("缓冲档（网络抖动时切「稳定」）"),
                    selectedKey = bufferProfile.toString(),
                    options = bufferProfileOptions,
                    onSelect = { v ->
                        val m = v.toIntOrNull() ?: 1
                        bufferProfile = m; Store.bufferProfile = m
                    }
                )
                Hint(tr("省流：1.5s/10s；标准：15s/30s；稳定：30s/120s。直播仍可在直播设置里单独开低延迟。"))

                Spacer(Modifier.height(12.dp))
                val exoUsedLabel = exoUsedMb?.let { tr("已用 %s MB", "%.1f".format(it)) } ?: tr("占用计算中…")
                SelectRow(
                    label = tr("点播磁盘缓存 · %s", exoUsedLabel),
                    selectedKey = exoCacheMb.toString(),
                    options = cacheOptions,
                    onSelect = { v ->
                        val mb = v.toIntOrNull() ?: 0
                        exoCacheMb = mb
                        Store.exoCacheMb = mb
                        val shown = cacheOptions.firstOrNull { it.first == v }?.second ?: v
                        say(if (mb == 0) tr("已关闭点播缓存（立即生效）") else tr("缓存上限 %s，重启应用后生效", shown))
                    }
                )
                Row(Modifier.padding(top = 4.dp)) {
                    TextButtonSmall(tr("清理")) {
                        // 删除缓存文件是磁盘操作，放主线程会卡住设置页
                        scope.launch {
                            val used = withContext(Dispatchers.IO) {
                                PlaybackCache.get(ctx)
                                PlaybackCache.clear()
                                PlaybackCache.usedBytes()
                            }
                            exoUsedMb = used / 1024f / 1024f
                            say(tr("点播缓存已清空"))
                        }
                    }
                }
                Hint(tr("缓存只存点播，不存直播；回拖、重播、切回同一集可直接读本地。"))

                Spacer(Modifier.height(12.dp))
                SelectRow(
                    label = tr("同源重试次数"),
                    selectedKey = retryLimit.toString(),
                    options = retryOptions,
                    onSelect = { v ->
                        val n = v.toIntOrNull() ?: 0
                        retryLimit = n; Store.playbackRetryLimit = n
                    }
                )
                SelectRow(
                    label = tr("换源次数"),
                    selectedKey = switchLimit.toString(),
                    options = switchOptions,
                    onSelect = { v ->
                        val n = v.toIntOrNull() ?: 1
                        switchLimit = n; Store.sourceSwitchLimit = n
                    }
                )
                Hint(tr("网络类先原地重连；仍失败才换线路，换源会保留当前进度。解码失败会先尝试切 mpv 内核。"))

                Spacer(Modifier.height(8.dp))
                ToggleRow(tr("下一集预取"), preloadNext) {
                    preloadNext = it; Store.preloadNext = it
                }
                ToggleRow(tr("WiFi 保持"), wifiLock) {
                    wifiLock = it; Store.wifiLock = it
                }
                ToggleRow(tr("断网恢复"), netResume) {
                    netResume = it; Store.netAutoResume = it
                }
                Hint(tr("预取只对直链、只在非计费网络生效，最多预取 32MB。"))

                Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButtonSmall(tr("导出播放日志")) {
                        scope.launch {
                            val file = withContext(Dispatchers.IO) { PlaybackLog.export(ctx) }
                            if (file != null) say(tr("已导出：%s", file.absolutePath))
                            else say(tr("没有可导出的日志或存储不可用"), false)
                        }
                    }
                    TextButtonSmall(tr("清空日志")) { PlaybackLog.clear(); say(tr("播放日志已清空")) }
                }
                Hint(tr("日志只记 host + path，不含 URL 参数，可安全发给开发者排查。"))
            }

            Panel(tr("增强功能（按需开启）")) {
                ToggleRow(tr("自动跳过片头片尾"), autoSkipIntro) {
                    autoSkipIntro = it; Store.autoSkipIntro = it
                }
                ToggleRow(tr("硬解失败转软解"), hwDecFallback) {
                    hwDecFallback = it; Store.hwDecFallback = it
                }
                ToggleRow(tr("直播失效自动换线"), liveAutoSwitch) {
                    liveAutoSwitch = it; Store.liveAutoSwitch = it
                }
                Hint(tr("自动跳过需先在播放器「更多 → 片头片尾」标记；其余开关下次打开播放器生效。"))
            }

            Panel(tr("字幕与图形字幕")) {
                ToggleRow(tr("图形字幕优先（PGS / VobSub）"), graphicSubs) {
                    graphicSubs = it; Store.graphicSubs = it
                }
                Hint(tr("开启后 mpv 内核自动加载内封 PGS / VobSub / DVD 图形字幕；播放页「字幕」按钮可手动切换轨道。需先用 mpv 内核。"))
            }

            Panel(tr("多画面")) {
                SelectRow(
                    label = tr("同时播放的路数"),
                    selectedKey = multiMax.toString(),
                    options = multiOptions,
                    onSelect = { v ->
                        val m = v.toIntOrNull() ?: 2
                        multiMax = m; Store.multiViewMax = m
                    }
                )
                Hint(tr("直播页点「多画面」同屏看多个频道、点击某路切换声音。路数越多越吃带宽与解码，弱网可调低。"))
            }

            Panel(tr("TMDB 元数据")) {
                ToggleRow(tr("详情页展示影片资料"), tmdbEnabled) {
                    tmdbEnabled = it; Store.tmdbEnabled = it
                }
                Hint(tr("自动补全海报、评分、类型与简介；无网络或 TMDB 不可用时静默跳过，不影响播放。"))
                Spacer(Modifier.height(8.dp))
                Field(tmdbBearer, { tmdbBearer = it.trim() }, tr("Bearer Token（可选，留空用内置令牌）"))
                Row(Modifier.padding(top = 8.dp)) {
                    TextButtonSmall(tr("保存令牌")) { Store.tmdbBearerOverride = tmdbBearer; say(tr("TMDB 令牌已保存到本机")) }
                    Spacer(Modifier.width(8.dp))
                    TextButtonSmall(tr("清除")) { tmdbBearer = ""; Store.tmdbBearerOverride = ""; say(tr("已清除，改用内置令牌")) }
                }
                Hint(tr("令牌仅保存在本设备，不会上传；源码提交到 GitHub 时不包含任何密钥。"))
            }

                    }
                }
            }
            item(key = "hdr:data") {
                GroupHeader(tr("隐私与数据"), tr("无痕、站点管理、手机配置、备份迁移"), gData) { gData = !gData }
            }
            if (gData) {
                item(key = "grp:data") {
                    Column {
            Panel(tr("隐私")) {
                ToggleRow(tr("无痕模式"), incognito) {
                    incognito = it; Store.incognito = it
                }
                Hint(tr("无痕模式下不写入观看历史、收藏与搜索记录；已存在的数据不会被删除。"))
            }

            Panel(tr("站点管理")) {
                Text(
                    tr("置顶站点排在首页最前；隐藏后首页不再展示，但接口里的配置不会被删除。"),
                    color = TextSub, fontSize = AppType.sub, lineHeight = 19.sp
                )
                Row(Modifier.padding(top = 12.dp)) {
                    TextButtonSmall(tr("打开站点清单")) { showSites = true }
                }
                Hint(tr("共 %s 个可用站点", config.playableSites.size))
            }

            Panel(tr("手机配置电视")) {
                Text(
                    tr("电视上打开二维码，手机扫码后在网页里填接口地址，电视立刻生效——不用拿遥控器敲字母。"),
                    color = TextSub, fontSize = AppType.sub, lineHeight = 19.sp
                )
                Row(Modifier.padding(top = 12.dp)) {
                    TextButtonSmall(tr("打开手机配置页")) { showLan = true }
                }
            }

            Panel(tr("备份与迁移")) {
                Text(
                    tr("把设置、收藏、观看记录打包成一段 JSON，换机或重装后可原样恢复。"),
                    color = TextSub, fontSize = AppType.sub, lineHeight = 19.sp
                )
                FlowRow(
                    Modifier.padding(top = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    TextButtonSmall(tr("备份到剪贴板")) {
                        clip.setText(androidx.compose.ui.text.AnnotatedString(Store.exportBackup()))
                        say(tr("已复制备份内容，粘贴到备忘录保存即可"))
                    }
                    TextButtonSmall(tr("导出历史 CSV")) {
                        clip.setText(androidx.compose.ui.text.AnnotatedString(Store.historyCsv()))
                        say(tr("已复制 CSV，可直接粘进表格"))
                    }
                    TextButtonSmall(tr("导出历史 Markdown")) {
                        clip.setText(androidx.compose.ui.text.AnnotatedString(Store.historyMarkdown()))
                        say(tr("已复制 Markdown 表格"))
                    }
                    TextButtonSmall(tr("从剪贴板恢复")) {
                        val text = clip.getText()?.text.orEmpty()
                        if (text.isBlank()) say(tr("剪贴板是空的"), false)
                        else runCatching { Store.importBackup(text) }
                            .onSuccess { n ->
                                say(tr("已恢复 %s 条数据", n))
                                L10n.reevaluate()
                                // 备份里可能带了另一套主题，恢复后立即生效
                                Palette.initFromStore()
                                themeMode = Store.theme
                                onReload()
                            }
                            .onFailure { say(it.message ?: tr("备份格式不对"), false) }
                    }
                }
            }

                    }
                }
            }
            item(key = "hdr:about") {
                GroupHeader(tr("运行与关于"), tr("运行状态、存储清理、关于与联系"), gAbout) { gAbout = !gAbout }
            }
            if (gAbout) {
                item(key = "grp:about") {
                    Column {
            Panel(tr("运行状态")) {
                if (Crash.safeMode || safeAt > 0) {
                    val safeShape = RoundedCornerShape(Radius.sm)
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .padding(bottom = 10.dp)
                            .background(Danger.copy(alpha = 0.10f), safeShape)
                            .border(1.dp, Danger.copy(alpha = 0.35f), safeShape)
                            .padding(10.dp)
                    ) {
                        Text(
                            if (Crash.safeMode) tr("本次已进入安全模式")
                            else tr("上次检测到连续崩溃，本次启动已恢复正常"),
                            color = Danger, fontSize = AppType.body, fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            if (Crash.safeMode)
                                tr("安全模式只跳过了壁纸等非必需加载，播放、搜索等核心功能不受影响；清除异常记录后，下次启动恢复正常。")
                            else tr("可在下方查看上次异常并清除记录。"),
                            color = TextSub, fontSize = AppType.sub, lineHeight = 18.sp,
                            modifier = Modifier.padding(top = 3.dp)
                        )
                    }
                }
                val failures = Store.siteFailures()
                if (failures.isEmpty()) {
                    Text(tr("本次运行没有站点请求失败。"), color = TextSub, fontSize = AppType.sub)
                } else {
                    Text(
                        tr("有 %s 个站点请求失败，优先换源或稍后重试：", failures.size),
                        color = TextMain, fontSize = AppType.sub
                    )
                    failures.entries.sortedByDescending { it.value }.take(6).forEach { (key, count) ->
                        Text(
                            tr("%s · %s 次", key, count),
                            color = TextSub, fontSize = AppType.caption, modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                }
                Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButtonSmall(tr("清除失败记录")) {
                        Store.clearSiteFailures()
                        say(tr("已清除"))
                    }
                    if (crashText != null) {
                        TextButtonSmall(tr("查看上次异常")) { showCrash = true }
                    }
                }
                Hint(tr("异常只存在本机 files/last_crash.txt，不会上传。"))
            }

            Panel(tr("存储")) {
                Text(
                    cacheMb?.let { tr("占用 %s MB", "%.1f".format(it)) } ?: tr("占用计算中…"),
                    color = TextSub, fontSize = AppType.sub
                )
                Row(Modifier.padding(top = 12.dp)) {
                    TextButtonSmall(if (clearing) tr("清理中…") else tr("清理图片缓存")) {
                        if (clearing) return@TextButtonSmall
                        clearing = true
                        // 缓存文件可能上万，清理和统计都放到 IO 线程，避免主线程 ANR
                        scope.launch {
                            val n = withContext(Dispatchers.IO) { Store.clearCache() }
                            val mb = withContext(Dispatchers.IO) { Store.cacheSize() / 1024f / 1024f }
                            cacheMb = mb
                            clearing = false
                            say(tr("已清理 %s 个缓存文件，收藏、历史、设置都保留", n))
                        }
                    }
                }
            }

            Panel(tr("关于")) {
                Text(
                    tr("TVbox OS %s · 开源（MIT）", BuildConfig.VERSION_NAME.removeSuffix("-tv")),
                    color = TextMain, fontSize = AppType.section, fontWeight = FontWeight.SemiBold
                )
                Hint(
                    tr("只提供播放能力，不含任何影视内容与直播源。\n") +
                        tr("支持：TVBox 单仓 / 多仓 JSON 接口、XML / JSON CMS 站点、m3u / txt 直播源、XMLTV 时间轴、外挂字幕、手机画中画。\n") +
                        tr("不支持：JS / JAR 爬虫站点、WebView 嗅探解析。\n")
                )
                Spacer(Modifier.height(12.dp))
                Text(tr("我的其他项目"), color = TextSub, fontSize = AppType.caption, fontWeight = FontWeight.SemiBold)
                LinkRow("GitHub · A-Legado Releases", "https://github.com/looomix/A-Legado/releases")
                Text(tr("联系邮箱"), color = TextSub, fontSize = AppType.caption, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 12.dp))
                LinkRow("wu011111@gmail.com", "mailto:wu011111@gmail.com")
            }

                    }
                }
            }
        }

        msg?.let {
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(Surface1)
                    .clickable { msg = null }
                    .padding(horizontal = 18.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.size(6.dp).background(if (msgOk) Accent else Danger, RoundedCornerShape(50)))
                Spacer(Modifier.width(8.dp))
                Text(it, color = if (msgOk) TextMain else Danger, fontSize = AppType.sub, modifier = Modifier.weight(1f))
                Text(tr("点按关闭"), color = TextSub, fontSize = 10.sp)
            }
        }
    }

    if (showCrash) {
        AlertDialog(
            onDismissRequest = { showCrash = false },
            confirmButton = {
                TextButton(onClick = { showCrash = false }) { Text(tr("关闭")) }
            },
            dismissButton = {
                TextButton(onClick = {
                    Crash.clear(ctx)
                    crashText = null
                    showCrash = false
                }) { Text(tr("清除记录")) }
            },
            title = { Text(tr("上次异常"), color = TextMain) },
            text = {
                Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
                    Text(crashText.orEmpty(), color = TextSub, fontSize = AppType.sub, lineHeight = 18.sp)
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
                    say(if (ok) tr("手机推送的接口已生效") else (Repo.error ?: tr("推送的接口加载失败")), ok)
                    if (ok) onReload()
                }
            },
            onDismiss = { showLan = false }
        )
    }
}

/** 设置分组标题：点击展开/收起该组面板，收起时组内内容完全不参与组合，省内存也缩短首屏 */
@Composable
private fun GroupHeader(title: String, subtitle: String, expanded: Boolean, onToggle: () -> Unit) {
    val shape = RoundedCornerShape(Radius.md)
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 14.dp)
            .softShadow(shape, 4.dp)
            .clip(shape)
            .background(Surface2)
            .border(1.dp, Line, shape)
            .clickable(onClick = onToggle)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = TextMain, fontSize = AppType.section, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(2.dp))
            Text(subtitle, color = TextSub, fontSize = AppType.caption, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(8.dp))
        Icon(
            if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
            contentDescription = if (expanded) tr("收起") else tr("展开"),
            tint = TextSub, modifier = Modifier.size(22.dp)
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
        confirmButton = { TextButton(onClick = onDismiss) { Text(tr("关闭")) } },
        title = { Text(tr("站点管理"), color = TextMain) },
        text = {
            Column(Modifier.heightIn(max = 430.dp).verticalScroll(rememberScrollState())) {
                Row(
                    Modifier.fillMaxWidth().padding(bottom = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButtonSmall(if (testing) tr("测速中…") else tr("测速全部站点")) {
                        if (testing) return@TextButtonSmall
                        testing = true
                        scope.launch {
                            val sites = config.playableSites
                            // 并发测速：同时发起，取响应耗时，超时算失败
                            val jobs = sites.map { s ->
                                async(Dispatchers.IO) {
                                    val t0 = System.currentTimeMillis()
                                    val ok = kotlinx.coroutines.withTimeoutOrNull(6000) {
                                        runCatching { com.tvbox.os.data.CmsApi.categories(s, force = true) }.isSuccess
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
                    if (testDone) Text(tr("测速完成，按延迟排序"), color = Accent, fontSize = AppType.caption)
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
                                fontSize = AppType.body,
                                maxLines = 1, overflow = TextOverflow.Ellipsis
                            )
                            if (latency != null) {
                                Text(
                                    if (latency < 0) tr("超时/失败") else tr("响应 %s ms", latency),
                                    color = if (latency in 0..1500) Accent else TextSub,
                                    fontSize = AppType.caption
                                )
                            }
                        }
                        TextButtonSmall(if (pinned) tr("取消置顶") else tr("置顶")) {
                            Store.togglePinSite(site.key)
                            tick += 1
                        }
                        Spacer(Modifier.width(6.dp))
                        TextButtonSmall(if (hidden) tr("显示") else tr("隐藏")) {
                            Store.toggleHiddenSite(site.key)
                            tick += 1
                        }
                    }
                }
                if (config.playableSites.isEmpty()) {
                    Text(tr("接口里还没有可用站点"), color = TextSub, fontSize = AppType.sub)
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
    // 没拿到局域网 IP 就不启动服务；启动时只绑定这个局域网 IP，不监听蜂窝/外网网卡
    val server = remember(ip) { ip?.let { LanConfigServer(port = 0, host = it) } }
    var port by remember { mutableStateOf(0) }
    // 端口要等服务真正起来才知道：NanoHTTPD.start() 在后台线程 bind，listeningPort 此刻还不可靠
    val url = if (ip != null && port > 0 && server != null) server.urlFor(ip, port) else ""
    val qr = remember(url) { if (url.isBlank()) null else Qr.bitmap(url, 400) }

    DisposableEffect(server) {
        val srv = server
        if (srv == null) {
            onDispose { }
        } else {
            srv.onSubmit = { onSubmit(it) }
            srv.current = { current }
            val started = runCatching { srv.start() }.isSuccess
            if (started) {
                // 用协程轮询，不能 Thread.sleep 阻塞主线程（原先会让对话框卡 2 秒）
                scope.launch {
                    val deadline = System.currentTimeMillis() + 2000
                    while (srv.listeningPort <= 0 && System.currentTimeMillis() < deadline) {
                        kotlinx.coroutines.delay(50)
                    }
                    port = srv.listeningPort
                }
            }
            onDispose { runCatching { srv.stop() } }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text(tr("关闭")) } },
        title = { Text(tr("手机扫码配置"), color = TextMain) },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                if (qr != null) {
                    Image(
                        bitmap = qr.asImageBitmap(),
                        contentDescription = tr("配置二维码"),
                        modifier = Modifier.size(220.dp).clip(RoundedCornerShape(Radius.sm)).background(Color.White)
                    )
                    Text(
                        url, color = TextMain, fontSize = AppType.body,
                        modifier = Modifier.padding(top = 10.dp),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                    Text(
                        tr("手机和电视连同一个 WiFi，扫码后可当遥控器、远程输入搜索词、推送接口地址。会话 5 分钟有效。"),
                        color = TextSub, fontSize = AppType.sub, lineHeight = 18.sp,
                        modifier = Modifier.padding(top = 8.dp),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                } else {
                    Text(tr("没拿到局域网 IP，请确认电视已连 WiFi / 网线"), color = Danger, fontSize = AppType.sub)
                }
            }
        },
        containerColor = Surface1
    )
}
