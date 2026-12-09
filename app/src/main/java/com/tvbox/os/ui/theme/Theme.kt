package com.tvbox.os.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/** 与桌面图标同源的深蓝紫 + 青绿配色体系 */
val Bg = Color(0xFF070A14)
val Surface1 = Color(0xFF0F1626)
val Surface2 = Color(0xFF182239)
val Surface3 = Color(0xFF222E49)
val Line = Color(0xFF2A3956)
val Brand = Color(0xFF4A82FF)
val BrandSoft = Color(0x334A82FF)
val Accent = Color(0xFF2DD4BF)
val TextMain = Color(0xFFF5F7FC)
val TextSub = Color(0xFF9AA8C2)
val Danger = Color(0xFFFF6B7A)
val Warning = Color(0xFFE8B45A)

private val scheme = darkColorScheme(
    primary = Brand,
    onPrimary = Color.White,
    secondary = Accent,
    onSecondary = Color.White,
    background = Bg,
    onBackground = TextMain,
    surface = Surface1,
    onSurface = TextMain,
    surfaceVariant = Surface2,
    onSurfaceVariant = TextSub,
    outline = Line,
    error = Danger
)

private val type = Typography(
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
    MaterialTheme(colorScheme = scheme, typography = type, content = content)
}
