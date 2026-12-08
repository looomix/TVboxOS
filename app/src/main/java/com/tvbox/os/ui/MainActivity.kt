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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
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
import com.tvbox.os.ui.screens.BrowseScreen
import com.tvbox.os.ui.screens.DetailScreen
import com.tvbox.os.ui.screens.HomeScreen
import com.tvbox.os.ui.screens.LiveScreen
import com.tvbox.os.ui.screens.MineScreen
import com.tvbox.os.ui.screens.OnboardingScreen
import com.tvbox.os.ui.screens.PlayerActivity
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

sealed interface Dest {
    data class Browse(val siteKey: String, val typeId: String, val typeName: String) : Dest
    data class Detail(val siteKey: String, val vodId: String) : Dest
    data object Search : Dest
    data object Settings : Dest
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        setContent {
            TVBoxTheme {
                AppRoot()
            }
        }
    }
}

@Composable
fun AppRoot() {
    val ctx = LocalContext.current
    val tv = remember { ctx.isTvUi() }

    // 只在冷启动时显示"加载中"，避免手动导入接口时界面被顶掉、错误提示丢失
    var booting by remember {
        mutableStateOf(Repo.config == null && (Store.configUrl.isNotBlank() || Store.configCache.isNotBlank()))
    }
    LaunchedEffect(Unit) {
        if (Repo.config == null && booting) {
            Repo.boot()
            booting = false
        }
    }

    val config = Repo.config
    when {
        config != null -> MainShell(ctx, tv, config)
        booting -> com.tvbox.os.ui.LoadingBox("正在加载接口…")
        else -> OnboardingScreen(tv = tv)
    }
}

@Composable
private fun MainShell(ctx: Context, tv: Boolean, config: AppConfig) {
    var tab by remember { mutableStateOf(0) }
    var stack by remember { mutableStateOf<List<Dest>>(emptyList()) }

    BackHandler(enabled = stack.isNotEmpty()) { stack = stack.dropLast(1) }

    fun openSite(site: Site) {
        stack = stack + Dest.Browse(site.key, "", "")
    }

    fun openDetail(vod: Vod) {
        stack = stack + Dest.Detail(vod.siteKey, vod.id)
    }

    val current = stack.lastOrNull()

    val body: @Composable () -> Unit = {
        when (current) {
            null -> when (tab) {
                0 -> HomeScreen(
                    config = config,
                    tv = tv,
                    onOpenSite = ::openSite,
                    onOpenLive = { tab = 1 },
                    onOpenDetail = ::openDetail,
                    onOpenSearch = { stack = stack + Dest.Search },
                    onOpenSettings = { stack = stack + Dest.Settings }
                )
                1 -> LiveScreen(
                    config = config,
                    tv = tv,
                    onSettings = { stack = stack + Dest.Settings }
                )
                else -> MineScreen(
                    onOpenDetail = ::openDetail,
                    onOpenSettings = { stack = stack + Dest.Settings }
                )
            }
            is Dest.Browse -> BrowseScreen(
                site = Repo.siteByKey(current.siteKey),
                initialTypeId = current.typeId,
                initialTypeName = current.typeName,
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
                    ctx.startActivity(
                        Intent(ctx, PlayerActivity::class.java).apply {
                            putExtra("mode", "vod")
                            putExtra("siteKey", siteKey)
                            putExtra("vodId", vodId)
                            putExtra("lineIndex", line)
                            putExtra("epIndex", ep)
                        }
                    )
                }
            )
            Dest.Search -> SearchScreen(
                sites = config.playableSites,
                tv = tv,
                onBack = { stack = stack.dropLast(1) },
                onOpenDetail = ::openDetail
            )
            Dest.Settings -> SettingsScreen(
                config = config,
                onBack = { stack = stack.dropLast(1) },
                onReload = { stack = emptyList() }
            )
        }
    }

    if (tv) {
        Row(Modifier.fillMaxSize().background(Bg)) {
            NavRail(
                selected = tab,
                onSelect = { tab = it; stack = emptyList() },
                onSettings = { stack = stack + Dest.Settings },
                onSearch = { stack = stack + Dest.Search }
            )
            Box(Modifier.weight(1f).fillMaxHeight()) { body() }
        }
    } else {
        Column(Modifier.fillMaxSize().background(Bg)) {
            Box(Modifier.weight(1f).fillMaxWidth()) { body() }
            BottomBar(
                selected = tab,
                onSelect = { tab = it; stack = emptyList() }
            )
        }
    }
}

@Composable
private fun NavRail(selected: Int, onSelect: (Int) -> Unit, onSettings: () -> Unit, onSearch: () -> Unit) {
    Column(
        Modifier
            .fillMaxHeight()
            .width(200.dp)
            .background(Surface1)
            .padding(vertical = 28.dp)
    ) {
        Text(
            "TVbox OS",
            modifier = Modifier.padding(start = 24.dp, bottom = 28.dp),
            color = Brand,
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold
        )
        RailItem("首页", selected == 0) { onSelect(0) }
        RailItem("直播", selected == 1) { onSelect(1) }
        RailItem("我的", selected == 2) { onSelect(2) }
        Box(Modifier.padding(horizontal = 24.dp, vertical = 12.dp).fillMaxWidth().height(1.dp).background(Line))
        RailItem("搜索", false) { onSearch() }
        RailItem("设置", false) { onSettings() }
    }
}

@Composable
private fun RailItem(label: String, selected: Boolean, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Box(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 4.dp)
            .background(if (selected) Surface2 else Surface1, RoundedCornerShape(10.dp))
            .border(
                if (focused) 2.dp else 0.dp,
                if (focused) Brand else Surface1,
                RoundedCornerShape(10.dp)
            )
            .onFocusChanged { focused = it.isFocused }
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Text(
            label,
            color = if (selected || focused) TextMain else TextSub,
            fontSize = 15.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
        )
    }
}

@Composable
private fun BottomBar(selected: Int, onSelect: (Int) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(58.dp)
            .background(Surface1)
    ) {
        listOf("首页" to 0, "直播" to 1, "我的" to 2).forEach { (label, index) ->
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clickable { onSelect(index) },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    label,
                    color = if (selected == index) Brand else TextSub,
                    fontSize = 15.sp,
                    fontWeight = if (selected == index) FontWeight.SemiBold else FontWeight.Normal
                )
            }
        }
    }
}
