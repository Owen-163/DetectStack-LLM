package com.detectstack.llm.feature.detection

import android.widget.VideoView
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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.detectstack.llm.core.data.model.ModelMapping
import com.google.gson.Gson
import kotlinx.coroutines.delay
import java.io.File

/** 内置演示视频的逐帧检测数据 */
private data class DemoData(
    val w: Int = 1368,
    val h: Int = 720,
    val fps: Float = 30f,
    val interval: Int = 3,
    val frames: List<DemoFrame> = emptyList()
)

private data class DemoFrame(val t: Float = 0f, val d: List<DemoBox> = emptyList())
private data class DemoBox(val c: String = "", val p: Float = 0f, val b: List<Float> = emptyList())

/** 预置的 AI 解读数据 */
private data class DemoAdvice(
    val summary: String = "",
    val modules: List<DemoAdviceModule> = emptyList()
)

private data class DemoAdviceModule(val title: String = "", val content: String = "")

/**
 * 内置视频演示检测页：
 * 阶段1 上传动画 → 阶段2 播放视频并叠加真实 YOLO 检测框 → 阶段3 AI 智能解读（7 个模块逐条生成）
 * 完全离线，不依赖网络，适合比赛现场演示。
 */
@Composable
fun VideoDemoScreen(fileName: String = "叶片巡检视频.mp4", onClose: () -> Unit) {
    val context = LocalContext.current
    var videoView by remember { mutableStateOf<VideoView?>(null) }
    var demo by remember { mutableStateOf<DemoData?>(null) }
    var advice by remember { mutableStateOf<DemoAdvice?>(null) }
    var currentSec by remember { mutableStateOf(0f) }
    var durationSec by remember { mutableStateOf(1f) }
    var videoReady by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    // 阶段：0=上传中 1=检测播放 2=AI解读
    var phase by remember { mutableStateOf(0) }
    var uploadProgress by remember { mutableStateOf(0f) }
    var visibleModules by remember { mutableStateOf(0) }

    // 视频文件路径（准备就绪后再绑定给 VideoView）
    var videoFilePath by remember { mutableStateOf<String?>(null) }

    // 加载数据 + 准备视频文件
    LaunchedEffect(Unit) {
        try {
            val json = context.assets.open("demo_boxes.json").bufferedReader().use { it.readText() }
            demo = Gson().fromJson(json, DemoData::class.java)
            val adviceJson = context.assets.open("demo_advice.json").bufferedReader().use { it.readText() }
            advice = Gson().fromJson(adviceJson, DemoAdvice::class.java)

            val videoFile = File(context.cacheDir, "demo_video.mp4")
            if (!videoFile.exists() || videoFile.length() < 1000) {
                context.assets.open("demo_video.mp4").use { input ->
                    videoFile.outputStream().use { output -> input.copyTo(output) }
                }
            }
            videoFilePath = videoFile.absolutePath
        } catch (e: Exception) {
            errorMsg = "加载演示数据失败: ${e.message}"
        }
    }

    // VideoView 与文件路径都就绪后绑定
    LaunchedEffect(videoView, videoFilePath) {
        val vv = videoView ?: return@LaunchedEffect
        val path = videoFilePath ?: return@LaunchedEffect
        vv.setVideoPath(path)
        vv.setOnPreparedListener { mp ->
            mp.isLooping = true
            durationSec = (mp.duration / 1000f).coerceAtLeast(1f)
            videoReady = true
        }
        vv.setOnErrorListener { _, _, _ ->
            errorMsg = "视频播放失败"
            true
        }
    }

    // 进入检测阶段后开始播放
    LaunchedEffect(phase, videoReady) {
        if (phase == 1 && videoReady) {
            videoView?.start()
        }
    }

    // 阶段0：模拟上传进度，完成后进入检测
    LaunchedEffect(Unit) {
        while (uploadProgress < 1f) {
            delay(55)
            uploadProgress = (uploadProgress + 0.028f).coerceAtMost(1f)
        }
        delay(350)
        phase = 1
    }

    // 阶段1：同步播放进度
    LaunchedEffect(videoReady, phase) {
        while (phase == 1) {
            videoView?.let { currentSec = it.currentPosition / 1000f }
            delay(80)
        }
    }

    // 播放到结尾 → 进入 AI 解读
    LaunchedEffect(currentSec, phase) {
        if (phase == 1 && durationSec > 1f && currentSec >= durationSec - 0.4f) {
            phase = 2
        }
    }

    // 阶段2：AI 模块逐条出现
    LaunchedEffect(phase) {
        if (phase == 2) {
            val total = advice?.modules?.size ?: 0
            while (visibleModules < total) {
                delay(420)
                visibleModules += 1
            }
        }
    }

    val data = demo
    val aspect = if (data != null && data.h > 0) data.w.toFloat() / data.h else 16f / 9f
    val currentFrame = data?.frames?.lastOrNull { it.t <= currentSec }

    val stats: Map<String, Int> = remember(currentSec, data) {
        if (data == null) emptyMap()
        else {
            val m = mutableMapOf<String, Int>()
            data.frames.filter { it.t <= currentSec }.forEach { f ->
                f.d.forEach { box -> m[box.c] = (m[box.c] ?: 0) + 1 }
            }
            m
        }
    }
    val diseaseCount = stats.filterKeys { it != "Healthy" }.values.sum()
    val healthyCount = stats["Healthy"] ?: 0

    val infinite = rememberInfiniteTransition(label = "scan")
    val scanY by infinite.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2200), RepeatMode.Restart),
        label = "scanY"
    )

    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        // 视频层始终存在（上传阶段被上传 UI 覆盖），保证 VideoView 能及时绑定
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(aspect)
                .align(Alignment.Center)
        ) {
                AndroidView(
                    factory = { ctx -> VideoView(ctx).also { videoView = it } },
                    modifier = Modifier.fillMaxSize()
                )

                if (phase >= 1) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val y = scanY * size.height
                    drawLine(
                        color = Color(0xCC00E676),
                        start = Offset(0f, y),
                        end = Offset(size.width, y),
                        strokeWidth = 3f
                    )

                    val frame = currentFrame ?: return@Canvas
                    if (data == null || data.w <= 0) return@Canvas
                    val scale = size.width / data.w
                    frame.d.forEach { box ->
                        if (box.b.size < 4) return@forEach
                        val x1 = box.b[0] * scale
                        val y1 = box.b[1] * scale
                        val x2 = box.b[2] * scale
                        val y2 = box.b[3] * scale
                        val isHealthy = box.c == "Healthy"
                        val color = if (isHealthy) Color(0xFF22C55E) else Color(0xFFEF4444)
                        drawRect(
                            color = color,
                            topLeft = Offset(x1, y1),
                            size = Size((x2 - x1).coerceAtLeast(1f), (y2 - y1).coerceAtLeast(1f)),
                            style = Stroke(width = 3f)
                        )
                        val label = "${ModelMapping.CLASS_CN[box.c] ?: box.c} ${(box.p * 100).toInt()}%"
                        val paint = android.graphics.Paint().apply {
                            textSize = 26f
                            this.color = android.graphics.Color.WHITE
                            isAntiAlias = true
                        }
                        val bg = android.graphics.Paint().apply {
                            this.color = if (isHealthy) 0xFF16A34A.toInt() else 0xFFDC2626.toInt()
                        }
                        val tw = paint.measureText(label)
                        drawContext.canvas.nativeCanvas.apply {
                            drawRect(x1, (y1 - 34f).coerceAtLeast(0f), x1 + tw + 12f, y1, bg)
                            drawText(label, x1 + 6f, (y1 - 8f).coerceAtLeast(20f), paint)
                        }
                    }
                }
                }
            }

        // 阶段0：上传界面
        if (phase == 0) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 40.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    Icons.Default.Videocam, null,
                    tint = Color(0xFF22C55E),
                    modifier = Modifier.size(56.dp)
                )
                Spacer(Modifier.height(20.dp))
                Text(fileName, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                Text("正在上传视频...", color = Color(0xFF9CA3AF), fontSize = 12.sp)
                Spacer(Modifier.height(18.dp))
                LinearProgressIndicator(
                    progress = uploadProgress,
                    modifier = Modifier.fillMaxWidth(),
                    color = Color(0xFF22C55E),
                    trackColor = Color(0x33FFFFFF)
                )
                Spacer(Modifier.height(8.dp))
                Text("${(uploadProgress * 100).toInt()}%", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
        }

        // 顶部栏
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopStart)
                .statusBarsPadding()
                .padding(top = 8.dp, start = 8.dp, end = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onClose) {
                Icon(Icons.Default.ArrowBack, "返回", tint = Color.White)
            }
            Text(
                when (phase) {
                    0 -> "上传视频"
                    1 -> "实时视频检测"
                    else -> "AI 智能诊断"
                },
                color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.weight(1f))
            if (phase == 1) {
                Box(
                    modifier = Modifier
                        .background(Color(0xCCEF4444), RoundedCornerShape(4.dp))
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text("● LIVE", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        // 底部检测统计（仅检测阶段）
        if (phase == 1) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .background(Color(0xB3000000))
                    .navigationBarsPadding()
                    .padding(16.dp)
            ) {
                LinearProgressIndicator(
                    progress = (currentSec / durationSec).coerceIn(0f, 1f),
                    modifier = Modifier.fillMaxWidth(),
                    color = Color(0xFF22C55E),
                    trackColor = Color(0x33FFFFFF)
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text(
                        "检测帧 ${data?.frames?.count { it.t <= currentSec } ?: 0}",
                        color = Color(0xFF9CA3AF), fontSize = 12.sp
                    )
                    Text("健康 $healthyCount", color = Color(0xFF22C55E), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Text("病害 $diseaseCount", color = Color(0xFFEF4444), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    if (currentFrame?.d?.isNotEmpty() == true)
                        "当前帧: " + currentFrame.d.joinToString(" · ") { "${ModelMapping.CLASS_CN[it.c] ?: it.c} ${(it.p * 100).toInt()}%" }
                    else "扫描中...",
                    color = Color.White, fontSize = 12.sp
                )
                errorMsg?.let {
                    Spacer(Modifier.height(6.dp))
                    Text(it, color = Color(0xFFFCA5A5), fontSize = 11.sp)
                }
            }
        }

        // 阶段2：AI 解读面板
        if (phase == 2) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.78f)
                    .align(Alignment.BottomCenter)
                    .background(Color(0xF20F172A), RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
                    .navigationBarsPadding()
                    .padding(16.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.AutoAwesome, null, tint = Color(0xFF22C55E), modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("AI 智能诊断", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = { onClose() }) {
                        Text("完成", color = Color(0xFF22C55E), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    advice?.summary ?: "正在分析检测结果...",
                    color = Color(0xFF9CA3AF), fontSize = 12.sp, lineHeight = 18.sp
                )
                Spacer(Modifier.height(12.dp))
                Column(
                    modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    advice?.modules?.take(visibleModules)?.forEachIndexed { idx, m ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color(0xFF1E293B), RoundedCornerShape(10.dp))
                                .padding(12.dp)
                        ) {
                            Text(
                                "${idx + 1}. ${m.title}",
                                color = Color(0xFF22C55E), fontSize = 13.sp, fontWeight = FontWeight.Bold
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(m.content, color = Color(0xFFE5E7EB), fontSize = 12.sp, lineHeight = 19.sp)
                        }
                    }
                    if ((advice?.modules?.size ?: 0) > visibleModules) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("AI 正在生成...", color = Color(0xFF64748B), fontSize = 11.sp)
                        }
                    }
                }
            }
        }
    }
}
