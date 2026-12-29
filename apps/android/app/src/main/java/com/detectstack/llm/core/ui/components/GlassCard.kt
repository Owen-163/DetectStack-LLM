package com.detectstack.llm.core.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.detectstack.llm.core.ui.theme.GlassBorder

/**
 * 玻璃拟态卡片 - 参考 Web 版 glass 样式
 * background: rgba(255,255,255,0.75)
 * backdrop-filter: blur(16px)
 * border: 1px solid rgba(255,255,255,0.3)
 *
 * Android 上无法真正实现 backdrop-filter blur，
 * 用半透明白色渐变 + 白色边框 + 阴影来模拟
 */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 24.dp,
    alpha: Float = 0.85f,   // 透明度 - 参考 Web 版 glass-strong
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .shadow(
                elevation = 12.dp,
                shape = RoundedCornerShape(cornerRadius),
                ambientColor = Color(0xFF10B981).copy(alpha = 0.08f),
                spotColor = Color.Black.copy(alpha = 0.06f)
            )
            .clip(RoundedCornerShape(cornerRadius))
            .background(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = alpha),
                        Color.White.copy(alpha = alpha * 0.92f)
                    )
                )
            )
            .clip(RoundedCornerShape(cornerRadius))
            .padding(16.dp),
        content = content
    )
}

/**
 * 带绿色边框的玻璃卡片 - 用于需要强调的区域
 */
@Composable
fun GlassCardBordered(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 20.dp,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .shadow(
                elevation = 8.dp,
                shape = RoundedCornerShape(cornerRadius),
                ambientColor = Color(0xFF10B981).copy(alpha = 0.1f),
                spotColor = Color(0xFF10B981).copy(alpha = 0.05f)
            )
            .clip(RoundedCornerShape(cornerRadius))
            .background(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.82f),
                        Color.White.copy(alpha = 0.75f)
                    )
                )
            )
            .padding(16.dp),
        content = content
    )
}
