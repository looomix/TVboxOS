package com.tvbox.os.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val Bg = Color(0xFF0B0D12)
val Surface1 = Color(0xFF141822)
val Surface2 = Color(0xFF1B2130)
val Line = Color(0xFF262E3E)
val Brand = Color(0xFF2E7BFF)
val TextMain = Color(0xFFEDEFF5)
val TextSub = Color(0xFF9AA4B8)

private val scheme = darkColorScheme(
    primary = Brand,
    onPrimary = Color.White,
    secondary = Color(0xFF57C3A7),
    background = Bg,
    onBackground = TextMain,
    surface = Surface1,
    onSurface = TextMain,
    surfaceVariant = Surface2,
    onSurfaceVariant = TextSub,
    outline = Line
)

@Composable
fun TVBoxTheme(content: @Composable () -> Unit) {
    // 大屏影音场景固定深色，避免电视上亮色刺眼
    @Suppress("UNUSED_EXPRESSION")
    isSystemInDarkTheme()
    MaterialTheme(colorScheme = scheme, content = content)
}
