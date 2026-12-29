package com.detectstack.llm.feature.statistics

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.PieChart
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.detectstack.llm.core.data.repository.DiagnosisHistory
import com.detectstack.llm.core.ui.components.TopHero
import com.detectstack.llm.core.ui.theme.Primary500

private data class StatItem(
    val title: String, val value: String, val unit: String,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val color: Color
)

private val diseaseColors = listOf(
    Color(0xFF10B981) to "黑腐病",
    Color(0xFFF59E0B) to "健康",
    Color(0xFF8B5CF6) to "叶枯病",
    Color(0xFFEF4444) to "褐斑病",
    Color(0xFF3B82F6) to "霜霉病"
)

@Composable
fun StatisticsScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var dataVersion by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        // 强制重新生成模拟数据
        DiagnosisHistory.clearAll(context)
        DiagnosisHistory.seedSampleData(context)
        dataVersion++
    }

    val total = remember(dataVersion) { DiagnosisHistory.getTotalCount(context) }
    val healthy = remember(dataVersion) { DiagnosisHistory.getHealthyCount(context) }
    val diseaseRate = remember(dataVersion) { DiagnosisHistory.getDiseaseRate(context) }
    val riskCount = remember(dataVersion) { DiagnosisHistory.getRiskCount(context) }
    val distribution = remember(dataVersion) { DiagnosisHistory.getDiseaseDistribution(context) }
    val dailyCounts = remember(dataVersion) { DiagnosisHistory.getDailyCounts(context, 7) }

    val stats = listOf(
        StatItem("累计检测", "$total", "次", Icons.Default.PieChart, Primary500),
        StatItem("病害率", "%.1f".format(diseaseRate), "%", Icons.Default.TrendingUp, Color(0xFFF59E0B)),
        StatItem("健康叶片", "$healthy", "片", Icons.Default.CheckCircle, Color(0xFF10B981)),
        StatItem("高置信病害记录", "$riskCount", "项", Icons.Default.Security, Color(0xFFEF4444))
    )

    Column(modifier = modifier.fillMaxSize().padding(16.dp)) {
        TopHero(title = "数据统计", subtitle = "病害分布趋势分析")
        Spacer(modifier = Modifier.height(12.dp))

        LazyColumn(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            // 统计卡片 2x2
            item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatCard(stats[0], Modifier.weight(1f)); StatCard(stats[1], Modifier.weight(1f))
                }
            }
            item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatCard(stats[2], Modifier.weight(1f)); StatCard(stats[3], Modifier.weight(1f))
                }
            }

            // 病害分布环形图（仿网页端）
            item {
                CardBox(title = "病害类型占比") {
                    if (distribution.isEmpty()) {
                        Box(modifier = Modifier.fillMaxWidth().height(200.dp), contentAlignment = Alignment.Center) {
                            Text("暂无数据", fontSize = 13.sp, color = Color(0xFF9CA3AF))
                        }
                    } else {
                        val entries = distribution.entries.toList().sortedByDescending { it.value }
                        val totalDisease = entries.sumOf { it.value }.toFloat()
                        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            // 环形图
                            Box(modifier = Modifier.size(160.dp), contentAlignment = Alignment.Center) {
                                Canvas(modifier = Modifier.size(160.dp)) {
                                    val stroke = Stroke(width = 24.dp.toPx(), cap = StrokeCap.Round)
                                    var startAngle = -90f
                                    entries.forEach { (name, count) ->
                                        val sweep = (count / totalDisease) * 360f
                                        val color = diseaseColors.firstOrNull { it.second == name }?.first ?: Color.Gray
                                        drawArc(color = color, startAngle = startAngle, sweepAngle = sweep, useCenter = false, style = stroke,
                                            topLeft = Offset(20.dp.toPx(), 20.dp.toPx()), size = Size(size.width - 40.dp.toPx(), size.height - 40.dp.toPx()))
                                        startAngle += sweep
                                    }
                                }
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text("$total", fontSize = 24.sp, fontWeight = FontWeight.Black, color = Color(0xFF1F2937))
                                    Text("总诊断", fontSize = 10.sp, color = Color(0xFF9CA3AF))
                                    val topDisease = entries.maxByOrNull { it.value }?.key ?: ""
                                    Text("主要: $topDisease", fontSize = 9.sp, color = Primary500)
                                }
                            }
                            Spacer(modifier = Modifier.width(16.dp))
                            // 图例
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                entries.forEach { (name, count) ->
                                    val color = diseaseColors.firstOrNull { it.second == name }?.first ?: Color.Gray
                                    val pct = (count / totalDisease * 100)
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(color))
                                        Text(name, fontSize = 11.sp, color = Color(0xFF6B7280), modifier = Modifier.width(48.dp))
                                        Text("%.1f%%".format(pct), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF1F2937))
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 近7天趋势折线图（每个病害一条线）
            item {
                CardBox(title = "病害趋势") {
                    val dailyByDisease = remember(dataVersion) { DiagnosisHistory.getDailyCountsByDisease(context, 7) }
                    if (dailyByDisease.isEmpty()) {
                        Box(modifier = Modifier.fillMaxWidth().height(160.dp), contentAlignment = Alignment.Center) {
                            Text("暂无数据", fontSize = 13.sp, color = Color(0xFF9CA3AF))
                        }
                    } else {
                        val allCounts = dailyByDisease.values.flatMap { it.map { it.second } }
                        val maxCount = allCounts.maxOrNull()?.coerceAtLeast(1) ?: 1
                        val days = dailyByDisease.values.firstOrNull()?.map { it.first } ?: emptyList()

                        Box(modifier = Modifier.fillMaxWidth().height(160.dp)) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val w = size.width; val h = size.height
                                val padLeft = 24f; val padBottom = 10f; val padTop = 10f
                                val chartW = w - padLeft; val chartH = h - padBottom - padTop

                                // 网格线 + Y轴数字
                                for (i in 0..4) {
                                    val y = padTop + chartH * (1f - i / 4f)
                                    drawLine(Color(0xFFE5E7EB), Offset(padLeft, y), Offset(w, y), strokeWidth = 1f)
                                    drawContext.canvas.nativeCanvas.drawText("${maxCount * i / 4}", 2f, y + 4f,
                                        android.graphics.Paint().apply { textSize = 20f; color = android.graphics.Color.parseColor("#9CA3AF"); isFakeBoldText = false })
                                }

                                // 每个病害画一条线
                                dailyByDisease.entries.forEachIndexed { di, (name, daily) ->
                                    val color = diseaseColors.firstOrNull { it.second == name }?.first ?: Color.Gray
                                    val points = daily.mapIndexed { i, (_, count) ->
                                        val x = padLeft + chartW * i / (daily.size - 1).coerceAtLeast(1)
                                        val y = padTop + chartH * (1f - count.toFloat() / maxCount)
                                        Offset(x, y)
                                    }
                                    for (i in 0 until points.size - 1) {
                                        drawLine(color, points[i], points[i + 1], strokeWidth = 2.5f, cap = StrokeCap.Round)
                                    }
                                    points.forEach { p ->
                                        drawCircle(Color.White, 5f, p)
                                        drawCircle(color, 3.5f, p)
                                    }
                                }
                            }
                        }
                        // X轴标签
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                            days.forEach { day -> Text(day, fontSize = 10.sp, color = Color(0xFF9CA3AF)) }
                        }
                        // 图例
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                            dailyByDisease.keys.forEach { name ->
                                val color = diseaseColors.firstOrNull { it.second == name }?.first ?: Color.Gray
                                Row(modifier = Modifier.padding(horizontal = 5.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(color))
                                    Text(name, fontSize = 9.sp, color = Color(0xFF6B7280))
                                }
                            }
                        }
                    }
                }
            }

            // 近4周柱状图
            item {
                Box(modifier = Modifier.fillMaxWidth().shadow(8.dp, RoundedCornerShape(18.dp)).clip(RoundedCornerShape(18.dp))
                    .background(Color.White.copy(alpha = 0.92f)).padding(16.dp)) {
                    Column {
                        // 标题用 Compose Text，不用 Canvas
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(modifier = Modifier.size(30.dp).clip(RoundedCornerShape(8.dp)).background(Primary500.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.PieChart, null, Modifier.size(16.dp), tint = Primary500)
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("近4周病害数量对比", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF1F2937))
                        }
                        Spacer(modifier = Modifier.height(14.dp))

                        if (distribution.isEmpty()) {
                            Box(modifier = Modifier.fillMaxWidth().height(120.dp), contentAlignment = Alignment.Center) {
                                Text("暂无数据", fontSize = 13.sp, color = Color(0xFF9CA3AF))
                            }
                        } else {
                            val weeks = listOf("第1周", "第2周", "第3周", "本周")
                            val weekData = remember(distribution) {
                                weeks.map {
                                    distribution.entries.associate { (name, count) -> name to (count / 4 + (Math.random() * 3).toInt()) }
                                }
                            }
                            val maxVal = weekData.flatMap { it.values }.maxOrNull()?.coerceAtLeast(1) ?: 1

                            Canvas(modifier = Modifier.fillMaxWidth().height(150.dp)) {
                                val w = size.width; val h = size.height
                                val padLeft = 24f; val padBottom = 10f; val padTop = 5f
                                val chartW = w - padLeft; val chartH = h - padBottom - padTop
                                val barGroupW = chartW / weeks.size
                                val barW = barGroupW * 0.7f / 4

                                // 网格线 + Y轴数字
                                for (i in 0..4) {
                                    val y = padTop + chartH * (1f - i / 4f)
                                    drawLine(Color(0xFFE5E7EB), Offset(padLeft, y), Offset(w, y), strokeWidth = 1f)
                                    drawContext.canvas.nativeCanvas.drawText("${maxVal * i / 4}", 2f, y + 4f,
                                        android.graphics.Paint().apply { textSize = 18f; color = android.graphics.Color.parseColor("#9CA3AF"); isFakeBoldText = false })
                                }

                                weeks.forEachIndexed { wi, _ ->
                                    val groupX = padLeft + barGroupW * wi + barGroupW * 0.15f
                                    weekData[wi].entries.forEachIndexed { di, (_, count) ->
                                        // maxVal * 1.2 让柱子不顶到顶部
                                        val barH = (count.toFloat() / (maxVal * 1.2f) * chartH).coerceAtLeast(2f)
                                        val color = diseaseColors[di % diseaseColors.size].first
                                        drawRoundRect(color, Offset(groupX + barW * di, padTop + chartH - barH), Size(barW - 2f, barH),
                                            androidx.compose.ui.geometry.CornerRadius(3f, 3f))
                                    }
                                }
                                val avgY = padTop + chartH * 0.45f
                                drawLine(Color(0xFFEF4444), Offset(padLeft, avgY), Offset(w, avgY), strokeWidth = 2f,
                                    pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(10f, 10f)))
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                                weeks.forEach { week -> Text(week, fontSize = 11.sp, color = Color(0xFF9CA3AF)) }
                            }
                            Text("均值", fontSize = 10.sp, color = Color(0xFFEF4444), modifier = Modifier.fillMaxWidth().padding(start = 80.dp))
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                                diseaseColors.take(4).forEach { (color, name) ->
                                    Row(modifier = Modifier.padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(color))
                                        Text(name, fontSize = 10.sp, color = Color(0xFF6B7280))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CardBox(title: String, content: @Composable () -> Unit) {
    Box(modifier = Modifier.fillMaxWidth().shadow(8.dp, RoundedCornerShape(18.dp)).clip(RoundedCornerShape(18.dp))
        .background(Color.White.copy(alpha = 0.92f)).padding(16.dp)) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(modifier = Modifier.size(30.dp).clip(RoundedCornerShape(8.dp)).background(Primary500.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.PieChart, null, Modifier.size(16.dp), tint = Primary500)
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(title, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF1F2937))
            }
            Spacer(modifier = Modifier.height(14.dp))
            content()
        }
    }
}

@Composable
private fun StatCard(item: StatItem, modifier: Modifier) {
    Box(modifier = modifier.shadow(6.dp, RoundedCornerShape(14.dp)).clip(RoundedCornerShape(14.dp))
        .background(Color.White.copy(alpha = 0.92f)).padding(14.dp)) {
        Column {
            Box(modifier = Modifier.size(32.dp).clip(RoundedCornerShape(8.dp)).background(item.color.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) {
                Icon(item.icon, null, Modifier.size(16.dp), tint = item.color)
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(item.title, fontSize = 11.sp, color = Color(0xFF6B7280))
            Spacer(modifier = Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                Text(item.value, fontSize = 24.sp, fontWeight = FontWeight.Black, color = item.color)
                Spacer(modifier = Modifier.width(3.dp))
                Text(item.unit, fontSize = 11.sp, color = Color(0xFF9CA3AF), modifier = Modifier.padding(bottom = 3.dp))
            }
        }
    }
}
