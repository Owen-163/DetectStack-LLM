package com.detectstack.llm.feature.crop

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// 钉钉绿色主题
private val DingTalkGreen = Color(0xFF10B981)
private val DingTalkBg = Color(0xFFF5F7FA)
private val DingTalkCard = Color.White
private val DingTalkTextPrimary = Color(0xFF333333)
private val DingTalkTextSecondary = Color(0xFF999999)

private data class CropItem(
    val name: String,
    val emoji: String,
    val description: String
)

private val crops = listOf(
    CropItem("黄瓜", "🥒", "葫芦科常见蔬菜"),
    CropItem("番茄", "🍅", "茄科一年生植物"),
    CropItem("辣椒", "🌶️", "茄科辣椒属植物"),
    CropItem("茄子", "🍆", "茄科常见蔬菜"),
    CropItem("白菜", "🥬", "十字花科蔬菜"),
    CropItem("苹果", "🍎", "蔷薇科水果"),
    CropItem("葡萄", "🍇", "葡萄科藤本水果"),
    CropItem("草莓", "🍓", "蔷薇科浆果")
)

@Composable
fun CropSelectionScreen(
    onCropSelected: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    // 处理系统返回键
    BackHandler(enabled = true) {
        onBack()
    }

    var showContent by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        showContent = true
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(DingTalkBg)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // 顶部导航栏
            AnimatedVisibility(
                visible = showContent,
                enter = fadeIn(tween(400))
            ) {
                CropTopBar(title = "选择作物", onBack = onBack)
            }

            // 作物网格
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 12.dp)
                    .padding(top = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 16.dp)
            ) {
                itemsIndexed(crops) { index, crop ->
                    AnimatedVisibility(
                        visible = showContent,
                        enter = fadeIn(tween(400, delayMillis = 200 + index * 60)) + slideInVertically(
                            animationSpec = spring(stiffness = Spring.StiffnessLow),
                            initialOffsetY = { it / 3 }
                        )
                    ) {
                        CropCard(crop = crop, onClick = { onCropSelected(crop.name) })
                    }
                }
            }
        }
    }
}

@Composable
private fun CropTopBar(title: String, onBack: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                brush = Brush.horizontalGradient(
                    colors = listOf(DingTalkGreen, DingTalkGreen.copy(alpha = 0.9f))
                )
            )
            .padding(horizontal = 4.dp)
            .padding(top = 48.dp, bottom = 12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    Icons.Default.ArrowBack,
                    contentDescription = "返回",
                    tint = Color.White,
                    modifier = Modifier.size(24.dp)
                )
            }
            Text(
                title,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
        }
    }
}

@Composable
private fun CropCard(crop: CropItem, onClick: () -> Unit) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.96f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "card_scale"
    )

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            ),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = DingTalkCard),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 20.dp, horizontal = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // 作物图标
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(DingTalkGreen.copy(alpha = 0.1f)),
                contentAlignment = Alignment.Center
            ) {
                Text(crop.emoji, fontSize = 30.sp)
            }

            Spacer(modifier = Modifier.height(12.dp))

            // 作物名称
            Text(
                crop.name,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                color = DingTalkTextPrimary,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(4.dp))

            // 描述
            Text(
                crop.description,
                fontSize = 12.sp,
                color = DingTalkTextSecondary,
                textAlign = TextAlign.Center
            )
        }
    }
}
