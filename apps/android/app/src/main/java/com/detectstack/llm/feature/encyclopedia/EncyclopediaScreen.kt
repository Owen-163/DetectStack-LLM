package com.detectstack.llm.feature.encyclopedia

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PieChart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.detectstack.llm.core.ui.theme.BlackRotColor
import com.detectstack.llm.core.ui.theme.DowneyMildewColor
import com.detectstack.llm.core.ui.theme.EscaColor
import com.detectstack.llm.core.ui.theme.HealthyColor
import com.detectstack.llm.core.ui.theme.LeafBlightColor

private data class DiseaseInfo(
    val name: String,
    val english: String,
    val emoji: String,
    val color: Color,
    val desc: String,
    val symptoms: String,
    val treatment: String,
    val prevention: String
)

private val diseases = listOf(
    DiseaseInfo("褐斑病", "Esca", "🍂", EscaColor,
        "叶片出现不规则褐色斑块，后期中央灰白",
        "高温高湿环境（25-30°C，湿度>85%）易发",
        "使用代森锰锌、多菌灵等杀菌剂喷施",
        "加强通风，避免过度浇水"),
    DiseaseInfo("霜霉病", "Downy Mildew", "❄️", DowneyMildewColor,
        "叶片正面出现黄色斑块，背面生灰紫色霉层",
        "低温高湿环境（15-22°C，湿度>80%）易发",
        "使用甲霜灵、霜脲氰等专用药剂",
        "控制湿度，避免叶面积水"),
    DiseaseInfo("黑腐病", "Black Rot", "⬛", BlackRotColor,
        "叶片边缘出现黑色坏死斑，逐渐扩大",
        "高温高湿环境，雨季高发",
        "使用百菌清、代森锌等药剂防治",
        "及时清除病叶，减少传播源"),
    DiseaseInfo("叶枯病", "Leaf Blight", "🍂", LeafBlightColor,
        "叶片从边缘开始干枯，逐渐向内扩展",
        "高温多湿环境（25-35°C）夏季高发",
        "使用甲基托布津、多菌灵喷施",
        "合理施肥，增强植株抗病能力"),
    DiseaseInfo("白粉病", "Powdery Mildew", "⚪", Color(0xFF6366F1),
        "叶面出现白色粉状物，后期叶片枯黄",
        "温暖干燥环境，通风不良时易发",
        "使用粉锈宁、三唑酮等药剂",
        "保持通风，避免过度密植"),
    DiseaseInfo("角斑病", "Angular Leaf Spot", "🔷", Color(0xFF0891B2),
        "叶片出现多角形水渍状病斑",
        "高温高湿环境，雨水传播",
        "使用链霉素、噻唑锌等药剂",
        "种子消毒，避免连作"),
    DiseaseInfo("健康叶片", "Healthy", "✅", HealthyColor,
        "叶片翠绿，无病斑，生长旺盛",
        "生长环境适宜，管理得当",
        "无需用药，保持现有管理",
        "定期检查，预防病害发生")
)

// 钉钉绿色主题
private val DingTalkGreen = Color(0xFF10B981)
private val DingTalkGreenLight = Color(0xFFE6F7F0)
private val DingTalkBg = Color(0xFFF5F7FA)
private val DingTalkCard = Color.White
private val DingTalkTextPrimary = Color(0xFF333333)
private val DingTalkTextSecondary = Color(0xFF999999)

@Composable
fun EncyclopediaScreen(
    modifier: Modifier = Modifier,
    onFunctionItemClick: (index: Int) -> Unit = {}
) {
    var selectedDisease by remember { mutableStateOf<DiseaseInfo?>(null) }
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
            // 顶部导航栏（钉钉风格）
            AnimatedVisibility(
                visible = showContent,
                enter = fadeIn(tween(400))
            ) {
                DingTalkTopBar()
            }

            // 内容区域
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 12.dp)
                    .padding(top = 8.dp)
            ) {
                // 功能入口网格（钉钉工作台风格）
                AnimatedVisibility(
                    visible = showContent,
                    enter = fadeIn(tween(500, delayMillis = 200)) + slideInVertically(
                        animationSpec = spring(stiffness = Spring.StiffnessLow),
                        initialOffsetY = { it / 4 }
                    )
                ) {
                    FunctionGrid(onItemClick = onFunctionItemClick)
                }

                Spacer(modifier = Modifier.height(16.dp))

                // 实时环境监测
                AnimatedVisibility(
                    visible = showContent,
                    enter = fadeIn(tween(500, delayMillis = 300)) + slideInVertically(
                        animationSpec = spring(stiffness = Spring.StiffnessLow),
                        initialOffsetY = { it / 4 }
                    )
                ) {
                    EnvironmentCard()
                }

                Spacer(modifier = Modifier.height(16.dp))

                // 病害图鉴标题
                AnimatedVisibility(
                    visible = showContent,
                    enter = fadeIn(tween(500, delayMillis = 400))
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "常见病害图鉴",
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            color = DingTalkTextPrimary
                        )
                        Text(
                            "查看全部 >",
                            fontSize = 13.sp,
                            color = DingTalkGreen
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // 病害卡片网格
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 16.dp)
                ) {
                    itemsIndexed(diseases) { index, disease ->
                        AnimatedVisibility(
                            visible = showContent,
                            enter = fadeIn(tween(400, delayMillis = 500 + index * 80)) + slideInVertically(
                                animationSpec = spring(stiffness = Spring.StiffnessLow),
                                initialOffsetY = { it / 3 }
                            )
                        ) {
                            DingTalkDiseaseCard(disease) { selectedDisease = disease }
                        }
                    }
                }
            }
        }
    }

    // 病害详情对话框
    selectedDisease?.let { disease ->
        AlertDialog(
            onDismissRequest = { selectedDisease = null },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(DingTalkGreenLight),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(disease.emoji, fontSize = 24.sp)
                    }
                    Spacer(modifier = Modifier.width(14.dp))
                    Column {
                        Text(disease.name, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = DingTalkTextPrimary)
                        Text(disease.english, fontSize = 13.sp, color = DingTalkTextSecondary)
                    }
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    DetailSection("📋 症状表现", disease.symptoms)
                    DetailSection("🔍 发病条件", disease.treatment)
                    DetailSection("💊 防治方法", disease.desc)
                    DetailSection("🛡️ 预防措施", disease.prevention)
                }
            },
            confirmButton = {
                TextButton(onClick = { selectedDisease = null }) {
                    Text("关闭", fontWeight = FontWeight.Bold, color = DingTalkGreen)
                }
            },
            containerColor = DingTalkCard,
            shape = RoundedCornerShape(16.dp)
        )
    }
}

@Composable
private fun DingTalkTopBar() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                brush = Brush.horizontalGradient(
                    colors = listOf(DingTalkGreen, DingTalkGreen.copy(alpha = 0.9f))
                )
            )
            .padding(horizontal = 16.dp)
            .padding(top = 48.dp, bottom = 12.dp)  // 添加状态栏高度的padding
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "DetectStack-LLM",
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Text(" ", fontSize = 20.sp)
                Text(" ", fontSize = 20.sp)
            }
        }
    }
}

private data class FunctionItem(
    val icon: ImageVector,
    val title: String,
    val color: Color
)

@Composable
private fun FunctionGrid(
    onItemClick: (index: Int) -> Unit = {}
) {
    val functions = listOf(
        FunctionItem(Icons.Default.CameraAlt, "识别作物", Color(0xFF10B981)),
        FunctionItem(Icons.Default.Info, "系统介绍", Color(0xFF3B82F6)),
        FunctionItem(Icons.Default.Book, "常见作物病害", Color(0xFFF59E0B)),
        FunctionItem(Icons.Default.PieChart, "数据统计", Color(0xFF8B5CF6))
    )

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = DingTalkCard),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 16.dp),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            functions.forEachIndexed { index, item ->
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.clickable { onItemClick(index) }
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(item.color.copy(alpha = 0.1f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = item.icon,
                            contentDescription = item.title,
                            modifier = Modifier.size(24.dp),
                            tint = item.color
                        )
                    }
                    Text(
                        item.title,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = DingTalkTextPrimary
                    )
                }
            }
        }
    }
}

@Composable
private fun EnvironmentCard() {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = DingTalkCard),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF67C23A))
                )
                Text(
                    "实时环境监测",
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp,
                    color = DingTalkTextPrimary
                )
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    "天津",
                    fontSize = 12.sp,
                    color = DingTalkGreen
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                EnvMetricItem("☀️", "26°C", "温度")
                EnvMetricItem("💧", "62%", "湿度")
                EnvMetricItem("☀", "充足", "光照")
                EnvMetricItem(" ", "2级", "风力")
            }
        }
    }
}

@Composable
private fun EnvMetricItem(icon: String, value: String, label: String) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(icon, fontSize = 20.sp)
        Text(
            value,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            color = DingTalkTextPrimary
        )
        Text(
            label,
            fontSize = 11.sp,
            color = DingTalkTextSecondary
        )
    }
}

@Composable
private fun DetailSection(title: String, content: String) {
    Column {
        Text(title, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = DingTalkGreen)
        Spacer(modifier = Modifier.height(6.dp))
        Text(content, fontSize = 14.sp, color = DingTalkTextPrimary, lineHeight = 20.sp)
    }
}

@Composable
private fun DingTalkDiseaseCard(disease: DiseaseInfo, onClick: () -> Unit) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.96f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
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
        Column(modifier = Modifier.padding(14.dp)) {
            // 顶部：图标 + 状态标签
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(DingTalkGreenLight),
                    contentAlignment = Alignment.Center
                ) {
                    Text(disease.emoji, fontSize = 20.sp)
                }

                // 风险标签
                val riskColor = if (disease.name == "健康叶片") Color(0xFF67C23A) else Color(0xFFF56C6C)
                val riskText = if (disease.name == "健康叶片") "安全" else "风险"
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(riskColor.copy(alpha = 0.1f))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        riskText,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium,
                        color = riskColor
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // 病害名称
            Text(
                disease.name,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                color = DingTalkTextPrimary,
                maxLines = 1
            )

            Spacer(modifier = Modifier.height(4.dp))

            // 英文名
            Text(
                disease.english,
                fontSize = 11.sp,
                color = DingTalkTextSecondary,
                maxLines = 1
            )

            Spacer(modifier = Modifier.height(10.dp))

            // 简述
            Text(
                disease.desc,
                fontSize = 12.sp,
                color = DingTalkTextSecondary,
                maxLines = 2,
                lineHeight = 16.sp
            )

            Spacer(modifier = Modifier.height(12.dp))

            // 底部操作
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "查看详情",
                    fontSize = 12.sp,
                    color = DingTalkGreen,
                    fontWeight = FontWeight.Medium
                )
                Icon(
                    Icons.Default.ArrowForward,
                    null,
                    modifier = Modifier.size(14.dp),
                    tint = DingTalkGreen
                )
            }
        }
    }
}
