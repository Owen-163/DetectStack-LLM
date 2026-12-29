package com.detectstack.llm.feature.splash

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.sin
import kotlin.random.Random

@Composable
fun SplashScreen(
    onSplashFinished: () -> Unit
) {
    // Logo缩放动画
    val scale = remember { Animatable(0.5f) }
    // 透明度动画
    val alpha = remember { Animatable(0f) }

    // 金色粒子动画
    val infiniteTransition = rememberInfiniteTransition(label = "splash_particles")
    val particlePhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 2f * Math.PI.toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(4000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "particle_phase"
    )

    // 生成固定的粒子数据
    val particles = remember {
        List(30) {
            ParticleData(
                x = Random.nextFloat(),
                y = Random.nextFloat(),
                speed = 0.3f + Random.nextFloat() * 1.2f,
                size = 2f + Random.nextFloat() * 5f,
                alpha = 0.15f + Random.nextFloat() * 0.35f
            )
        }
    }

    // 启动动画
    LaunchedEffect(Unit) {
        // 同时执行缩放和透明度动画
        launch {
            scale.animateTo(
                targetValue = 1f,
                animationSpec = tween(500, easing = { it * it }) // 缓动动画
            )
        }
        launch {
            alpha.animateTo(
                targetValue = 1f,
                animationSpec = tween(300)
            )
        }
        // 停留一段时间，总计约1秒
        delay(500)
        // 进入主界面
        onSplashFinished()
    }

    Box(
        modifier = Modifier.fillMaxSize()
    ) {
        // 深绿色渐变背景
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFF064E3B),
                            Color(0xFF047857),
                            Color(0xFF059669),
                            Color(0xFF047857)
                        )
                    )
                )
        )

        // 金色粒子层
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .blur(1.dp)
        ) {
            particles.forEach { p ->
                val x = p.x * size.width
                val yOffset = (particlePhase * p.speed) % 1f
                val y = ((p.y + yOffset) % 1f) * size.height
                val a = p.alpha * (0.5f + 0.5f * sin(particlePhase * p.speed * 3))
                drawCircle(
                    color = Color(0xFFFBBF24).copy(alpha = a),
                    radius = p.size.dp.toPx(),
                    center = Offset(x, y)
                )
            }
        }

        // 装饰性模糊光圈
        Box(
            modifier = Modifier
                .size(250.dp)
                .align(Alignment.TopStart)
                .padding(top = 80.dp, start = 30.dp)
                .blur(70.dp)
                .background(
                    Color(0xFF10B981).copy(alpha = 0.2f),
                    CircleShape
                )
        )
        Box(
            modifier = Modifier
                .size(200.dp)
                .align(Alignment.BottomEnd)
                .padding(bottom = 120.dp, end = 30.dp)
                .blur(60.dp)
                .background(
                    Color(0xFFFBBF24).copy(alpha = 0.1f),
                    CircleShape
                )
        )

        // 中心内容
        Column(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = scale.value
                    scaleY = scale.value
                    this.alpha = alpha.value
                },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            // Logo - 带发光效果
            Box(
                modifier = Modifier
                    .size(120.dp)
                    .shadow(
                        elevation = 30.dp,
                        shape = RoundedCornerShape(32.dp),
                        ambientColor = Color(0xFF10B981).copy(alpha = 0.4f),
                        spotColor = Color(0xFF10B981).copy(alpha = 0.2f)
                    )
                    .clip(RoundedCornerShape(32.dp))
                    .background(
                        brush = Brush.linearGradient(
                            colors = listOf(
                                Color(0xFF10B981),
                                Color(0xFF059669),
                                Color(0xFF047857)
                            )
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = " ",
                    fontSize = 64.sp
                )
            }

            Spacer(modifier = Modifier.height(32.dp))

            // 标题
            Text(
                text = "DetectStack-LLM",
                fontSize = 32.sp,
                fontWeight = FontWeight.Black,
                color = Color.White,
                letterSpacing = 4.sp
            )

            Spacer(modifier = Modifier.height(12.dp))

            // 副标题
            Text(
                text = "目标检测与大模型协同分析",
                fontSize = 18.sp,
                fontWeight = FontWeight.Medium,
                color = Color.White.copy(alpha = 0.85f)
            )

            Spacer(modifier = Modifier.height(8.dp))

            // 装饰线
            Box(
                modifier = Modifier
                    .size(width = 60.dp, height = 4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(
                        brush = Brush.horizontalGradient(
                            colors = listOf(
                                Color(0xFFFBBF24),
                                Color(0xFFF59E0B)
                            )
                        )
                    )
            )
        }

        // 底部团队信息
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 60.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "MDM · LXY · ZJH",
                fontSize = 14.sp,
                color = Color.White.copy(alpha = 0.6f)
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Powered by AI",
                fontSize = 12.sp,
                color = Color.White.copy(alpha = 0.4f)
            )
        }
    }
}

/** 粒子数据 */
private data class ParticleData(
    val x: Float,
    val y: Float,
    val speed: Float,
    val size: Float,
    val alpha: Float
)
