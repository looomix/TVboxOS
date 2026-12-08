package com.tvbox.os.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

val Bg = Color(0xFF07090D)
val Surface1 = Color(0xFF10141C)
val Surface2 = Color(0xFF171C26)
val Surface3 = Color(0xFF1E2430)
val Line = Color(0xFF232B38)
val Brand = Color(0xFF3E7BFA)
val BrandSoft = Color(0x333E7BFA)
val Accent = Color(0xFF22C3A6)
val TextMain = Color(0xFFF2F5FA)
val TextSub = Color(0xFF98A3B8)
val Danger = Color(0xFFFF6B6B)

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
