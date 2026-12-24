package com.tvbox.os.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.tvbox.os.data.Vod
import com.tvbox.os.ui.theme.Bg
import com.tvbox.os.ui.theme.BrandSoft
import com.tvbox.os.ui.theme.Radius
import com.tvbox.os.util.UiMemory
import com.tvbox.os.ui.theme.Brand
import com.tvbox.os.ui.theme.Line
import com.tvbox.os.ui.theme.Surface1
import com.tvbox.os.ui.theme.Surface2
import com.tvbox.os.ui.theme.TextMain
import com.tvbox.os.ui.theme.TextSub
import com.tvbox.os.ui.theme.AppType
import com.tvbox.os.ui.theme.CardShape
import com.tvbox.os.ui.theme.PanelShape
import com.tvbox.os.ui.theme.Space
import com.tvbox.os.ui.theme.softShadow
import com.tvbox.os.util.Perf
import com.tvbox.os.util.tr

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
            .softShadow(shape)
            .clip(shape)
            .background(if (focused) Surface2 else Surface1)
            .border(if (focused) 2.dp else 1.dp, if (focused) Brand else Line, shape)
            .clickable(onClick = onClick),
        content = content
    )
}

/**
 * 统一焦点描边：TV 遥控器选中时在控件外圈画 2dp 品牌色边框。
 * 用于原本没有焦点态处理的 clickable，避免遥控器操作时看不出焦点停在哪。
 */
@Composable
fun Modifier.focusRing(shape: Shape, color: Color = Brand, width: Dp = 2.dp): Modifier {
    var focused by remember { mutableStateOf(false) }
    return this
        .onFocusChanged { focused = it.isFocused }
        .then(if (focused) Modifier.border(width, color, shape) else Modifier)
}

/** 与桌面图标同源的新品牌标记：深空渐变徽章 + 霓虹玻璃屏 + 渐变播放三角 + 底部光条 */
@Composable
fun BrandMark(size: Dp = 32.dp) {
    Box(
        Modifier
            .size(size)
            .clip(RoundedCornerShape(size * 0.26f))
            .background(
                Brush.linearGradient(
                    listOf(Color(0xFF060B1C), Color(0xFF0B1636), Color(0xFF1B1045))
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val w = this.size.width
            // 背景双色光晕
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(Color(0x5522D3EE), Color.Transparent),
                    center = Offset(w * 0.28f, w * 0.26f),
                    radius = w * 0.62f
                ),
                radius = w * 0.62f,
                center = Offset(w * 0.28f, w * 0.26f)
            )
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(Color(0x668B5CF6), Color.Transparent),
                    center = Offset(w * 0.80f, w * 0.74f),
                    radius = w * 0.62f
                ),
                radius = w * 0.62f,
                center = Offset(w * 0.80f, w * 0.74f)
            )
            // 玻璃电视屏
            val sx = w * 0.17f
            val sy = w * 0.18f
            val sw = w * 0.66f
            val sh = w * 0.50f
            val cr = CornerRadius(w * 0.11f, w * 0.11f)
            drawRoundRect(
                brush = Brush.linearGradient(
                    listOf(Color(0xF215295A), Color(0xF60B1736), Color(0xF01A1140)),
                    start = Offset(sx, sy),
                    end = Offset(sx + sw, sy + sh)
                ),
                topLeft = Offset(sx, sy),
                size = Size(sw, sh),
                cornerRadius = cr
            )
            // 霓虹描边（青 → 蓝 → 紫 → 粉）
            drawRoundRect(
                brush = Brush.linearGradient(
                    listOf(Color(0xFF67F5FF), Color(0xFF3B82F6), Color(0xFFA855F7), Color(0xFFF472B6)),
                    start = Offset(sx, sy),
                    end = Offset(sx + sw, sy + sh)
                ),
                topLeft = Offset(sx, sy),
                size = Size(sw, sh),
                cornerRadius = cr,
                style = androidx.compose.ui.graphics.drawscope.Stroke(width = (w * 0.036f).coerceAtLeast(1f))
            )
            // 渐变播放三角
            val cx = w * 0.53f
            val cy = sy + sh * 0.50f
            val tw = w * 0.22f
            val th = w * 0.24f
            val path = Path().apply {
                moveTo(cx - tw * 0.45f, cy - th / 2)
                lineTo(cx - tw * 0.45f, cy + th / 2)
                lineTo(cx + tw * 0.55f, cy)
                close()
            }
            drawPath(
                path = path,
                brush = Brush.linearGradient(
                    listOf(Color(0xFF9AFBFF), Color(0xFF38BDF8), Color(0xFFA855F7)),
                    start = Offset(cx - tw * 0.5f, cy - th / 2),
                    end = Offset(cx + tw * 0.5f, cy + th / 2)
                )
            )
            // 底部光条
            drawRoundRect(
                brush = Brush.linearGradient(
                    listOf(Color(0xFF67F5FF), Color(0xFF3B82F6), Color(0xFFA855F7), Color(0xFFF472B6)),
                    start = Offset(w * 0.34f, 0f),
                    end = Offset(w * 0.66f, 0f)
                ),
                topLeft = Offset(w * 0.36f, w * 0.77f),
                size = Size(w * 0.28f, w * 0.035f),
                cornerRadius = CornerRadius(w * 0.02f, w * 0.02f)
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PosterCard(
    vod: Vod,
    width: Dp? = null,
    source: String? = null,
    focusKey: String? = null,
    onLongClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (focused && !Perf.reduceMotion) 1.04f else 1f, tween(140))
    val requester = remember { FocusRequester() }
    val shape = RoundedCornerShape(Radius.md)
    LaunchedEffect(focusKey) {
        // 只在返回该页面时请求一次，避免重组时反复抢焦点
        if (focusKey != null && UiMemory.focus("last") == focusKey) {
            runCatching { requester.requestFocus() }
            UiMemory.saveFocus("last", "")
        }
    }
    Column(
        modifier
            .focusRequester(requester)
            .onFocusChanged {
                focused = it.isFocused
                if (it.isFocused && focusKey != null) UiMemory.saveFocus("last", focusKey)
            }
            .then(if (width != null) Modifier.width(width) else Modifier.fillMaxWidth())
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .softShadow(shape)
            .clip(shape)
            .background(if (focused) Surface2 else Surface1)
            .border(if (focused) 2.dp else 1.dp, if (focused) Brand else Line, shape)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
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
                        Brush.verticalGradient(0.58f to Color.Transparent, 1f to Color(0xCC000000))
                    )
                )
            } else {
                // 无封面时给一个柔和的品牌渐变占位，不再是死板的灰块
                Box(
                    Modifier.fillMaxSize().background(
                        Brush.linearGradient(listOf(Surface2, Surface1, Surface2))
                    )
                )
            }
            if (vod.remarks.isNotBlank()) {
                Text(
                    vod.remarks,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(7.dp)
                        .background(Color(0xCC000000), RoundedCornerShape(6.dp))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                    color = Color.White,
                    fontSize = AppType.caption,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Column(Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Text(
                vod.name,
                color = TextMain,
                fontSize = AppType.body,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!source.isNullOrBlank()) {
                Text(
                    source,
                    color = TextSub,
                    fontSize = AppType.caption,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 3.dp)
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
                    .focusRing(RoundedCornerShape(6.dp))
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(onClick = onAction)
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }
    }
}

@Composable
fun LoadingBox(text: String = tr("加载中…")) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator(color = Brand, strokeWidth = 2.5.dp, modifier = Modifier.size(26.dp))
            Spacer(Modifier.height(12.dp))
            Text(text, color = TextSub, fontSize = AppType.sub)
        }
    }
}

/** 海报网格骨架屏：加载时先占好版位，避免整页空白闪一下 */
@Composable
fun PosterGridSkeleton(columns: Int = 3, rows: Int = 3, modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "skeleton")
    val alpha by transition.animateFloat(
        initialValue = 0.45f, targetValue = 0.95f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "alpha"
    )
    Column(
        modifier.fillMaxWidth().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        repeat(rows) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                repeat(columns) {
                    Column(
                        Modifier.weight(1f).alpha(alpha)
                            .clip(CardShape).background(Surface1)
                            .border(1.dp, Line.copy(alpha = 0.5f), CardShape)
                    ) {
                        Box(Modifier.fillMaxWidth().aspectRatio(3f / 4f).background(Surface2))
                        Box(Modifier.padding(9.dp).fillMaxWidth(0.72f).height(11.dp).background(Surface2, RoundedCornerShape(4.dp)))
                        Spacer(Modifier.height(7.dp))
                    }
                }
            }
        }
    }
}

/**
 * 统一空态卡片：品牌色圆角图标块 + 居中标题 + 说明 + 主按钮。
 * 与首页无源引导卡保持同一种视觉语言，各内页不再各自画灰框「—」。
 */
@Composable
fun EmptyBox(
    text: String,
    hint: String = "",
    action: String = "",
    onAction: (() -> Unit)? = null,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null
) {
    val shape = PanelShape
    Box(Modifier.fillMaxSize().padding(Space.xxl), contentAlignment = Alignment.Center) {
        Column(
            Modifier
                .widthIn(max = 420.dp)
                .fillMaxWidth()
                .softShadow(shape)
                .background(Surface1, shape)
                .border(1.dp, Line, shape)
                .padding(horizontal = Space.xl, vertical = Space.xxl),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                Modifier
                    .size(52.dp)
                    .background(BrandSoft, RoundedCornerShape(Radius.md))
                    .border(1.dp, Brand.copy(alpha = 0.35f), RoundedCornerShape(Radius.md)),
                contentAlignment = Alignment.Center
            ) {
                if (icon != null) {
                    Icon(icon, contentDescription = null, tint = Brand, modifier = Modifier.size(26.dp))
                } else {
                    BrandMark(30.dp)
                }
            }
            Spacer(Modifier.height(16.dp))
            Text(
                text, color = TextMain, fontSize = AppType.section, fontWeight = FontWeight.SemiBold,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center, lineHeight = 22.sp
            )
            if (hint.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(
                    hint, color = TextSub, fontSize = AppType.sub, lineHeight = 19.sp,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
            }
            if (action.isNotBlank() && onAction != null) {
                Spacer(Modifier.height(18.dp))
                Box(
                    Modifier
                        .focusRing(RoundedCornerShape(Radius.sm), Color.White)
                        .clip(RoundedCornerShape(Radius.sm))
                        .background(Brand)
                        .clickable(onClick = onAction)
                        .padding(horizontal = 22.dp, vertical = 11.dp)
                ) {
                    Text(action, color = Color.White, fontSize = AppType.body, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
fun TopBar(title: String, onBack: (() -> Unit)? = null, right: @Composable () -> Unit = {}) {
    Column(Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Bg, Bg.copy(alpha = 0.96f))))) {
        Row(
            Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (onBack != null) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = tr("返回"), tint = TextMain)
                }
            } else {
                Spacer(Modifier.width(12.dp))
            }
            Text(
                title,
                color = TextMain,
                fontSize = AppType.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            right()
            Spacer(Modifier.width(8.dp))
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Line.copy(alpha = 0.45f)))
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
    val shape = PanelShape
    Column(Modifier.fillMaxWidth().padding(horizontal = Space.lg, vertical = 7.dp)) {
        Text(
            title, color = TextSub, fontSize = AppType.caption, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(start = 4.dp, bottom = 8.dp)
        )
        Column(
            Modifier
                .fillMaxWidth()
                .softShadow(shape)
                .background(Surface1, shape)
                .border(1.dp, Line, shape)
                .padding(15.dp)
        ) { content() }
    }
}

/** 线路 / 小标签胶囊，选中态用品牌色 */
@Composable
fun Pill(text: String, selected: Boolean, enabled: Boolean = true, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(9.dp)
    Box(
        Modifier
            .alpha(if (enabled) 1f else 0.38f)
            .onFocusChanged { if (enabled) focused = it.isFocused }
            .clip(shape)
            .background(if (selected) Brand else if (focused) Surface2 else Surface1, shape)
            .border(
                if (selected || focused) 1.5.dp else 1.dp,
                if (selected) Color.White.copy(alpha = 0.12f) else if (focused) Brand else Line,
                shape
            )
            .clickable(enabled = enabled, onClick = onClick)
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

/**
 * 设置页用的「下拉选择」行：平时只占一行（左侧标签 + 右侧当前值 ▾），
 * 点开后在原地展开选项列表，选中即收起。相比横排一堆 Pill 更省空间，遥控器方向键也能直接操作。
 *
 * @param selectedKey 当前选中项的 key
 * @param options key 到显示文案的映射（显示文案由调用方按当前语言生成）
 */
@Composable
fun SelectRow(
    label: String,
    selectedKey: String,
    options: List<Pair<String, String>>,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    var open by remember { mutableStateOf(false) }
    var focused by remember { mutableStateOf(false) }
    val current = options.firstOrNull { it.first == selectedKey }?.second ?: selectedKey
    val shape = RoundedCornerShape(9.dp)
    Column(modifier.fillMaxWidth().padding(vertical = 5.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(label, color = TextMain, fontSize = AppType.body, modifier = Modifier.weight(1f))
            Spacer(Modifier.width(10.dp))
            Row(
                Modifier
                    .widthIn(min = 96.dp, max = 220.dp)
                    .onFocusChanged { focused = it.isFocused }
                    .clip(shape)
                    .background(if (open) Brand.copy(alpha = 0.18f) else Surface1, shape)
                    .border(
                        if (open || focused) 1.5.dp else 1.dp,
                        if (open || focused) Brand else Line,
                        shape
                    )
                    .clickable(enabled = enabled) { open = !open }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    current,
                    color = if (enabled) if (open) Brand else TextMain else TextSub,
                    fontSize = AppType.sub,
                    fontWeight = if (open) FontWeight.Medium else FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Spacer(Modifier.width(4.dp))
                Icon(
                    Icons.Filled.ArrowDropDown,
                    contentDescription = null,
                    tint = if (open || focused) Brand else TextSub,
                    modifier = Modifier
                        .size(18.dp)
                        .graphicsLayer { rotationZ = if (open) 180f else 0f }
                )
            }
        }
        if (open) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Surface1)
                    .border(1.dp, Line, RoundedCornerShape(10.dp))
                    .padding(vertical = 2.dp)
            ) {
                options.forEach { (key, text) ->
                    val sel = key == selectedKey
                    SelectOptionRow(text = text, selected = sel) {
                        open = false
                        if (!sel) onSelect(key)
                    }
                }
            }
        }
    }
}

/** 设置页用的开关行：整行可点，右侧为紧凑开关 */
@Composable
fun ToggleRow(
    label: String,
    checked: Boolean,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onChange: (Boolean) -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(9.dp)
    Row(
        modifier
            .fillMaxWidth()
            .onFocusChanged { focused = it.isFocused }
            .clip(shape)
            .background(if (focused) Surface2 else Color.Transparent, shape)
            .border(if (focused) 1.5.dp else 0.dp, if (focused) Brand else Color.Transparent, shape)
            .clickable(enabled = enabled) { onChange(!checked) }
            .padding(horizontal = 4.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = if (enabled) TextMain else TextSub, fontSize = 12.sp, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(10.dp))
        Switch(
            checked = checked,
            // 整行已经可点：开关只负责显示，避免同一行出现两个遥控焦点而状态翻两次
            onCheckedChange = null,
            enabled = enabled,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = Brand,
                checkedBorderColor = Brand,
                uncheckedThumbColor = TextSub,
                uncheckedTrackColor = Surface2,
                uncheckedBorderColor = Line
            )
        )
    }
}

/** 下拉选项行：独立处理焦点态，遥控器上下移动时能看清当前选的是哪一项 */
@Composable
private fun SelectOptionRow(text: String, selected: Boolean, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(8.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 2.dp, vertical = 0.5.dp)
            .onFocusChanged { focused = it.isFocused }
            .clip(shape)
            .background(if (focused) Surface2 else Color.Transparent, shape)
            .border(if (focused) 1.5.dp else 0.dp, if (focused) Brand else Color.Transparent, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text,
            color = if (selected || focused) Brand else TextMain,
            fontSize = AppType.body,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            modifier = Modifier.weight(1f)
        )
        if (selected) Icon(
            Icons.Filled.Check, contentDescription = null,
            tint = Brand, modifier = Modifier.size(16.dp)
        )
    }
}
