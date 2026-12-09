package com.tvbox.os.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.tvbox.os.data.Vod
import com.tvbox.os.ui.theme.Accent
import com.tvbox.os.ui.theme.Brand
import com.tvbox.os.ui.theme.Line
import com.tvbox.os.ui.theme.Surface1
import com.tvbox.os.ui.theme.Surface2
import com.tvbox.os.ui.theme.TextMain
import com.tvbox.os.ui.theme.TextSub
import com.tvbox.os.util.Perf

/** 统一焦点表现：缩放 + 描边 + 提亮 */
@Composable
fun MediaCard(
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    shape: RoundedCornerShape = RoundedCornerShape(14.dp),
    content: @Composable BoxScope.() -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (focused && !Perf.reduceMotion) 1.03f else 1f, tween(140))
    Box(
        modifier
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .onFocusChanged { focused = it.isFocused }
            .clip(shape)
            .background(if (focused) Surface2 else Surface1)
            .border(if (focused) 2.dp else 1.dp, if (focused) Brand else Line, shape)
            .clickable(onClick = onClick),
        content = content
    )
}

/** 与桌面图标同源的品牌标记：电视外框 + 播放三角 */
@Composable
fun BrandMark(size: Dp = 32.dp) {
    Box(
        Modifier
            .size(size)
            .background(
                Brush.linearGradient(listOf(Color(0xFF3474F8), Color(0xFF7056FF))),
                RoundedCornerShape(size * 0.28f)
            ),
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val w = this.size.width
            val stroke = w * 0.055f
            val left = w * 0.14f
            val right = w * 0.86f
            val top = w * 0.24f
            val bottom = w * 0.62f
            drawRoundRect(
                color = Color.White,
                topLeft = Offset(left, top),
                size = Size(right - left, bottom - top),
                cornerRadius = CornerRadius(w * 0.06f, w * 0.06f),
                style = Stroke(width = stroke)
            )
            // 底座
            drawRoundRect(
                color = Color.White,
                topLeft = Offset(w * 0.38f, w * 0.68f),
                size = Size(w * 0.24f, w * 0.035f),
                cornerRadius = CornerRadius(w * 0.02f, w * 0.02f)
            )
            drawRoundRect(
                color = Color.White,
                topLeft = Offset(w * 0.475f, w * 0.62f),
                size = Size(w * 0.05f, w * 0.07f),
                cornerRadius = CornerRadius(w * 0.012f, w * 0.012f)
            )
            // 播放三角
            val cx = w * 0.5f
            val cy = (top + bottom) / 2
            val tw = w * 0.22f
            val th = w * 0.26f
            val path = Path().apply {
                moveTo(cx - tw / 2, cy - th / 2)
                lineTo(cx - tw / 2, cy + th / 2)
                lineTo(cx + tw / 2, cy)
                close()
            }
            drawPath(path, color = Accent)
        }
    }
}

@Composable
fun PosterCard(vod: Vod, width: Dp = 140.dp, source: String? = null, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (focused && !Perf.reduceMotion) 1.04f else 1f, tween(140))
    Column(
        Modifier
            .width(width)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .onFocusChanged { focused = it.isFocused }
            .clip(RoundedCornerShape(12.dp))
            .background(if (focused) Surface2 else Surface1)
            .border(if (focused) 2.dp else 1.dp, if (focused) Brand else Line, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
    ) {
        Box(Modifier.fillMaxWidth().aspectRatio(3f / 4f).background(Surface2)) {
            if (vod.pic.isNotBlank()) {
                AsyncImage(
                    model = vod.pic,
                    contentDescription = vod.name,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
                Box(
                    Modifier.fillMaxSize().background(
                        Brush.verticalGradient(0.55f to Color.Transparent, 1f to Color(0xCC000000))
                    )
                )
            }
            if (vod.remarks.isNotBlank()) {
                Text(
                    vod.remarks,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(7.dp)
                        .background(Color(0xCC000000), RoundedCornerShape(5.dp))
                        .padding(horizontal = 5.dp, vertical = 2.dp),
                    color = Color.White,
                    fontSize = 10.sp
                )
            }
        }
        Column(Modifier.padding(horizontal = 9.dp, vertical = 7.dp)) {
            Text(
                vod.name,
                color = TextMain,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!source.isNullOrBlank()) {
                Text(
                    source,
                    color = TextSub,
                    fontSize = 9.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }
        }
    }
}

@Composable
fun SectionHeader(title: String, subtitle: String = "", action: String? = null, onAction: (() -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().padding(start = 20.dp, end = 16.dp, top = 18.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.width(3.dp).height(14.dp).background(Brand, RoundedCornerShape(2.dp)))
        Spacer(Modifier.width(9.dp))
        Text(title, color = TextMain, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        if (subtitle.isNotBlank()) {
            Spacer(Modifier.width(8.dp))
            Text(subtitle, color = TextSub, fontSize = 11.sp)
        }
        Spacer(Modifier.weight(1f))
        if (action != null && onAction != null) {
            Text(
                action,
                color = TextSub,
                fontSize = 11.sp,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(onClick = onAction)
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }
    }
}

@Composable
fun Chip(text: String, selected: Boolean, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Box(
        Modifier
            .onFocusChanged { focused = it.isFocused }
            .clip(RoundedCornerShape(50))
            .background(if (selected) com.tvbox.os.ui.theme.BrandSoft else Surface1)
            .border(
                if (selected) 1.dp else if (focused) 2.dp else 1.dp,
                if (selected) Brand else if (focused) TextMain else Line,
                RoundedCornerShape(50)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 7.dp)
    ) {
        Text(
            text,
            color = if (selected) Brand else if (focused) TextMain else TextSub,
            fontSize = 12.sp,
            maxLines = 1
        )
    }
}

@Composable
fun LoadingBox(text: String = "加载中…") {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator(color = Brand, strokeWidth = 2.5.dp, modifier = Modifier.size(26.dp))
            Spacer(Modifier.height(12.dp))
            Text(text, color = TextSub, fontSize = 12.sp)
        }
    }
}

@Composable
fun EmptyBox(text: String, hint: String = "") {
    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                Modifier.size(40.dp).background(Surface2, RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) { Text("—", color = TextSub, fontSize = 18.sp) }
            Spacer(Modifier.height(12.dp))
            Text(text, color = TextMain, fontSize = 13.sp)
            if (hint.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(hint, color = TextSub, fontSize = 11.sp)
            }
        }
    }
}

@Composable
fun TopBar(title: String, onBack: (() -> Unit)? = null, right: @Composable () -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().height(54.dp).padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (onBack != null) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回", tint = TextMain)
            }
        } else {
            Spacer(Modifier.width(12.dp))
        }
        Text(
            title,
            color = TextMain,
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        right()
    }
}

@Composable
fun TextButtonSmall(text: String, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Box(
        Modifier
            .onFocusChanged { focused = it.isFocused }
            .background(if (focused) Surface2 else Surface1, RoundedCornerShape(9.dp))
            .border(if (focused) 2.dp else 1.dp, if (focused) Brand else Line, RoundedCornerShape(9.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 13.dp, vertical = 8.dp)
    ) {
        Text(text, color = TextMain, fontSize = 12.sp)
    }
}

/** 设置页分组卡片 */
@Composable
fun Panel(title: String, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
        Text(title, color = TextSub, fontSize = 11.sp, modifier = Modifier.padding(start = 4.dp, bottom = 8.dp))
        Column(
            Modifier
                .fillMaxWidth()
                .background(Surface1, RoundedCornerShape(14.dp))
                .border(1.dp, Line, RoundedCornerShape(14.dp))
                .padding(14.dp)
        ) { content() }
    }
}

@Composable
fun Dot(color: Color, size: Dp = 6.dp) {
    Box(Modifier.size(size).background(color, RoundedCornerShape(size / 2)))
}

@Composable
fun Tag(text: String, color: Color = Accent) {
    Text(
        text,
        modifier = Modifier
            .background(color.copy(alpha = 0.14f), RoundedCornerShape(5.dp))
            .padding(horizontal = 6.dp, vertical = 2.dp),
        color = color,
        fontSize = 10.sp
    )
}

/** 线路 / 小标签胶囊，选中态用品牌色 */
@Composable
fun Pill(text: String, selected: Boolean, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(9.dp)
    Box(
        Modifier
            .onFocusChanged { focused = it.isFocused }
            .clip(shape)
            .background(if (selected) Brand else if (focused) Surface2 else Surface1, shape)
            .border(
                if (selected || focused) 1.5.dp else 1.dp,
                if (selected) Color.White.copy(alpha = 0.12f) else if (focused) Brand else Line,
                shape
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 13.dp, vertical = 8.dp)
    ) {
        Text(
            text,
            color = if (selected) Color.White else if (focused) TextMain else TextSub,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
            maxLines = 1
        )
    }
}

@Composable
fun PageTitle(title: String, subtitle: String = "", trailing: @Composable () -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().padding(start = 20.dp, end = 16.dp, top = 18.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = TextMain, fontSize = 24.sp, fontWeight = FontWeight.Bold)
            if (subtitle.isNotBlank()) {
                Text(subtitle, color = TextSub, fontSize = 11.sp, modifier = Modifier.padding(top = 2.dp))
            }
        }
        trailing()
    }
}
