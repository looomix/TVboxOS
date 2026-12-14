package com.tvbox.os.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.tvbox.os.data.Store

/**
 * 颜色不再是常量，而是由 [Palette.dark] 状态驱动：设置页切换主题时更新一次状态，
 * 所有引用这些 val 的 composable 会随重组自动换色，无需逐个改界面。
 */
object Palette {
    /** 0 深色 / 1 浅色 / 2 跟随系统；是可观察状态，改一次全应用重组换色 */
    var theme by mutableStateOf(0)
        private set

    var dark by mutableStateOf(true)
        private set

    /** 设置页调用：持久化 + 立即生效（跟随系统时由 TVBoxTheme 重组用真实系统值纠正） */
    fun applyTheme(value: Int) {
        theme = value.coerceIn(0, 2)
        if (Store.isReady) Store.theme = theme
        refresh(true)
    }

    /** 应用启动时同步一次 */
    fun initFromStore() {
        theme = if (Store.isReady) Store.theme else 0
    }

    fun refresh(systemDark: Boolean) {
        dark = when (theme) {
            1 -> false
            2 -> systemDark
            else -> true
        }
    }
}

private data class Colors(
    val bg: Color, val surface1: Color, val surface2: Color, val surface3: Color,
    val line: Color, val brand: Color, val brandSoft: Color, val accent: Color,
    val textMain: Color, val textSub: Color, val danger: Color, val warning: Color
)

private val DarkColors = Colors(
    bg = Color(0xFF070A14), surface1 = Color(0xFF0F1626), surface2 = Color(0xFF182239),
    surface3 = Color(0xFF222E49), line = Color(0xFF2A3956), brand = Color(0xFF4A82FF),
    brandSoft = Color(0x334A82FF), accent = Color(0xFF2DD4BF), textMain = Color(0xFFF5F7FC),
    textSub = Color(0xFF9AA8C2), danger = Color(0xFFFF6B7A), warning = Color(0xFFE8B45A)
)

private val LightColors = Colors(
    bg = Color(0xFFF4F6FB), surface1 = Color(0xFFFFFFFF), surface2 = Color(0xFFEEF2FA),
    surface3 = Color(0xFFE2E8F4), line = Color(0xFFCFD8E8), brand = Color(0xFF2E63E8),
    brandSoft = Color(0x332E63E8), accent = Color(0xFF0EA892), textMain = Color(0xFF141A2A),
    textSub = Color(0xFF5C6880), danger = Color(0xFFD32F45), warning = Color(0xFFB57A12)
)

private val C: Colors get() = if (Palette.dark) DarkColors else LightColors

val Bg: Color get() = C.bg
val Surface1: Color get() = C.surface1
val Surface2: Color get() = C.surface2
val Surface3: Color get() = C.surface3
val Line: Color get() = C.line
val Brand: Color get() = C.brand
val BrandSoft: Color get() = C.brandSoft
val Accent: Color get() = C.accent
val TextMain: Color get() = C.textMain
val TextSub: Color get() = C.textSub
val Danger: Color get() = C.danger
val Warning: Color get() = C.warning

/**
 * 字体排版随主题生成：原来写成顶层 val，bodySmall/labelSmall 的 color 在类加载时就冻结成深色值，
 * 切浅色主题后这两档文字仍是浅灰白，几乎看不见。
 */
private fun typography(): Typography = Typography(
    displaySmall = TextStyle(fontSize = 30.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp),
    headlineMedium = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.3).sp),
    titleLarge = TextStyle(fontSize = 19.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Medium),
    bodyMedium = TextStyle(fontSize = 13.sp),
    bodySmall = TextStyle(fontSize = 11.sp, color = TextSub),
    labelSmall = TextStyle(fontSize = 10.sp, color = TextSub)
)

@Composable
fun TVBoxTheme(content: @Composable () -> Unit) {
    val systemDark = androidx.compose.foundation.isSystemInDarkTheme()
    // 读取 theme 状态建立订阅，主题变化会触发本 composable 重组
    Palette.theme // 读取以订阅主题变化
    // refresh 会写 Palette.dark 状态：放进 SideEffect，避免在组合阶段产生副作用
    androidx.compose.runtime.SideEffect { Palette.refresh(systemDark) }
    val c = C
    val scheme = if (Palette.dark) darkColorScheme(
        primary = c.brand, onPrimary = Color.White, secondary = c.accent,
        onSecondary = Color.White, background = c.bg, onBackground = c.textMain,
        surface = c.surface1, onSurface = c.textMain, surfaceVariant = c.surface2,
        onSurfaceVariant = c.textSub, outline = c.line, error = c.danger
    ) else lightColorScheme(
        primary = c.brand, onPrimary = Color.White, secondary = c.accent,
        onSecondary = Color.White, background = c.bg, onBackground = c.textMain,
        surface = c.surface1, onSurface = c.textMain, surfaceVariant = c.surface2,
        onSurfaceVariant = c.textSub, outline = c.line, error = c.danger
    )
    MaterialTheme(colorScheme = scheme, typography = typography(), content = content)
}

/** 阿拉伯语场景镜像布局（#36），Compose 侧与 L10n.wrap 的系统侧配置保持一致 */
@Composable
fun RtlProvider(content: @Composable () -> Unit) {
    val direction = if (com.tvbox.os.util.L10n.isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr
    CompositionLocalProvider(LocalLayoutDirection provides direction, content = content)
}
