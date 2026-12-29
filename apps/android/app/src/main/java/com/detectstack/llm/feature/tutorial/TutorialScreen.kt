package com.detectstack.llm.feature.tutorial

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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun TutorialScreen(
    modifier: Modifier = Modifier,
    onFinish: () -> Unit = {},
    onSkip: () -> Unit = {}
) {
    val emojis = listOf("🥒", "📷", "🤖", "📊", "🚀")
    val titles = listOf("欢迎使用 DetectStack-LLM", "拍照检测", "AI 诊断", "查看统计", "开始使用")
    val descs = listOf(
        "AI驱动的叶片病害检测系统\n为您守护每一株黄瓜",
        "对准黄瓜叶片拍照\nAI自动识别病害类型",
        "智能分析病害成因\n提供科学防治建议",
        "数据可视化分析\n追踪病害趋势变化",
        "开始保护您的黄瓜\n让AI成为您的植物医生"
    )
    val colors = listOf(
        listOf(Color(0xFF10B981), Color(0xFF059669)),
        listOf(Color(0xFF3B82F6), Color(0xFF2563EB)),
        listOf(Color(0xFF8B5CF6), Color(0xFF7C3AED)),
        listOf(Color(0xFFF59E0B), Color(0xFFD97706)),
        listOf(Color(0xFF10B981), Color(0xFF047857))
    )

    var page by remember { mutableIntStateOf(0) }
    val isLast = page == 4

    Box(
        modifier = modifier.fillMaxSize().background(
            Brush.verticalGradient(listOf(Color(0xFF064E3B), Color(0xFF047857), Color(0xFF059669)))
        )
    ) {
        Column(modifier = Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(modifier = Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.End) {
                if (!isLast) {
                    TextButton(onClick = onSkip, colors = ButtonDefaults.textButtonColors(contentColor = Color.White.copy(alpha = 0.7f))) {
                        Text("跳过", fontSize = 16.sp)
                    }
                }
            }

            Column(modifier = Modifier.weight(1f).padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Box(modifier = Modifier.size(160.dp).clip(CircleShape).background(Brush.linearGradient(colors[page].map { it.copy(alpha = 0.2f) })), contentAlignment = Alignment.Center) {
                    Text(emojis[page], fontSize = 64.sp)
                }
                Spacer(modifier = Modifier.height(40.dp))
                Text(titles[page], fontSize = 28.sp, fontWeight = FontWeight.Bold, color = Color.White, textAlign = TextAlign.Center)
                Spacer(modifier = Modifier.height(16.dp))
                Text(descs[page], fontSize = 16.sp, color = Color.White.copy(alpha = 0.8f), textAlign = TextAlign.Center, lineHeight = 24.sp)
                Spacer(modifier = Modifier.height(50.dp))
                Button(
                    onClick = { if (isLast) onFinish() else page++ },
                    modifier = Modifier.fillMaxWidth(0.6f).height(56.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent),
                    shape = RoundedCornerShape(28.dp)
                ) {
                    Box(modifier = Modifier.fillMaxSize().background(Brush.linearGradient(colors[page]), RoundedCornerShape(28.dp)), contentAlignment = Alignment.Center) {
                        Text(if (isLast) "开始使用" else "下一页", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    }
                }
            }

            Row(modifier = Modifier.padding(20.dp), horizontalArrangement = Arrangement.Center) {
                repeat(5) { i ->
                    Box(modifier = Modifier.padding(horizontal = 6.dp).size(if (page == i) 12.dp else 8.dp).clip(CircleShape).background(if (page == i) Color.White else Color.White.copy(alpha = 0.4f)))
                }
            }
        }
    }
}
