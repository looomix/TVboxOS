package com.tvbox.os.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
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
import com.tvbox.os.util.isTvUi

/**
 * 颜色不再是常量，而是由 [Palette.dark] 状态驱动：设置页切换主题时更新一次状态，
 * 所有引用这些 val 的 composable 会随重组自动换色，无需逐个改界面。
 */
object Palette {
    /**
     * 可选主题编号：
     * 0 深色 / 1 浅色 / 2 跟随系统（默认）/ 3 极夜黑 / 4 墨绿 / 5 琥珀 / 6 紫罗兰 / 7 晨雾白 / 8 暖阳米
     */
    const val MAX_THEME = 8
    const val FOLLOW_SYSTEM = 2

    /** 可观察状态，改一次全应用重组换色 */
    var theme by mutableStateOf(FOLLOW_SYSTEM)
        private set

    var dark by mutableStateOf(true)
        private set

    /** 解析后实际使用的配色下标（对应 [PALETTES]），可观察状态 */
    var active by mutableStateOf(0)
        private set

    /** 设置页调用：持久化 + 立即生效（跟随系统时由 TVBoxTheme 重组用真实系统值纠正） */
    fun applyTheme(value: Int) {
        theme = value.coerceIn(0, MAX_THEME)
        if (Store.isReady) Store.theme = theme
        refresh(true)
    }

    /** 应用启动时同步一次 */
    fun initFromStore() {
        theme = (if (Store.isReady) Store.theme else FOLLOW_SYSTEM).coerceIn(0, MAX_THEME)
    }

    fun refresh(systemDark: Boolean) {
        active = when (theme) {
            0 -> 0
            1 -> 1
            FOLLOW_SYSTEM -> if (systemDark) 0 else 1
            3 -> 2
            4 -> 3
            5 -> 4
            6 -> 5
            7 -> 6
            8 -> 7
            else -> if (systemDark) 0 else 1
        }
        dark = PALETTES[active].dark
    }
}

private data class Colors(
    val bg: Color, val surface1: Color, val surface2: Color, val surface3: Color,
    val line: Color, val brand: Color, val brandSoft: Color, val accent: Color,
    val textMain: Color, val textSub: Color, val danger: Color, val warning: Color,
    val dark: Boolean = true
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
    textSub = Color(0xFF5C6880), danger = Color(0xFFD32F45), warning = Color(0xFFB57A12),
    dark = false
)

/** 极夜黑：纯黑 OLED 底 + 亮蓝点缀 */
private val MidnightColors = Colors(
    bg = Color(0xFF000000), surface1 = Color(0xFF0B0D12), surface2 = Color(0xFF141821),
    surface3 = Color(0xFF1E2430), line = Color(0xFF2A3140), brand = Color(0xFF5B8CFF),
    brandSoft = Color(0x335B8CFF), accent = Color(0xFF34D399), textMain = Color(0xFFF3F5FA),
    textSub = Color(0xFF98A2B3), danger = Color(0xFFFF5D6C), warning = Color(0xFFF0B44C)
)

/** 墨绿：深森林绿底 + 金色点缀 */
private val ForestColors = Colors(
    bg = Color(0xFF06130F), surface1 = Color(0xFF0B1F19), surface2 = Color(0xFF123027),
    surface3 = Color(0xFF1A4034), line = Color(0xFF245344), brand = Color(0xFF2FBF8F),
    brandSoft = Color(0x332FBF8F), accent = Color(0xFFD9B45A), textMain = Color(0xFFF0F7F3),
    textSub = Color(0xFF9AB5A8), danger = Color(0xFFFF6B6B), warning = Color(0xFFF2C14E)
)

/** 琥珀：暖棕底 + 暖橙点缀 */
private val AmberColors = Colors(
    bg = Color(0xFF140E08), surface1 = Color(0xFF1F1610), surface2 = Color(0xFF2B1F16),
    surface3 = Color(0xFF3A2A1D), line = Color(0xFF4D3927), brand = Color(0xFFE8A13C),
    brandSoft = Color(0x33E8A13C), accent = Color(0xFFFFD166), textMain = Color(0xFFFBF4EA),
    textSub = Color(0xFFC0A992), danger = Color(0xFFFF6E6E), warning = Color(0xFFF4C95D)
)

/** 紫罗兰：深紫底 + 薰衣草紫点缀 */
private val VioletColors = Colors(
    bg = Color(0xFF0D0A1A), surface1 = Color(0xFF17122B), surface2 = Color(0xFF221B3D),
    surface3 = Color(0xFF2E2552), line = Color(0xFF3E3468), brand = Color(0xFF9B7BFF),
    brandSoft = Color(0x339B7BFF), accent = Color(0xFFF0A6CA), textMain = Color(0xFFF5F2FF),
    textSub = Color(0xFFA9A0C8), danger = Color(0xFFFF6B8B), warning = Color(0xFFF3B95C)
)

/** 晨雾白：浅色冷雾绿底 + 松石绿主色 */
private val MistColors = Colors(
    bg = Color(0xFFEEF3F2), surface1 = Color(0xFFFFFFFF), surface2 = Color(0xFFE2ECEA),
    surface3 = Color(0xFFD3E1DE), line = Color(0xFFBDD0CC), brand = Color(0xFF1F7A6C),
    brandSoft = Color(0x331F7A6C), accent = Color(0xFFD97706), textMain = Color(0xFF12211E),
    textSub = Color(0xFF546B67), danger = Color(0xFFC62839), warning = Color(0xFF9A6A0B),
    dark = false
)

/** 暖阳米：暖米色纸张底 + 陶土橙主色 */
private val SandColors = Colors(
    bg = Color(0xFFF7F2E8), surface1 = Color(0xFFFFFCF6), surface2 = Color(0xFFF1E9DB),
    surface3 = Color(0xFFE6DAC6), line = Color(0xFFD5C5AC), brand = Color(0xFFB45309),
    brandSoft = Color(0x33B45309), accent = Color(0xFF2E7D6B), textMain = Color(0xFF2A2016),
    textSub = Color(0xFF75634E), danger = Color(0xFFC0392B), warning = Color(0xFF8A5A00),
    dark = false
)

/** 下标与 [Palette.refresh] 的映射保持一致 */
private val PALETTES = listOf(
    DarkColors, LightColors, MidnightColors, ForestColors,
    AmberColors, VioletColors, MistColors, SandColors
)

private val C: Colors get() = PALETTES[Palette.active]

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
fun TVBoxTheme(systemDarkOverride: Boolean? = null, content: @Composable () -> Unit) {
    // 固定了 uiMode 的 Activity 在系统切换深浅色时不会重建，isSystemInDarkTheme() 读到的配置可能滞后；
    // 调用方可通过 onConfigurationChanged 把最新的系统深浅色传进来覆盖。
    val systemDark = systemDarkOverride ?: androidx.compose.foundation.isSystemInDarkTheme()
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
    // 手机端统一放大字号：电视端按远距离观看设计，同一套 sp 直接放到手机上偏小。
    // 乘在系统 fontScale 之上（尊重用户的系统字号设置），并设上限，避免连同系统大字号一起撑破布局。
    val mobile = !LocalContext.current.isTvUi()
    val density = LocalDensity.current
    val scaledDensity = if (mobile) {
        Density(density.density, (density.fontScale * MOBILE_FONT_SCALE).coerceAtMost(MOBILE_FONT_SCALE_MAX))
    } else density
    CompositionLocalProvider(
        LocalDensity provides scaledDensity,
        LocalMobileFont provides mobile
    ) {
        MaterialTheme(colorScheme = scheme, typography = typography(), content = content)
    }
}

/** 手机端字号在系统 fontScale 基础上再放大的系数：电视端按远距离观看设计，同一套 sp 搬到手机上偏小 */
private const val MOBILE_FONT_SCALE = 1.18f

/** 放大后的 fontScale 上限，避免系统已调大字号时继续放大撑破布局 */
private const val MOBILE_FONT_SCALE_MAX = 1.45f

/** 当前是否使用放大的手机字号（供需要单独判断的界面复用） */
val LocalMobileFont: ProvidableCompositionLocal<Boolean> = compositionLocalOf { false }

/** 阿拉伯语场景镜像布局（#36），Compose 侧与 L10n.wrap 的系统侧配置保持一致 */
@Composable
fun RtlProvider(content: @Composable () -> Unit) {
    val direction = if (com.tvbox.os.util.L10n.isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr
    CompositionLocalProvider(LocalLayoutDirection provides direction, content = content)
}
