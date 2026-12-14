package com.tvbox.os.ui

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.tvbox.os.data.AppConfig
import com.tvbox.os.data.Repo
import com.tvbox.os.data.Site
import com.tvbox.os.data.Store
import com.tvbox.os.data.Vod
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
import com.tvbox.os.ui.screens.OnboardingScreen
import com.tvbox.os.ui.screens.PlayerActivity
import com.tvbox.os.util.PlayerLaunch
import com.tvbox.os.ui.screens.SearchScreen
import com.tvbox.os.ui.screens.SettingsScreen
import com.tvbox.os.ui.theme.Bg
import com.tvbox.os.ui.theme.Brand
import com.tvbox.os.ui.theme.Line
import com.tvbox.os.ui.theme.Surface1
import com.tvbox.os.ui.theme.Surface2
import com.tvbox.os.ui.theme.TextMain
import com.tvbox.os.ui.theme.TextSub
import com.tvbox.os.ui.theme.TVBoxTheme
import com.tvbox.os.util.isTvUi
import kotlinx.coroutines.delay

sealed interface Dest {
    data class Browse(val siteKey: String) : Dest
    data class Detail(val siteKey: String, val vodId: String) : Dest
    data class Search(val initialKeyword: String = "") : Dest
    data object Settings : Dest
    data object Downloads : Dest
}

class MainActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: android.content.Context) {
        // 多语言（#36）：套一层带目标 Locale / RTL 的 Context
        super.attachBaseContext(com.tvbox.os.util.L10n.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        setContent {
            TVBoxTheme {
                com.tvbox.os.ui.theme.RtlProvider { AppRoot() }
            }
        }
    }
}

@Composable
fun AppRoot() {
    val ctx = LocalContext.current
    val tv = remember { ctx.isTvUi() }

    // 只在冷启动时显示加载态，手动导入接口时界面不被顶掉
    var booting by remember {
        mutableStateOf(Repo.config == null && (Store.configUrl.isNotBlank() || Store.configCache.isNotBlank()))
    }
    LaunchedEffect(Unit) {
        if (Repo.config == null && booting) {
            Repo.boot()
            booting = false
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

    val config = Repo.config
    when {
        showPrivacy -> PrivacyNotice(onAccept = {
            Store.privacyAccepted = true
            showPrivacy = false
        })
        config != null -> MainShell(ctx, tv, config)
        booting -> Box(Modifier.fillMaxSize().background(Bg)) { LoadingBox("正在加载接口…") }
        else -> OnboardingScreen(tv = tv)
    }
}

@Composable
private fun PrivacyNotice(onAccept: () -> Unit) {
    Box(Modifier.fillMaxSize().background(Bg), contentAlignment = Alignment.Center) {
        Column(
            if (LocalContext.current.isTvUi()) Modifier.fillMaxWidth(0.62f) else Modifier.fillMaxWidth(0.92f),
            horizontalAlignment = Alignment.Start
        ) {
            androidx.compose.material3.Text(
                "隐私与使用说明", color = TextMain, fontSize = 22.sp, fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(16.dp))
            androidx.compose.material3.Text(
                "· 本应用只提供播放能力，不内置任何影视内容与直播源。\n" +
                    "· 观看历史、收藏、设置仅保存在本机，不会上传。\n" +
                    "· 请在设置中填入你有权访问的接口地址。\n" +
                    "· 局域网配置页仅在本地WiFi开启，会话5分钟后失效。\n" +
                    "· 使用第三方源产生的内容与版权责任由源提供方与使用方承担。",
                color = TextSub, fontSize = 13.sp, lineHeight = 22.sp
            )
            Spacer(Modifier.height(24.dp))
            Box(
                Modifier
                    .background(Brand, RoundedCornerShape(10.dp))
                    .clickable { onAccept() }
                    .padding(horizontal = 28.dp, vertical = 13.dp),
                contentAlignment = Alignment.Center
            ) {
                androidx.compose.material3.Text(
                    "我已了解并继续",
                    color = androidx.compose.ui.graphics.Color.White,
                    fontSize = 14.sp
                )
            }
        }
    }
}

@Composable
private fun MainShell(ctx: Context, tv: Boolean, config: AppConfig) {
    var tab by remember { mutableStateOf(0) }
    var stack by remember { mutableStateOf<List<Dest>>(emptyList()) }

    BackHandler(enabled = stack.isNotEmpty()) { stack = stack.dropLast(1) }

    // 手机扫码发来的搜索词：无论当前在哪个页面都切到搜索页并自动开搜
    DisposableEffect(Unit) {
        val handler: (String) -> Unit = { msg ->
            if (msg.startsWith("search:")) {
                val kw = msg.removePrefix("search:").trim()
                if (kw.isNotBlank()) stack = listOf(Dest.Search(kw))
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
    val homeSaved = remember { UiMemory.scroll("home") }
    val homeListState = rememberLazyListState(homeSaved.first, homeSaved.second)
    // 用 snapshotFlow 收集滚动位置：直接在组合里读 firstVisibleItemIndex 会每帧重组整个页面
    LaunchedEffect(homeListState) {
        snapshotFlow { homeListState.firstVisibleItemIndex to homeListState.firstVisibleItemScrollOffset }
            .collect { (index, offset) -> UiMemory.saveScroll("home", index, offset) }
    }

    val body: @Composable () -> Unit = {
        when (current) {
            null -> when (tab) {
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
                    onOpenDetail = ::openDetail,
                    onOpenSettings = { stack = stack + Dest.Settings },
                    onOpenDownloads = { stack = stack + Dest.Downloads }
                )
            }
            is Dest.Browse -> BrowseScreen(
                site = Repo.siteByKey(current.siteKey),
                tv = tv,
                onBack = { stack = stack.dropLast(1) },
                onOpenDetail = ::openDetail
            )
            is Dest.Detail -> DetailScreen(
                site = Repo.siteByKey(current.siteKey),
                vodId = current.vodId,
                tv = tv,
                onBack = { stack = stack.dropLast(1) },
                onPlay = { siteKey, vodId, line, ep ->
                    PlayerLaunch.vod(ctx, siteKey, vodId, line, ep)
                }
            )
            is Dest.Search -> SearchScreen(
                // 站点自己声明 searchable=0 的不参与聚合搜索，避免每次都白等它
                sites = config.playableSites.filter { it.searchable },
                tv = tv,
                initialKeyword = current.initialKeyword,
                onBack = { stack = stack.dropLast(1) },
                onOpenDetail = ::openDetail
            )
            Dest.Settings -> SettingsScreen(
                config = config,
                onBack = { stack = stack.dropLast(1) },
                onReload = { stack = emptyList() }
            )
            Dest.Downloads -> DownloadScreen(
                onPlayLocal = { path, title -> PlayerLaunch.local(ctx, path, title) },
                onBack = { stack = stack.dropLast(1) }
            )
        }
    }

    if (tv) {
        Row(Modifier.fillMaxSize().background(Bg)) {
            NavRail(
                selected = tab,
                onSelect = { tab = it; stack = emptyList() },
                onSettings = { stack = stack + Dest.Settings },
                onSearch = { stack = stack + Dest.Search() }
            )
            Box(Modifier.weight(1f).fillMaxHeight()) { body() }
        }
    } else {
        Column(Modifier.fillMaxSize().background(Bg)) {
            Box(Modifier.weight(1f).fillMaxWidth()) { body() }
            BottomBar(selected = tab, onSelect = { tab = it; stack = emptyList() })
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
        RailItem("⌂", com.tvbox.os.util.L10n.t("home"), selected == 0) { onSelect(0) }
        RailItem("◉", com.tvbox.os.util.L10n.t("live"), selected == 1) { onSelect(1) }
        RailItem("◔", com.tvbox.os.util.L10n.t("mine"), selected == 2) { onSelect(2) }
        Box(Modifier.padding(horizontal = 22.dp, vertical = 14.dp).fillMaxWidth().height(1.dp).background(Line))
        RailItem("⌕", com.tvbox.os.util.L10n.t("search"), false) { onSearch() }
        RailItem("⚙", com.tvbox.os.util.L10n.t("settings"), false) { onSettings() }
    }
}

@Composable
private fun RailItem(glyph: String, label: String, selected: Boolean, onClick: () -> Unit) {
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
        Text(glyph, color = if (selected || focused) Brand else TextSub, fontSize = 17.sp)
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
    Row(
        Modifier
            .fillMaxWidth()
            .background(Surface1)
            .border(1.dp, Line.copy(alpha = 0.6f))
            // 全面屏/手势导航时底栏原来会压到系统手势条上，点按容易误触返回
            .navigationBarsPadding()
            .height(60.dp)
    ) {
        listOf(
            Triple("⌂", com.tvbox.os.util.L10n.t("home"), 0),
            Triple("◉", com.tvbox.os.util.L10n.t("live"), 1),
            Triple("◔", com.tvbox.os.util.L10n.t("mine"), 2)
        ).forEach { (glyph, label, index) ->
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clickable { onSelect(index) },
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        glyph,
                        color = if (selected == index) Brand else TextSub,
                        fontSize = 17.sp
                    )
                    Text(
                        label,
                        color = if (selected == index) TextMain else TextSub,
                        fontSize = 11.sp,
                        fontWeight = if (selected == index) FontWeight.Medium else FontWeight.Normal
                    )
                }
            }
        }
    }
}
