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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// 钉钉绿色主题
private val DingTalkGreen = Color(0xFF10B981)
private val DingTalkGreenLight = Color(0xFFE6F7F0)
private val DingTalkBg = Color(0xFFF5F7FA)
private val DingTalkCard = Color.White
private val DingTalkTextPrimary = Color(0xFF333333)
private val DingTalkTextSecondary = Color(0xFF999999)

private data class CropDiseaseInfo(
    val name: String,
    val type: String,        // 真菌/细菌/病毒
    val severity: String,    // 高/中/低
    val description: String,
    val symptoms: String,
    val treatment: String,
    val prevention: String
)

// 各作物的病害数据
private val cropDiseaseMap: Map<String, List<CropDiseaseInfo>> = mapOf(
    "黄瓜" to listOf(
        CropDiseaseInfo(
            name = "褐斑病",
            type = "真菌",
            severity = "高",
            description = "叶片出现不规则褐色斑块，后期中央灰白，严重影响光合作用",
            symptoms = "初期叶片出现水渍状小斑点，逐渐扩大为不规则褐色斑块，边缘褐色，中央灰白色，湿度大时病斑上产生灰黑色霉层",
            treatment = "发病初期喷施50%多菌灵可湿性粉剂500倍液，或70%代森锰锌可湿性粉剂600倍液，每隔7-10天喷一次，连续2-3次",
            prevention = "选用抗病品种；合理密植，改善通风透光条件；收获后及时清除病残体；实行轮作，避免连作"
        ),
        CropDiseaseInfo(
            name = "霜霉病",
            type = "真菌",
            severity = "高",
            description = "叶片正面出现黄色斑块，背面生灰紫色霉层，是黄瓜最主要的病害之一",
            symptoms = "叶片正面出现黄绿色不规则病斑，受叶脉限制呈多角形，潮湿时叶背面长出灰紫色霉层，严重时叶片枯黄脱落",
            treatment = "使用72%霜脲锰锌可湿性粉剂600倍液，或68.75%氟菌霜威悬浮剂800倍液喷雾，每隔5-7天喷一次",
            prevention = "控制棚内湿度，避免叶面结膜水；选用抗病品种；加强通风管理；适当控制浇水量"
        ),
        CropDiseaseInfo(
            name = "黑腐病",
            type = "细菌",
            severity = "中",
            description = "叶片边缘出现黑色坏死斑，逐渐向内扩展，导致叶片枯萎",
            symptoms = "叶片边缘出现V形黑色坏死斑，逐渐向叶脉间扩展，严重时整叶变黑枯萎，茎部受害时出现黑色条斑",
            treatment = "发病初期喷施72%农用链霉素可溶性粉剂3000倍液，或47%春雷王铜可湿性粉剂700倍液",
            prevention = "种子消毒处理；避免大水漫灌；及时清除病株残体；与非十字花科作物轮作2年以上"
        ),
        CropDiseaseInfo(
            name = "叶枯病",
            type = "真菌",
            severity = "中",
            description = "叶片从边缘开始干枯，逐渐向内扩展，后期叶片焦枯脱落",
            symptoms = "叶片边缘出现褐色干枯斑，逐渐向叶片中央扩展，后期整叶焦枯脱落，湿度大时病斑表面产生黑色小颗粒",
            treatment = "喷施70%甲基托布津可湿性粉剂800倍液，或50%多菌灵可湿性粉剂500倍液，每隔7天喷一次",
            prevention = "加强田间管理，合理施肥；避免偏施氮肥；及时排水，降低田间湿度；清除病叶减少菌源"
        )
    ),
    "番茄" to listOf(
        CropDiseaseInfo("早疫病", "真菌", "高", "叶片出现同心轮纹状褐色病斑", "初期叶片出现褐色小斑点，扩大后形成同心轮纹，严重时叶片枯死", "喷施代森锰锌或百菌清", "轮作换茬，清除病残体"),
        CropDiseaseInfo("晚疫病", "真菌", "高", "叶片出现水渍状暗绿色病斑", "叶尖或叶缘出现水渍状暗绿色病斑，湿度大时叶背出现白色霉层", "喷施甲霜灵或霜脲氰", "选用抗病品种，控制湿度"),
        CropDiseaseInfo("病毒病", "病毒", "高", "叶片花叶、卷曲、畸形", "叶片出现黄绿相间的花叶症状，叶片卷曲变形，植株矮化", "防治蚜虫传毒，喷施病毒A", "选用抗病品种，防虫治病"),
        CropDiseaseInfo("青枯病", "细菌", "高", "植株萎蔫，茎部维管束变褐", "植株中午萎蔫，早晚恢复，后期永久萎蔫，茎部切面有白色菌脓", "灌施农用链霉素", "轮作，嫁接防病")
    ),
    "辣椒" to listOf(
        CropDiseaseInfo("疫病", "真菌", "高", "茎基部出现水渍状暗绿色病斑", "茎基部和分叉处出现水渍状暗绿色病斑，缢缩变黑，植株枯萎", "喷施甲霜灵锰锌", "高畦栽培，避免积水"),
        CropDiseaseInfo("炭疽病", "真菌", "中", "果实出现凹陷褐色病斑", "果实表面出现褐色凹陷斑，后期产生粉红色粘稠物", "喷施咪鲜胺或代森锰锌", "合理密植，避免果实日灼"),
        CropDiseaseInfo("病毒病", "病毒", "高", "叶片花叶、皱缩畸形", "叶片出现花叶、黄化、皱缩，植株矮化，落花落果严重", "防治蚜虫，喷施病毒抑制剂", "选用抗病品种，种子消毒"),
        CropDiseaseInfo("枯萎病", "真菌", "中", "植株萎蔫，维管束变褐", "植株下部叶片先萎蔫，逐渐向上发展，茎部维管束变褐色", "灌施多菌灵或甲基托布津", "轮作3年以上，嫁接防病")
    ),
    "茄子" to listOf(
        CropDiseaseInfo("黄萎病", "真菌", "高", "叶片黄化萎蔫，维管束变褐", "植株下部叶片边缘黄化，逐渐向上蔓延，维管束变深褐色", "灌施多菌灵或甲基托布津", "轮作，嫁接栽培"),
        CropDiseaseInfo("绵疫病", "真菌", "中", "果实出现水渍状褐色病斑", "果实表面出现水渍状褐色斑，迅速扩大，湿度大时长出白色棉絮状霉层", "喷施甲霜灵或代森锰锌", "及时摘除病果，改善通风"),
        CropDiseaseInfo("褐纹病", "真菌", "中", "叶片出现不规则褐色病斑", "叶片上出现灰白色至褐色不规则病斑，有明显轮纹", "喷施百菌清或代森锰锌", "种子消毒，清除病残体"),
        CropDiseaseInfo("青枯病", "细菌", "高", "植株急性萎蔫", "植株迅速萎蔫，茎部维管束变褐，切面有乳白色菌脓溢出", "灌施农用链霉素", "轮作，土壤消毒")
    ),
    "白菜" to listOf(
        CropDiseaseInfo("软腐病", "细菌", "高", "叶柄基部水渍状腐烂，有恶臭", "叶柄基部出现水渍状病斑，组织软腐，有恶臭味，严重时整株腐烂", "喷施农用链霉素或噻唑锌", "高畦栽培，避免伤口感染"),
        CropDiseaseInfo("霜霉病", "真菌", "中", "叶片出现黄绿色斑块", "叶片正面出现黄绿色斑块，背面长出白色霜霉层", "喷施甲霜灵或霜脲氰", "合理密植，降低湿度"),
        CropDiseaseInfo("病毒病", "病毒", "中", "叶片花叶皱缩", "叶片出现明脉、花叶、皱缩畸形，植株矮化", "防治蚜虫，喷施病毒A", "选用抗病品种，适期播种"),
        CropDiseaseInfo("黑斑病", "真菌", "低", "叶片出现圆形褐色病斑", "叶片出现圆形或近圆形褐色病斑，有明显同心轮纹", "喷施百菌清或代森锰锌", "清除病残体，轮作换茬")
    ),
    "苹果" to listOf(
        CropDiseaseInfo("腐烂病", "真菌", "高", "树皮出现溃疡斑，皮层腐烂", "枝干树皮出现水渍状溃疡斑，皮层腐烂，有酒糟味", "刮除病斑后涂抹甲基硫菌灵膏剂", "增强树势，合理负载"),
        CropDiseaseInfo("轮纹病", "真菌", "中", "果实出现同心轮纹状病斑", "果实表面出现褐色圆形病斑，有明显同心轮纹", "喷施多菌灵或代森锰锌", "清除病枝，喷药保护"),
        CropDiseaseInfo("斑点落叶病", "真菌", "中", "叶片出现褐色圆形小斑点", "叶片出现褐色至灰白色圆形斑点，严重时早期落叶", "喷施多抗霉素或代森锰锌", "清除落叶，改善通风"),
        CropDiseaseInfo("锈病", "真菌", "低", "叶片出现橙黄色病斑", "叶片正面出现橙黄色圆形病斑，背面长出毛状锈孢子器", "喷施三唑酮或粉锈宁", "清除桧柏转主寄主")
    ),
    "葡萄" to listOf(
        CropDiseaseInfo("霜霉病", "真菌", "高", "叶片出现黄色斑块，背面生白霜", "叶片正面出现半透明水渍状斑，背面产生白色霜霉层", "喷施甲霜灵或烯酰吗啉", "清除落叶，降低湿度"),
        CropDiseaseInfo("白腐病", "真菌", "高", "果实软腐脱落", "果粒表面出现浅褐色水渍状病斑，果实软腐，果梗缢缩", "喷施福美双或多菌灵", "提高结果部位，改善通风"),
        CropDiseaseInfo("黑痘病", "真菌", "中", "果实出现鸟眼状病斑", "幼果、叶片、新梢出现褐色小斑点，中央灰白色凹陷", "喷施代森锰锌或多菌灵", "清除病残体，喷石硫合剂"),
        CropDiseaseInfo("炭疽病", "真菌", "中", "果实出现凹陷褐色病斑", "果实着色期出现褐色凹陷斑，后期产生粉红色孢子堆", "喷施咪鲜胺或苯醚甲环唑", "果实套袋，清除病果")
    ),
    "草莓" to listOf(
        CropDiseaseInfo("灰霉病", "真菌", "高", "果实出现灰色霉层腐烂", "花器和幼果出现水渍状褐变，后期长出灰色霉层，果实腐烂", "喷施嘧霉胺或腐霉利", "及时摘除病果，降低湿度"),
        CropDiseaseInfo("白粉病", "真菌", "中", "叶片出现白色粉状物", "叶片背面出现白色粉状物，严重时叶片卷曲枯焦", "喷施三唑酮或醚菌酯", "选用抗病品种，改善通风"),
        CropDiseaseInfo("炭疽病", "真菌", "高", "植株萎蔫枯死", "茎部出现黑色凹陷病斑，植株萎蔫，根冠部变褐腐烂", "喷施咪鲜胺或吡唑醚菌酯", "轮作，土壤消毒"),
        CropDiseaseInfo("红中柱根腐病", "真菌", "高", "根部中柱变红褐色腐烂", "根部中柱变红褐色，外层根腐烂，植株矮化萎蔫", "灌施甲霜灵或恶霉灵", "轮作，选用抗病品种")
    )
)

@Composable
fun CropDiseaseScreen(
    cropName: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    // 处理系统返回键
    BackHandler(enabled = true) {
        onBack()
    }

    var selectedDisease by remember { mutableStateOf<CropDiseaseInfo?>(null) }
    var showContent by remember { mutableStateOf(false) }

    val diseases = cropDiseaseMap[cropName] ?: emptyList()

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
                DiseaseTopBar(title = "${cropName}病害", onBack = onBack)
            }

            // 病害列表
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 12.dp)
                    .padding(top = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 16.dp)
            ) {
                if (diseases.isEmpty()) {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 100.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                "暂无${cropName}的病害数据",
                                fontSize = 14.sp,
                                color = DingTalkTextSecondary
                            )
                        }
                    }
                } else {
                    itemsIndexed(diseases) { index, disease ->
                        AnimatedVisibility(
                            visible = showContent,
                            enter = fadeIn(tween(400, delayMillis = 200 + index * 80)) + slideInVertically(
                                animationSpec = spring(stiffness = Spring.StiffnessLow),
                                initialOffsetY = { it / 3 }
                            )
                        ) {
                            DiseaseCard(
                                disease = disease,
                                onClick = { selectedDisease = disease }
                            )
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
                        Icon(
                            Icons.Default.Warning,
                            contentDescription = null,
                            tint = DingTalkGreen,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(14.dp))
                    Column {
                        Text(
                            disease.name,
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp,
                            color = DingTalkTextPrimary
                        )
                        Text(
                            "${disease.type}性病害 | 危害程度：${disease.severity}",
                            fontSize = 13.sp,
                            color = DingTalkTextSecondary
                        )
                    }
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    DiseaseDetailSection(" ", "病害描述", disease.description)
                    DiseaseDetailSection(" ", "症状表现", disease.symptoms)
                    DiseaseDetailSection(" ", "防治方法", disease.treatment)
                    DiseaseDetailSection(" ", "预防措施", disease.prevention)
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
private fun DiseaseTopBar(title: String, onBack: () -> Unit) {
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
private fun DiseaseCard(disease: CropDiseaseInfo, onClick: () -> Unit) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.97f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "card_scale"
    )

    // 危害程度对应颜色
    val severityColor = when (disease.severity) {
        "高" -> Color(0xFFEF4444)
        "中" -> Color(0xFFF59E0B)
        "低" -> Color(0xFF67C23A)
        else -> DingTalkTextSecondary
    }

    // 病害类型对应颜色
    val typeColor = when (disease.type) {
        "真菌" -> Color(0xFF8B5CF6)
        "细菌" -> Color(0xFF3B82F6)
        "病毒" -> Color(0xFFEF4444)
        else -> DingTalkTextSecondary
    }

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
            // 顶部：名称 + 标签
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(typeColor.copy(alpha = 0.1f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Default.Warning,
                            contentDescription = null,
                            tint = typeColor,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Text(
                        disease.name,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        color = DingTalkTextPrimary
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    // 病害类型标签
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(typeColor.copy(alpha = 0.1f))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            disease.type,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium,
                            color = typeColor
                        )
                    }
                    // 危害程度标签
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(severityColor.copy(alpha = 0.1f))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            "${disease.severity}危",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium,
                            color = severityColor
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // 病害描述
            Text(
                disease.description,
                fontSize = 13.sp,
                color = DingTalkTextSecondary,
                lineHeight = 18.sp,
                maxLines = 2
            )

            Spacer(modifier = Modifier.height(12.dp))

            // 底部操作
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "查看详情",
                    fontSize = 12.sp,
                    color = DingTalkGreen,
                    fontWeight = FontWeight.Medium
                )
                Spacer(modifier = Modifier.width(4.dp))
                Icon(
                    Icons.Default.Warning,
                    contentDescription = null,
                    modifier = Modifier.size(12.dp),
                    tint = DingTalkGreen
                )
            }
        }
    }
}

@Composable
private fun DiseaseDetailSection(emoji: String, title: String, content: String) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(emoji, fontSize = 14.sp)
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                title,
                fontWeight = FontWeight.SemiBold,
                fontSize = 14.sp,
                color = DingTalkGreen
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            content,
            fontSize = 14.sp,
            color = DingTalkTextPrimary,
            lineHeight = 20.sp
        )
    }
}
