package com.tvbox.os.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 统一设计规范（字号 / 圆角 / 间距），避免各页面各写一套数字。
 * 字号随手机端 MOBILE_FONT_SCALE 统一放大后仍保持层级关系：
 * title > section > body > sub > caption。
 */
object AppType {
    val title = 24.sp
    val titleSmall = 20.sp
    val section = 15.sp
    val body = 13.sp
    val sub = 12.sp
    val caption = 11.sp
}

object Radius {
    val sm: Dp = 10.dp
    val md: Dp = 14.dp
    val lg: Dp = 18.dp
    val xl: Dp = 22.dp
}

object Space {
    val xs: Dp = 4.dp
    val sm: Dp = 8.dp
    val md: Dp = 12.dp
    val lg: Dp = 16.dp
    val xl: Dp = 20.dp
    val xxl: Dp = 24.dp
}

/**
 * 浅色主题下的柔和投影：浅色卡片只靠 1dp 边框容易糊在一起，加一层低透明度阴影拉开层次；
 * 深色主题保持扁平（靠表面提亮 + 边框），避免发灰。
 */
fun Modifier.softShadow(shape: Shape, elevation: Dp = 6.dp): Modifier =
    if (Palette.dark) this else this.shadow(
        elevation = elevation,
        shape = shape,
        clip = false,
        ambientColor = Color(0x14000000),
        spotColor = Color(0x22000000)
    )

/** 常用圆角卡片形状（全部从四档 token 取） */
val CardShape get() = RoundedCornerShape(Radius.md)
val PanelShape get() = RoundedCornerShape(Radius.lg)
val HeroShape get() = RoundedCornerShape(Radius.xl)