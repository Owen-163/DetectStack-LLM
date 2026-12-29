package com.detectstack.llm.core.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * 扫描线效果 - 参考 Web 版 scan-line 动画
 */
@Composable
fun ScanLineEffect(
    modifier: Modifier = Modifier,
    isActive: Boolean = true,
    lineColor: Color = Color(0xFF10B981)
) {
    if (!isActive) return
    val transition = rememberInfiniteTransition(label = "scan")
    val yOffset by transition.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1800, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ), label = "scan_y"
    )
    Canvas(modifier = modifier.fillMaxWidth().height(3.dp)) {
        val y = yOffset * size.height
        drawLine(
            brush = Brush.horizontalGradient(
                colors = listOf(Color.Transparent, lineColor.copy(alpha = 0.8f), Color.Transparent),
                startX = 0f, endX = size.width
            ),
            start = Offset(0f, y), end = Offset(size.width, y), strokeWidth = size.height
        )
    }
}

/**
 * 相机预览覆盖层 - 四角边框 + 扫描线
 */
@Composable
fun CameraOverlay(
    modifier: Modifier = Modifier,
    isScanning: Boolean = false
) {
    Box(modifier = modifier.fillMaxSize()) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val sw = 6.dp.toPx(); val cs = 60.dp.toPx(); val p = 24.dp.toPx()
            val c = Color(0xFF10B981).copy(alpha = 0.6f)
            drawLine(c, Offset(p, p), Offset(p + cs, p), sw)
            drawLine(c, Offset(p, p), Offset(p, p + cs), sw)
            drawLine(c, Offset(size.width - p, p), Offset(size.width - p - cs, p), sw)
            drawLine(c, Offset(size.width - p, p), Offset(size.width - p, p + cs), sw)
            drawLine(c, Offset(p, size.height - p), Offset(p + cs, size.height - p), sw)
            drawLine(c, Offset(p, size.height - p), Offset(p, size.height - p - cs), sw)
            drawLine(c, Offset(size.width - p, size.height - p), Offset(size.width - p - cs, size.height - p), sw)
            drawLine(c, Offset(size.width - p, size.height - p), Offset(size.width - p, size.height - p - cs), sw)
        }
        if (isScanning) { ScanLineEffect(modifier = Modifier.fillMaxSize()) }
    }
}

/**
 * 脉冲圆点 - 状态指示灯
 */
@Composable
fun PulseDot(modifier: Modifier = Modifier, color: Color = Color(0xFF10B981)) {
    val transition = rememberInfiniteTransition(label = "pulse")
    val alpha by transition.animateFloat(
        initialValue = 1f, targetValue = 0.3f,
        animationSpec = infiniteRepeatable(
            animation = tween(1500, easing = LinearEasing), repeatMode = RepeatMode.Reverse
        ), label = "pulse_alpha"
    )
    Canvas(modifier = modifier) {
        drawCircle(color = color.copy(alpha = alpha), radius = size.minDimension / 2)
        drawCircle(color = color.copy(alpha = alpha * 0.3f), radius = size.minDimension / 2 + 4.dp.toPx())
    }
}
