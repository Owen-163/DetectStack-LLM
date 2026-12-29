package com.detectstack.llm.core.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 闪光效果 Modifier - 参考 Web 版 shimmer 加载动画
 */
@Composable
fun Modifier.shimmerEffect(
    shimmerColor: Color = Color(0xFFE0E0E0)
): Modifier {
    val transition = rememberInfiniteTransition(label = "shimmer")
    val translateAnim by transition.animateFloat(
        initialValue = -300f,
        targetValue = 1000f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = 1200,
                easing = LinearEasing
            ),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmer_translate"
    )

    val shimmerBrush = Brush.linearGradient(
        colors = listOf(
            shimmerColor.copy(alpha = 0.6f),
            shimmerColor.copy(alpha = 0.2f),
            shimmerColor.copy(alpha = 0.6f)
        ),
        start = Offset(translateAnim, 0f),
        end = Offset(translateAnim + 300f, 0f)
    )

    return this.background(shimmerBrush)
}

/**
 * 骨架屏条形 - 单行占位
 */
@Composable
fun ShimmerBar(
    modifier: Modifier = Modifier,
    height: Dp = 16.dp,
    cornerRadius: Dp = 8.dp
) {
    Box(
        modifier = modifier
            .height(height)
            .fillMaxWidth()
            .clip(RoundedCornerShape(cornerRadius))
            .shimmerEffect()
    )
}

/**
 * 骨架屏卡片 - 检测结果加载占位
 */
@Composable
fun ShimmerDetectionCard(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(16.dp)
    ) {
        // 图片占位
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(200.dp)
                .clip(RoundedCornerShape(16.dp))
                .shimmerEffect()
        )
        Spacer(modifier = Modifier.height(12.dp))
        // 标题行
        ShimmerBar(height = 20.dp, cornerRadius = 6.dp)
        Spacer(modifier = Modifier.height(8.dp))
        // 内容行
        Row {
            ShimmerBar(modifier = Modifier.weight(1f), height = 14.dp, cornerRadius = 4.dp)
            Spacer(modifier = Modifier.width(12.dp))
            ShimmerBar(modifier = Modifier.weight(0.6f), height = 14.dp, cornerRadius = 4.dp)
        }
        Spacer(modifier = Modifier.height(12.dp))
        // 严重程度徽章占位
        Row {
            Box(modifier = Modifier.width(80.dp).height(24.dp).clip(RoundedCornerShape(12.dp)).shimmerEffect())
            Spacer(modifier = Modifier.width(8.dp))
            Box(modifier = Modifier.width(100.dp).height(24.dp).clip(RoundedCornerShape(12.dp)).shimmerEffect())
        }
    }
}

/**
 * 骨架屏卡片 - 诊断建议加载占位
 */
@Composable
fun ShimmerAdviceCard(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(16.dp)
    ) {
        ShimmerBar(modifier = Modifier.fillMaxWidth(0.5f), height = 20.dp, cornerRadius = 6.dp)
        Spacer(modifier = Modifier.height(16.dp))
        repeat(3) {
            ShimmerBar(height = 14.dp, cornerRadius = 4.dp)
            Spacer(modifier = Modifier.height(8.dp))
            ShimmerBar(modifier = Modifier.fillMaxWidth(0.85f), height = 14.dp, cornerRadius = 4.dp)
            Spacer(modifier = Modifier.height(8.dp))
            ShimmerBar(modifier = Modifier.fillMaxWidth(0.65f), height = 14.dp, cornerRadius = 4.dp)
            if (it < 2) Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

/**
 * 骨架屏 - 统计卡片
 */
@Composable
fun ShimmerStatCard(modifier: Modifier = Modifier) {
    Column(modifier = modifier.padding(16.dp)) {
        ShimmerBar(modifier = Modifier.fillMaxWidth(0.5f), height = 12.dp, cornerRadius = 4.dp)
        Spacer(modifier = Modifier.height(8.dp))
        ShimmerBar(modifier = Modifier.fillMaxWidth(0.4f), height = 28.dp, cornerRadius = 6.dp)
    }
}
