package com.tvbox.os.ui

import android.app.Activity
import android.content.Context
import android.os.Bundle
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import android.view.KeyEvent
import android.view.View
import android.os.SystemClock
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.tvbox.os.data.AppConfig
import com.tvbox.os.data.Repo
import com.tvbox.os.data.Site
import com.tvbox.os.data.Store
import com.tvbox.os.data.Vod
import com.tvbox.os.util.Crash
import com.tvbox.os.util.Perf
import com.tvbox.os.util.RemoteBus
import com.tvbox.os.util.UiMemory
import com.tvbox.os.ui.BrandMark
import com.tvbox.os.BuildConfig
import com.tvbox.os.ui.screens.BrowseScreen
import com.tvbox.os.ui.screens.DetailScreen
import com.tvbox.os.ui.screens.DownloadScreen
import com.tvbox.os.ui.screens.HomeScreen
import com.tvbox.os.ui.screens.LiveScreen
import com.tvbox.os.ui.screens.MineScreen
import com.tvbox.os.util.PlayerLaunch
import com.tvbox.os.ui.screens.SearchScreen
import com.tvbox.os.ui.screens.SettingsScreen
import com.tvbox.os.ui.theme.Accent
import com.tvbox.os.ui.theme.Bg
import com.tvbox.os.ui.theme.Brand
import com.tvbox.os.ui.theme.AppType
import com.tvbox.os.ui.theme.BrandSoft
import com.tvbox.os.ui.theme.HeroShape
import com.tvbox.os.ui.theme.Line
import com.tvbox.os.ui.theme.Palette
import com.tvbox.os.ui.theme.Radius
import com.tvbox.os.ui.theme.softShadow
import com.tvbox.os.ui.theme.Surface1
import com.tvbox.os.ui.theme.Surface2
import com.tvbox.os.ui.theme.TextMain
import com.tvbox.os.ui.theme.TextSub
import com.tvbox.os.ui.theme.TVBoxTheme
import com.tvbox.os.util.isTvUi
import kotlinx.coroutines.delay
import com.tvbox.os.util.tr

sealed interface Dest {
    data class Browse(val siteKey: String) : Dest
    data class Detail(val siteKey: String, val vodId: String) : Dest
    data class Search(val initialKeyword: String = "") : Dest
    data object Settings : Dest
    data object Downloads : Dest
}

/** 导航栈持久化编码：进程被系统回收重建后恢复到原页面（含搜索词等参数） */
private fun encodeStack(stack: List<Dest>): String {
    val arr = org.json.JSONArray()
    stack.forEach { d ->
        val o = org.json.JSONObject()
        when (d) {
            is Dest.Browse -> { o.put("t", "browser"); o.put("a", d.siteKey) }
            is Dest.Detail -> { o.put("t", "detail"); o.put("a", d.siteKey); o.put("b", d.vodId) }
            is Dest.Search -> { o.put("t", "search"); o.put("a", d.initialKeyword) }
            Dest.Settings -> o.put("t", "settings")
            Dest.Downloads -> o.put("t", "downloads")
        }
        arr.put(o)
    }
    return arr.toString()
}

private fun decodeStack(raw: String): List<Dest> = runCatching {
    if (raw.isBlank()) return@runCatching emptyList()
    val arr = org.json.JSONArray(raw)
    (0 until arr.length()).mapNotNull { i ->
        val o = arr.optJSONObject(i) ?: return@mapNotNull null
        when (o.optString("t")) {
            "browser" -> Dest.Browse(o.optString("a"))
            "detail" -> Dest.Detail(o.optString("a"), o.optString("b"))
            "search" -> Dest.Search(o.optString("a"))
            "settings" -> Dest.Settings
            "downloads" -> Dest.Downloads
            else -> null
        }
    }.filter { d ->
        when (d) {
            is Dest.Browse -> d.siteKey.isNotBlank()
            is Dest.Detail -> d.siteKey.isNotBlank() && d.vodId.isNotBlank()
            else -> true
        }
    }
}.getOrDefault(emptyList())

private val STACK_SAVER = Saver<List<Dest>, String>(
    save = { encodeStack(it) },
    restore = { decodeStack(it) }
)

class MainActivity : ComponentActivity() {
    /** 系统深浅色（跟随系统配色用）。Manifest 固定了 uiMode，切换时 Activity 不重建，
     *  这里从 onConfigurationChanged 直接取系统最新配置，避免浅色/深色切换后界面颜色不跟手。 */
    private val systemNight = androidx.compose.runtime.mutableStateOf(false)

    private fun isNight(cfg: android.content.res.Configuration): Boolean =
        (cfg.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
            android.content.res.Configuration.UI_MODE_NIGHT_YES

    override fun attachBaseContext(newBase: android.content.Context) {
        // 多语言（#36）：套一层带目标 Locale / RTL 的 Context
        super.attachBaseContext(com.tvbox.os.util.L10n.wrap(newBase))
    }

    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        systemNight.value = isNight(newConfig)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        systemNight.value = isNight(resources.configuration)
        setContent {
            TVBoxTheme(systemDarkOverride = systemNight.value) {
                com.tvbox.os.ui.theme.RtlProvider {
                    SystemBarEffect()
                    AppRoot()
                }
            }
        }
    }
}

/**
 * 状态栏 / 导航栏图标明暗随当前配色切换：浅色主题用深色图标，深色主题用浅色图标。
 * 之前主题固定为深色，浅色主题下白色时间/电量图标压在浅底上几乎看不见。
 */
@Composable
private fun SystemBarEffect() {
    val ctx = LocalContext.current
    val view = LocalView.current
    val dark = Palette.dark
    DisposableEffect(dark, view) {
        val window = (ctx as? Activity)?.window
        if (window != null) {
            runCatching {
                @Suppress("DEPRECATION")
                window.statusBarColor = android.graphics.Color.TRANSPARENT
                @Suppress("DEPRECATION")
                window.navigationBarColor = android.graphics.Color.TRANSPARENT
                WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = !dark
                    isAppearanceLightNavigationBars = !dark
                }
            }
        }
        onDispose { }
    }
}

@Composable
fun AppRoot() {
    val ctx = LocalContext.current
    val tv = remember { ctx.isTvUi() }

    // 开机直接进首页：上次缓存已在 App.onCreate 里同步填好，这里后台静默刷新接口，不阻塞首页
    LaunchedEffect(Unit) {
        if (Store.configUrl.isNotBlank() || Store.configCache.isNotBlank()) {
            runCatching { Repo.boot() }
        }
    }

    // 接口超过 24 小时没更新，启动后静默刷新一次；失败保留旧配置
    LaunchedEffect(Unit) {
        delay(15_000)
        val stale = System.currentTimeMillis() - Store.configAt > 24 * 60 * 60 * 1000L
        if (Store.autoUpdate && Store.configUrl.isNotBlank() && stale && Repo.config != null) {
            runCatching { Repo.reload() }
        }
    }

    // 首次启动隐私说明：确认后才进入应用，仅本机记录一次
    var showPrivacy by remember { mutableStateOf(!Store.privacyAccepted) }

    if (showPrivacy) {
        PrivacyNotice(onAccept = {
            Store.privacyAccepted = true
            showPrivacy = false
        })
    } else {
        // 不要求先有源：没有配置时用空配置直接进首页，页面里会提示去设置导入接口
        val emptyConfig = remember { AppConfig() }
        MainShell(ctx, tv, Repo.config ?: emptyConfig)
    }
}

@Composable
private fun PrivacyNotice(onAccept: () -> Unit) {
    val tv = LocalContext.current.isTvUi()
    val shape = HeroShape
    Column(
        Modifier
            .fillMaxSize()
            .background(Bg)
            .verticalScroll(rememberScrollState())
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = if (tv) 48.dp else 22.dp, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Column(
            Modifier.widthIn(max = 480.dp).fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            BrandMark(64.dp)
            Spacer(Modifier.height(16.dp))
            Text(
                tr("隐私与使用说明"),
                color = TextMain, fontSize = 23.sp, fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(6.dp))
            Text("TVbox OS", color = TextSub, fontSize = AppType.sub, letterSpacing = 1.sp)
            Spacer(Modifier.height(20.dp))
            Column(
                Modifier
                    .fillMaxWidth()
                    .softShadow(shape)
                    .clip(shape)
                    .background(Surface1)
                    .border(1.dp, Line, shape)
            ) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .background(Brush.horizontalGradient(listOf(Brand, Accent)))
                )
                Column(
                    Modifier.padding(horizontal = 18.dp, vertical = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(15.dp)
                ) {
                    PrivacyLine(1, tr("本应用只提供播放能力，不内置任何影视内容与直播源。"))
                    PrivacyLine(2, tr("观看历史、收藏、设置仅保存在本机，不会上传。"))
                    PrivacyLine(3, tr("请在设置中填入你有权访问的接口地址。"))
                    PrivacyLine(4, tr("局域网配置页仅在本地WiFi开启，会话5分钟后失效。"))
                    PrivacyLine(5, tr("使用第三方源产生的内容与版权责任由源提供方与使用方承担。"))
                }
            }
            Spacer(Modifier.height(24.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .softShadow(RoundedCornerShape(Radius.md), 4.dp)
                    .clip(RoundedCornerShape(Radius.md))
                    .background(Brush.horizontalGradient(listOf(Brand, Brand.copy(alpha = 0.86f))))
                    .clickable { onAccept() },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    tr("我已了解并继续"),
                    color = Color.White,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Spacer(Modifier.height(16.dp))
            Text("TVbox OS · 自备源播放器", color = TextSub, fontSize = AppType.caption)
        }
    }
}

/** 隐私说明的一条：左侧编号徽标（01~05），右侧正文，顶部对齐 */
@Composable
private fun PrivacyLine(index: Int, text: String) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        Box(
            Modifier
                .size(24.dp)
                .background(BrandSoft, RoundedCornerShape(7.dp)),
            contentAlignment = Alignment.Center
        ) {
            Text(
                index.toString().padStart(2, '0'),
                color = Brand, fontSize = 10.sp, fontWeight = FontWeight.Bold
            )
        }
        Spacer(Modifier.width(11.dp))
        Text(
            text, color = TextSub, fontSize = AppType.body, lineHeight = 21.sp,
            modifier = Modifier.weight(1f).padding(top = 2.dp)
        )
    }
}

@Composable
private fun MainShell(ctx: Context, tv: Boolean, config: AppConfig) {
    var tab by rememberSaveable { mutableStateOf(0) }
    var stack by rememberSaveable(stateSaver = STACK_SAVER) { mutableStateOf<List<Dest>>(emptyList()) }

    // 「我的」页的 tab / 收藏分组 / 列表滚动位置提升到这一层：进详情再返回时不会被重置回第一页
    var mineTab by rememberSaveable { mutableStateOf(0) }
    var mineFavFilter by rememberSaveable { mutableStateOf("全部") }
    val mineFavGridState = rememberLazyGridState()
    val mineHistoryListState = rememberLazyListState()
    val mineFollowListState = rememberLazyListState()

    fun pop() {
        val last = stack.lastOrNull() ?: return
        // 页面真正出栈才清缓存；进详情再返回（页面仍在栈里）要保留
        when (last) {
            is Dest.Browse -> ScreenMemory.clearBrowse(last.siteKey)
            is Dest.Search -> ScreenMemory.clearSearch(last.initialKeyword)
            else -> {}
        }
        stack = stack.dropLast(1)
    }

    fun switchTab(t: Int) {
        stack.forEach { d ->
            when (d) {
                is Dest.Browse -> ScreenMemory.clearBrowse(d.siteKey)
                is Dest.Search -> ScreenMemory.clearSearch(d.initialKeyword)
                else -> {}
            }
        }
        stack = emptyList()
        tab = t
    }

    BackHandler(enabled = stack.isNotEmpty()) { pop() }

    val rootView = LocalView.current
    // 手机遥控页：search: 发送搜索词；key: 映射为方向/确定/返回，在主界面也能用
    DisposableEffect(Unit) {
        val handler: (String) -> Unit = { msg ->
            when {
                msg.startsWith("search:") -> {
                    val kw = msg.removePrefix("search:").trim()
                    if (kw.isNotBlank()) {
                        // 新一轮手机推送：丢掉该词的旧搜索缓存，保证真的按新词重新搜
                        ScreenMemory.clearSearch(kw)
                        stack = listOf(Dest.Search(kw))
                    }
                }
                msg.startsWith("key:") -> when (val cmd = msg.removePrefix("key:")) {
                    "back" -> {
                        if (stack.isNotEmpty()) pop()
                        else if (tab != 0) tab = 0
                    }
                    "up" -> sendDpad(rootView, KeyEvent.KEYCODE_DPAD_UP)
                    "down" -> sendDpad(rootView, KeyEvent.KEYCODE_DPAD_DOWN)
                    "left" -> sendDpad(rootView, KeyEvent.KEYCODE_DPAD_LEFT)
                    "right" -> sendDpad(rootView, KeyEvent.KEYCODE_DPAD_RIGHT)
                    "ok" -> sendDpad(rootView, KeyEvent.KEYCODE_DPAD_CENTER)
                    "menu" -> sendDpad(rootView, KeyEvent.KEYCODE_MENU)
                    "prev", "next" -> {}
                    else -> cmd.toIntOrNull()?.let {
                        // 主界面没有数字换台语义，忽略即可
                    }
                }
            }
        }
        RemoteBus.register("main", handler)
        onDispose { RemoteBus.unregister("main") }
    }

    fun openSite(site: Site) {
        stack = stack + Dest.Browse(site.key)
    }

    fun openDetail(vod: Vod) {
        stack = stack + Dest.Detail(vod.siteKey, vod.id)
    }

    val current = stack.lastOrNull()
    SideEffect {
        Crash.currentPage = when (current) {
            null -> when (tab) { 0 -> "home"; 1 -> "live"; else -> "mine" }
            is Dest.Browse -> "browse"
            is Dest.Detail -> "detail"
            is Dest.Search -> "search"
            Dest.Settings -> "settings"
            Dest.Downloads -> "downloads"
        }
    }
    val homeSaved = remember { UiMemory.scroll("home") }
    val homeListState = rememberLazyListState(homeSaved.first, homeSaved.second)
    // 用 snapshotFlow 收集滚动位置：直接在组合里读 firstVisibleItemIndex 会每帧重组整个页面
    LaunchedEffect(homeListState) {
        snapshotFlow { homeListState.firstVisibleItemIndex to homeListState.firstVisibleItemScrollOffset }
            .collect { (index, offset) -> UiMemory.saveScroll("home", index, offset) }
    }

    val body: @Composable () -> Unit = {
        AnimatedContent(
            targetState = current to tab,
            transitionSpec = {
                if (Perf.reduceMotion) {
                    fadeIn(tween(120)) togetherWith fadeOut(tween(90))
                } else {
                    (fadeIn(tween(200)) + slideInHorizontally(tween(220)) { it / 14 }) togetherWith fadeOut(tween(140))
                }
            },
            label = "page"
        ) { (dest, tabIndex) ->
            when (dest) {
                null -> when (tabIndex) {
                    0 -> HomeScreen(
                        config = config,
                        tv = tv,
                        onOpenSite = ::openSite,
                        onOpenLive = { tab = 1 },
                        onOpenFav = { tab = 2 },
                        onOpenDetail = ::openDetail,
                        onOpenSearch = { stack = stack + Dest.Search() },
                        onOpenSettings = { stack = stack + Dest.Settings },
                        listState = homeListState
                    )
                    1 -> LiveScreen(
                        config = config,
                        tv = tv,
                        onSettings = { stack = stack + Dest.Settings }
                    )
                    else -> MineScreen(
                        tv = tv,
                        tab = mineTab,
                        onTab = { mineTab = it },
                        favFilter = mineFavFilter,
                        onFavFilter = { mineFavFilter = it },
                        favGridState = mineFavGridState,
                        historyListState = mineHistoryListState,
                        followListState = mineFollowListState,
                        onOpenDetail = ::openDetail,
                        onOpenSettings = { stack = stack + Dest.Settings },
                        onOpenDownloads = { stack = stack + Dest.Downloads }
                    )
                }
                is Dest.Browse -> BrowseScreen(
                    site = Repo.siteByKey(dest.siteKey),
                    tv = tv,
                    onBack = { pop() },
                    onOpenDetail = ::openDetail
                )
                is Dest.Detail -> DetailScreen(
                    site = Repo.siteByKey(dest.siteKey),
                    vodId = dest.vodId,
                    tv = tv,
                    onBack = { pop() },
                    onPlay = { siteKey, vodId, line, ep ->
                        PlayerLaunch.vod(ctx, siteKey, vodId, line, ep)
                    }
                )
                is Dest.Search -> SearchScreen(
                    // 站点自己声明 searchable=0 的不参与聚合搜索，避免每次都白等它
                    sites = config.playableSites.filter { it.searchable },
                    tv = tv,
                    initialKeyword = dest.initialKeyword,
                    onBack = { pop() },
                    onOpenDetail = ::openDetail
                )
                Dest.Settings -> SettingsScreen(
                    config = config,
                    onBack = { pop() },
                    // 加载成功后不再把设置页整页弹掉：页面本身读的是响应式 Repo.config，
                    // 留在这里才能看到「加载成功：N 个站点」的提示
                    onReload = {}
                )
                Dest.Downloads -> DownloadScreen(
                    onPlayLocal = { path, title -> PlayerLaunch.local(ctx, path, title) },
                    onBack = { pop() }
                )
            }
        }
    }

    if (tv) {
        Row(Modifier.fillMaxSize().background(Bg)) {
            NavRail(
                selected = tab,
                onSelect = { switchTab(it) },
                onSettings = { stack = stack + Dest.Settings },
                onSearch = { stack = stack + Dest.Search() }
            )
            Box(Modifier.weight(1f).fillMaxHeight()) { body() }
        }
    } else {
        Column(Modifier.fillMaxSize().background(Bg)) {
            Box(Modifier.weight(1f).fillMaxWidth()) { body() }
            BottomBar(selected = tab, onSelect = { switchTab(it) })
        }
    }
}

@Composable
private fun NavRail(selected: Int, onSelect: (Int) -> Unit, onSettings: () -> Unit, onSearch: () -> Unit) {
    Column(
        Modifier
            .fillMaxHeight()
            .width(208.dp)
            .background(Surface1)
            .padding(vertical = 28.dp)
    ) {
        Row(Modifier.padding(start = 20.dp, end = 18.dp, bottom = 30.dp), verticalAlignment = Alignment.CenterVertically) {
            BrandMark(38.dp)
            Spacer(Modifier.width(11.dp))
            Column {
                Text("TVbox OS", color = TextMain, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Text("v" + BuildConfig.VERSION_NAME.removeSuffix("-tv"), color = TextSub, fontSize = 10.sp)
            }
        }
        RailItem(Icons.Filled.Home, tr("首页"), selected == 0) { onSelect(0) }
        RailItem(Icons.Filled.PlayArrow, tr("直播"), selected == 1) { onSelect(1) }
        RailItem(Icons.Filled.Person, tr("我的"), selected == 2) { onSelect(2) }
        Box(Modifier.padding(horizontal = 22.dp, vertical = 14.dp).fillMaxWidth().height(1.dp).background(Line))
        RailItem(Icons.Filled.Search, tr("搜索"), false) { onSearch() }
        RailItem(Icons.Filled.Settings, tr("设置"), false) { onSettings() }
    }
}

@Composable
private fun RailItem(icon: ImageVector, label: String, selected: Boolean, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 3.dp)
            .background(if (selected) Surface2 else Color.Transparent, RoundedCornerShape(10.dp))
            .border(
                if (focused) 2.dp else 0.dp,
                if (focused) Brand else Color.Transparent,
                RoundedCornerShape(10.dp)
            )
            .onFocusChanged { focused = it.isFocused }
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            icon, contentDescription = null,
            tint = if (selected || focused) Brand else TextSub,
            modifier = Modifier.size(19.dp)
        )
        Spacer(Modifier.width(13.dp))
        Text(
            label,
            color = if (selected || focused) TextMain else TextSub,
            fontSize = 15.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
        )
        if (selected) {
            Spacer(Modifier.weight(1f))
            Box(Modifier.size(5.dp).background(Brand, RoundedCornerShape(50)))
        }
    }
}

@Composable
private fun BottomBar(selected: Int, onSelect: (Int) -> Unit) {
    val items = listOf(
        Triple(Icons.Filled.Home, tr("首页"), 0),
        Triple(Icons.Filled.PlayArrow, tr("直播"), 1),
        Triple(Icons.Filled.Person, tr("我的"), 2)
    )
    Column(
        Modifier
            .fillMaxWidth()
            .background(Surface1)
            .navigationBarsPadding()
    ) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(Line.copy(alpha = 0.55f)))
        Row(Modifier.fillMaxWidth().height(66.dp)) {
            items.forEach { (icon, label, index) ->
                val sel = selected == index
                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable { onSelect(index) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    // 选中态用品牌色胶囊底 + 图标，而不是只换文字颜色
                    Box(
                        Modifier
                            .width(50.dp)
                            .height(27.dp)
                            .background(if (sel) BrandSoft else Color.Transparent, RoundedCornerShape(14.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            icon, contentDescription = label,
                            tint = if (sel) Brand else TextSub,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(
                        label,
                        color = if (sel) Brand else TextSub,
                        fontSize = 14.sp,
                        fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Medium
                    )
                }
            }
        }
    }
}

/** 把手机遥控页发来的方向/确定键转成一次真实的遥控按键事件，交给当前焦点系统处理 */
private fun sendDpad(view: View, keyCode: Int) {
    val now = SystemClock.uptimeMillis()
    runCatching {
        view.dispatchKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0))
        view.dispatchKeyEvent(KeyEvent(now, now + 16, KeyEvent.ACTION_UP, keyCode, 0))
    }
}
