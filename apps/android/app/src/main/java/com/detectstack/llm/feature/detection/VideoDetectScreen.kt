package com.detectstack.llm.feature.detection

import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateListOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.CancellationException
import android.net.Uri
import android.widget.Toast
import android.widget.VideoView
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
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import com.detectstack.llm.core.data.model.Detection
import com.detectstack.llm.core.data.model.ModelMapping
import com.detectstack.llm.core.data.model.SSEEvent
import com.detectstack.llm.core.data.repository.DetectionRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File

private data class FrameData(val t: Float, val dets: List<Detection>)

/**
 * 真实视频检测页：
 * 上传用户选择的视频 → 后端逐帧检测 → 本地播放视频并叠加检测框
 * → 播放结束选择诊断方式（快速/仔细）→ AI 诊断结果 → 朗读 / 导出 PDF
 */
@Composable
fun VideoDetectScreen(videoUri: Uri, fileName: String, onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repository = remember { DetectionRepository.getInstance() }
    val localTts = rememberLocalTts()

    // 0=上传检测 1=播放 3=AI结果
    var phase by remember { mutableStateOf(0) }
    var progress by remember { mutableStateOf(0) }
    var progressText by remember { mutableStateOf("正在准备视频...") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val frames = remember { mutableStateListOf<FrameData>() }
    var stats by remember { mutableStateOf<Map<String, Int>>(emptyMap()) }
    var duration by remember { mutableStateOf(0f) }
    var totalFrames by remember { mutableStateOf(0) }
    var videoW by remember { mutableStateOf(0) }
    var videoH by remember { mutableStateOf(0) }
    var reportFrame by remember { mutableStateOf<SSEEvent.VideoFrame?>(null) }

    var videoPath by remember { mutableStateOf<String?>(null) }
    var videoView by remember { mutableStateOf<VideoView?>(null) }
    var currentSec by remember { mutableStateOf(0f) }
    var videoReady by remember { mutableStateOf(false) }

    var showModeDialog by remember { mutableStateOf(false) }
    var advice by remember { mutableStateOf("") }
    var analysisWarning by remember { mutableStateOf<String?>(null) }
    var isGenerating by remember { mutableStateOf(false) }
    var diagMode by remember { mutableStateOf("") }

    DisposableEffect(Unit) {
        onDispose {
            videoView?.stopPlayback()
            videoPath?.let { File(it).delete() }
        }
    }

    // 阶段0：准备视频 + 上传检测
    LaunchedEffect(Unit) {
        try {
            progressText = "正在读取视频..."
            // Own the destination before the suspending copy so cancellation cannot orphan it.
            val file = File.createTempFile("video_", ".mp4", context.cacheDir)
            videoPath = null
            try {
                withContext(Dispatchers.IO) {
                    checkNotNull(context.contentResolver.openInputStream(videoUri)) { "无法读取视频" }.use { input ->
                        file.outputStream().use { output -> input.copyTo(output) }
                    }
                    require(file.length() > 0) { "视频文件为空" }
                }
            } catch (e: Exception) {
                file.delete()
                throw e
            }
            videoPath = file.absolutePath
            progressText = "正在上传并逐帧检测..."
            repository.videoDetect(file).fold(
                onSuccess = { flow ->
                    flow.collect { e ->
                        when (e) {
                            is SSEEvent.VideoInfo -> {
                                duration = e.duration
                                totalFrames = e.totalFrames
                                videoW = e.width
                                videoH = e.height
                            }
                            is SSEEvent.VideoFrame -> {
                                progress = e.progress
                                stats = e.stats
                                if (reportFrame == null || (reportFrame?.imageBase64.isNullOrEmpty() && e.imageBase64.isNotEmpty())) {
                                    reportFrame = e
                                }
                                frames.add(FrameData(e.timestamp, e.detections))
                            }
                            is SSEEvent.Warning -> analysisWarning = "检测统计有效，AI 分析暂不可用：${e.message}"
                            is SSEEvent.Error -> errorMsg = e.message
                            else -> {}
                        }
                    }
                    if (errorMsg != null) return@fold
                    progress = 100
                    if (duration <= 0f) duration = 1f
                    phase = 1
                },
                onFailure = { e -> errorMsg = "视频检测失败: ${e.message}" }
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            errorMsg = "处理失败: ${e.message}"
        }
    }

    // 绑定视频
    LaunchedEffect(videoView, videoPath) {
        val vv = videoView ?: return@LaunchedEffect
        val p = videoPath ?: return@LaunchedEffect
        vv.setVideoPath(p)
        vv.setOnPreparedListener { mp ->
            mp.isLooping = false
            videoReady = true
            if (phase == 1) mp.start()
        }
        vv.setOnErrorListener { _, _, _ ->
            errorMsg = "视频播放失败"
            true
        }
    }

    // 检测完成后开始播放（视频可能在检测阶段就已准备好，这里补一次启动）
    LaunchedEffect(phase, videoReady) {
        if (phase == 1 && videoReady) {
            videoView?.start()
        }
    }

    // 同步播放进度
    LaunchedEffect(videoReady, phase) {
        while (phase == 1) {
            videoView?.let { currentSec = it.currentPosition / 1000f }
            delay(80)
        }
    }

    // 播放结束 → 弹出诊断方式选择
    LaunchedEffect(currentSec, phase) {
        if (phase == 1 && videoReady && duration > 1f && currentSec >= duration - 0.3f) {
            videoView?.pause()
            showModeDialog = true
            phase = 2
        }
    }

    fun generate(mode: String) {
        diagMode = mode
        isGenerating = true
        phase = 3
        val analysis = buildAnalysisText(fileName, duration, frames.size, stats)
        scope.launch {
            val maxima = mutableMapOf<String, Float>()
            for (frame in frames) for (det in frame.dets) {
                maxima[det.className] = maxOf(maxima[det.className] ?: 0f, det.confidence)
            }
            repository.videoAdvice(stats, analysis, mode, maxima).fold(
                onSuccess = { advice = it; analysisWarning = null; errorMsg = null; isGenerating = false },
                onFailure = { errorMsg = "AI 诊断失败: ${it.message}"; isGenerating = false }
            )
        }
    }

    fun speak(text: String) {
        if (text.isBlank()) return
        // 手机本地语音引擎（离线）
        if (!localTts.speak(text)) {
            Toast.makeText(
                context,
                localTts.initError ?: "语音引擎未就绪，请稍后再试",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    // 本地生成 PDF（复用图片诊断的导出实现，不依赖后端）
    fun exportPdfLocal() {
        try {
            val frame = reportFrame
            val keyImage = frame?.imageBase64.orEmpty()
            val bitmap = if (keyImage.isNotEmpty()) {
                val bytes = android.util.Base64.decode(keyImage, android.util.Base64.DEFAULT)
                android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            } else null
            val analysis = buildAnalysisText(fileName, duration, frames.size, stats)
            val frameLabel = frame?.let { "示例帧：${it.timestamp} 秒" } ?: "未收到检测帧"
            exportPdf(context, bitmap, frame?.detections.orEmpty(), listOfNotNull(analysis, advice.ifBlank { null }, errorMsg ?: analysisWarning).joinToString("\n"), "Backend-LLM", frame?.timeMs, frameLabel)
        } catch (e: Exception) {
            Toast.makeText(context, "导出失败: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    val aspect = if (videoW > 0 && videoH > 0) videoW.toFloat() / videoH else 16f / 9f
    val currentFrame = frames.lastOrNull { it.t <= currentSec }

    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        // 视频 + 检测框（检测完成即创建，保证能及时绑定）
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
            if (phase == 1 && currentFrame != null && videoW > 0) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val scale = size.width / videoW
                    currentFrame.dets.forEach { det ->
                        val box = det.box ?: return@forEach
                        if (box.size < 4) return@forEach
                        val x1 = box[0] * scale
                        val y1 = box[1] * scale
                        val x2 = box[2] * scale
                        val y2 = box[3] * scale
                        val isHealthy = det.isHealthy
                        val color = if (!det.isLeafLabel) Color(0xFF2563EB) else if (isHealthy) Color(0xFF22C55E) else Color(0xFFEF4444)
                        drawRect(
                            color = color,
                            topLeft = Offset(x1, y1),
                            size = Size((x2 - x1).coerceAtLeast(1f), (y2 - y1).coerceAtLeast(1f)),
                            style = Stroke(width = 3f)
                        )
                        val label = "${ModelMapping.CLASS_CN[det.className] ?: det.className} ${(det.confidence * 100).toInt()}%"
                        val paint = android.graphics.Paint().apply {
                            textSize = 26f
                            this.color = android.graphics.Color.WHITE
                            isAntiAlias = true
                        }
                        val bg = android.graphics.Paint().apply {
                            this.color = if (!det.isLeafLabel) 0xFF2563EB.toInt() else if (isHealthy) 0xFF16A34A.toInt() else 0xFFDC2626.toInt()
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

        // 阶段0：上传检测进度
        if (phase == 0) {
            Column(
                modifier = Modifier.fillMaxSize().padding(horizontal = 40.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                CircularProgressIndicator(color = Color(0xFF22C55E))
                Spacer(Modifier.height(20.dp))
                Text(fileName, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                Text(errorMsg ?: progressText, color = Color(0xFF9CA3AF), fontSize = 12.sp)
                Spacer(Modifier.height(18.dp))
                LinearProgressIndicator(
                    progress = progress / 100f,
                    modifier = Modifier.fillMaxWidth(),
                    color = Color(0xFF22C55E),
                    trackColor = Color(0x33FFFFFF)
                )
                Spacer(Modifier.height(8.dp))
                Text("$progress%", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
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
                    0 -> "视频检测"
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

        // 底部播放统计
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
                    progress = (currentSec / duration.coerceAtLeast(1f)).coerceIn(0f, 1f),
                    modifier = Modifier.fillMaxWidth(),
                    color = Color(0xFF22C55E),
                    trackColor = Color(0x33FFFFFF)
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text("已检测 ${frames.size} 帧", color = Color(0xFF9CA3AF), fontSize = 12.sp)
                    Text("类别 ${stats.size}", color = Color(0xFF22C55E), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Text(
                        "目标 ${stats.values.sum()}",
                        color = Color(0xFFEF4444), fontSize = 12.sp, fontWeight = FontWeight.Bold
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    if (currentFrame?.dets?.isNotEmpty() == true)
                        currentFrame.dets.joinToString(" · ") { "${ModelMapping.CLASS_CN[it.className] ?: it.className} ${(it.confidence * 100).toInt()}%" }
                    else "扫描中...",
                    color = Color.White, fontSize = 12.sp
                )
                (errorMsg ?: analysisWarning)?.let {
                    Spacer(Modifier.height(6.dp))
                    Text(it, color = Color(0xFFFCA5A5), fontSize = 11.sp)
                }
            }
        }

        // 阶段3：AI 结果
        if (phase >= 2) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.82f)
                    .align(Alignment.BottomCenter)
                    .background(Color(0xF20F172A), RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
                    .navigationBarsPadding()
                    .padding(16.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.AutoAwesome, null, tint = Color(0xFF22C55E), modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (isGenerating) "AI 诊断中..." else "AI 智能诊断",
                        color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.weight(1f))
                    Text(
                        when (diagMode) { "quick" -> "快速诊断"; "deep" -> "仔细诊断"; else -> "" },
                        color = Color(0xFF64748B), fontSize = 11.sp
                    )
                }
                Spacer(Modifier.height(10.dp))
                // 朗读 / 导出 PDF（固定在面板顶部，确保可见）
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = { speak(advice) },
                        modifier = Modifier.weight(1f),
                        enabled = advice.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF22C55E))
                    ) {
                        Icon(Icons.Default.VolumeUp, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("朗读", fontSize = 12.sp)
                    }
                    Button(
                        onClick = { exportPdfLocal() },
                        modifier = Modifier.weight(1f),
                        enabled = frames.isNotEmpty(),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF3B82F6))
                    ) {
                        Icon(Icons.Default.FileDownload, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("导出PDF", fontSize = 12.sp)
                    }
                }
                Spacer(Modifier.height(10.dp))
                if (isGenerating && advice.isEmpty()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            color = Color(0xFF22C55E),
                            strokeWidth = 2.dp
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("AI 正在生成防治建议...", color = Color(0xFF9CA3AF), fontSize = 12.sp)
                    }
                }
                Column(modifier = Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                    Text(advice, color = Color(0xFFE5E7EB), fontSize = 12.sp, lineHeight = 19.sp)
                    (errorMsg ?: analysisWarning)?.let {
                        Spacer(Modifier.height(6.dp))
                        Text(it, color = Color(0xFFFCA5A5), fontSize = 11.sp)
                    }
                }
            }
        }
    }

    // 诊断方式选择弹窗
    if (showModeDialog) {
        AlertDialog(
            onDismissRequest = { },
            title = { Text("选择诊断方式", fontWeight = FontWeight.Bold) },
            text = { Text("检测完成：共 ${frames.size} 帧，共 ${stats.size} 类，检出目标 ${stats.values.sum()} 次。\n请选择 AI 诊断的详细程度：") },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = { showModeDialog = false; generate("quick") }) {
                        Text("快速诊断", fontWeight = FontWeight.Bold)
                    }
                    TextButton(onClick = { showModeDialog = false; generate("deep") }) {
                        Text("仔细诊断")
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { showModeDialog = false; onClose() }) {
                    Text("重新上传")
                }
            }
        )
    }
}

/** 拼接视频分析摘要（传给 AI 作上下文） */
private fun buildAnalysisText(
    fileName: String,
    duration: Float,
    frameCount: Int,
    stats: Map<String, Int>
): String {
    val counts = stats.entries.joinToString("、") { (k, v) ->
        "${ModelMapping.CLASS_CN[k] ?: k} ${v} 次"
    }.ifEmpty { "未检测到目标，状态未知，请复核" }
    return "文件 $fileName，时长 ${duration.toInt()} 秒，采样 $frameCount 帧。目标统计：$counts。"
}
