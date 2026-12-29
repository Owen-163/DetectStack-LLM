package com.detectstack.llm.feature.detection

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Matrix
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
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
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.detectstack.llm.core.data.model.Detection
import com.detectstack.llm.core.data.model.ModelMapping
import com.detectstack.llm.core.data.model.SSEEvent
import com.detectstack.llm.core.data.repository.DetectionRepository
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.Executors

/**
 * 实时摄像头检测：
 * CameraX 预览 + 每 ~700ms 抓一帧上传电脑后端 /api/detect + 画面叠加检测框。
 * 需要手机与电脑在同一局域网且后端服务已启动。
 */
private data class LiveFrame(val jpeg: ByteArray, val detections: List<Detection>, val timeMs: Float)

@Composable
fun CameraLiveScreen(onClose: () -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val repository = remember { DetectionRepository.getInstance() }
    val localTts = rememberLocalTts()
    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }

    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA)
                == PackageManager.PERMISSION_GRANTED
        )
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> hasPermission = granted }

    LaunchedEffect(Unit) {
        if (!hasPermission) permissionLauncher.launch(Manifest.permission.CAMERA)
    }

    var detections by remember { mutableStateOf<List<Detection>>(emptyList()) }
    var imageW by remember { mutableStateOf(0) }
    var imageH by remember { mutableStateOf(0) }
    var viewSize by remember { mutableStateOf(IntSize.Zero) }
    var frameCount by remember { mutableStateOf(0) }
    var lastError by remember { mutableStateOf<String?>(null) }
    var fpsText by remember { mutableStateOf("") }

    // === AI 解读 ===
    var showAiPanel by remember { mutableStateOf(false) }
    var isAiDiagnosing by remember { mutableStateOf(false) }
    var aiThinking by remember { mutableStateOf("") }
    var aiAdvice by remember { mutableStateOf("") }
    var aiError by remember { mutableStateOf<String?>(null) }
    val lastAnalyze = remember { java.util.concurrent.atomic.AtomicLong(0L) }

    var latestFrame by remember { mutableStateOf<LiveFrame?>(null) }
    var adviceFrame by remember { mutableStateOf<LiveFrame?>(null) }
    val busy = remember { AtomicBoolean(false) }
    val disposed = remember { AtomicBoolean(false) }
    var binding by remember { mutableStateOf<Triple<ProcessCameraProvider, Preview, ImageAnalysis>?>(null) }
    DisposableEffect(Unit) {
        onDispose {
            disposed.set(true)
            binding?.let { (provider, preview, analysis) ->
                analysis.clearAnalyzer()
                provider.unbind(preview, analysis)
            }
            analysisExecutor.shutdown()
        }
    }

    // 朗读 AI 建议（手机本地语音引擎，离线可用）
    fun speakAi() {
        if (aiAdvice.isBlank()) return
        if (!localTts.speak(aiAdvice)) {
            Toast.makeText(
                context,
                localTts.initError ?: "语音引擎未就绪，请稍后再试",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    // 导出当前画面的诊断 PDF（复用图片诊断的本地生成）
    fun exportAiPdf() {
        try {
            val frame = adviceFrame ?: return
            val bitmap = android.graphics.BitmapFactory.decodeByteArray(frame.jpeg, 0, frame.jpeg.size)
            exportPdf(context, bitmap, frame.detections, aiAdvice, "Backend-LLM", frame.timeMs)
        } catch (e: Exception) {
            Toast.makeText(context, "导出失败: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    if (!hasPermission) {
        Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("需要相机权限才能进行实时检测", color = Color.White, fontSize = 14.sp)
                Spacer(Modifier.height(12.dp))
                Button(onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) }) {
                    Text("授予相机权限")
                }
                Spacer(Modifier.height(8.dp))
                TextButton(onClick = onClose) { Text("返回", color = Color(0xFF9CA3AF)) }
            }
        }
        return
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .onSizeChanged { viewSize = it }
    ) {
        AndroidView(
            factory = { ctx ->
                val previewView = PreviewView(ctx).apply {
                    scaleType = PreviewView.ScaleType.FILL_CENTER
                }
                val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)
                cameraProviderFuture.addListener({
                    try {
                        if (disposed.get()) return@addListener
                        val cameraProvider = cameraProviderFuture.get()
                        val preview = Preview.Builder().build().also {
                            it.setSurfaceProvider(previewView.surfaceProvider)
                        }
                        val analysis = ImageAnalysis.Builder()
                            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                            .build()
                        analysis.setAnalyzer(analysisExecutor) { imageProxy ->
                            handleFrame(
                                imageProxy = imageProxy,
                                repository = repository,
                                lastAnalyze = lastAnalyze,
                                busy = busy,
                                scope = scope,
                                onImageSize = { w, h -> imageW = w; imageH = h },
                                onDetections = { latestFrame = it; detections = it.detections; frameCount += 1 },
                                onError = { lastError = it },
                                onFps = { fpsText = it }
                            )
                        }
                        binding = Triple(cameraProvider, preview, analysis)
                        cameraProvider.bindToLifecycle(
                            lifecycleOwner,
                            CameraSelector.DEFAULT_BACK_CAMERA,
                            preview,
                            analysis
                        )
                    } catch (e: Exception) {
                        lastError = "相机启动失败: ${e.message}"
                    }
                }, ContextCompat.getMainExecutor(ctx))
                previewView
            },
            modifier = Modifier.fillMaxSize()
        )

        // 检测框叠加层
        Canvas(modifier = Modifier.fillMaxSize()) {
            if (imageW <= 0 || imageH <= 0 || viewSize.width <= 0) return@Canvas
            val scale = maxOf(
                viewSize.width.toFloat() / imageW,
                viewSize.height.toFloat() / imageH
            )
            val dx = (viewSize.width - imageW * scale) / 2f
            val dy = (viewSize.height - imageH * scale) / 2f

            detections.forEach { det ->
                val box = det.box ?: return@forEach
                if (box.size < 4) return@forEach
                val x1 = box[0].toFloat() * scale + dx
                val y1 = box[1].toFloat() * scale + dy
                val x2 = box[2].toFloat() * scale + dx
                val y2 = box[3].toFloat() * scale + dy
                val isHealthy = det.isHealthy
                val color = if (!det.isLeafLabel) Color(0xFF2563EB) else if (isHealthy) Color(0xFF22C55E) else Color(0xFFEF4444)
                drawRect(
                    color = color,
                    topLeft = Offset(x1, y1),
                    size = Size((x2 - x1).coerceAtLeast(1f), (y2 - y1).coerceAtLeast(1f)),
                    style = Stroke(width = 4f)
                )
                val label = "${ModelMapping.CLASS_CN[det.className] ?: det.className} ${(det.confidence * 100).toInt()}%"
                val paint = android.graphics.Paint().apply {
                    textSize = 32f
                    this.color = android.graphics.Color.WHITE
                    isAntiAlias = true
                    isFakeBoldText = true
                }
                val bg = android.graphics.Paint().apply {
                    this.color = if (!det.isLeafLabel) 0xFF2563EB.toInt() else if (isHealthy) 0xFF16A34A.toInt() else 0xFFDC2626.toInt()
                }
                val tw = paint.measureText(label)
                drawContext.canvas.nativeCanvas.apply {
                    drawRect(x1, (y1 - 40f).coerceAtLeast(0f), x1 + tw + 14f, y1, bg)
                    drawText(label, x1 + 7f, (y1 - 10f).coerceAtLeast(26f), paint)
                }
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
            Text("实时摄像头检测", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.weight(1f))
            Box(
                modifier = Modifier
                    .background(Color(0xCCEF4444), RoundedCornerShape(4.dp))
                    .padding(horizontal = 8.dp, vertical = 3.dp)
            ) {
                Text("● LIVE", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
        }

        // 底部状态
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .background(Color(0xB3000000))
                .navigationBarsPadding()
                .padding(16.dp)
        ) {
            // AI 解读按钮（放在统计行上方，避免被底部遮挡）
            Button(
                onClick = {
                    val frame = latestFrame
                    if (frame == null) {
                        lastError = "还没有可分析的画面，请稍候再试"
                        return@Button
                    }
                    adviceFrame = frame
                    showAiPanel = true
                    isAiDiagnosing = true
                    aiThinking = ""; aiAdvice = ""; aiError = null
                    scope.launch {
                        repository.diagnoseFrame(frame.jpeg, 0.5f).fold(
                            onSuccess = { flow ->
                                flow.collect { e ->
                                    when (e) {
                                        is SSEEvent.Thinking -> aiThinking = e.content
                                        is SSEEvent.AdviceChunk -> aiAdvice += e.content
                                        is SSEEvent.AdviceDone -> { aiAdvice = e.content; isAiDiagnosing = false }
                                        is SSEEvent.Done -> isAiDiagnosing = false
                                        is SSEEvent.Error -> { aiAdvice = ""; aiThinking = ""; aiError = e.message; isAiDiagnosing = false }
                                        else -> {}
                                    }
                                }
                                isAiDiagnosing = false
                            },
                            onFailure = { e ->
                                aiError = "AI 诊断失败: ${e.message}"
                                isAiDiagnosing = false
                            }
                        )
                    }
                },
                enabled = !isAiDiagnosing,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF8B5CF6))
            ) {
                Icon(Icons.Default.AutoAwesome, null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (isAiDiagnosing) "AI 分析中..." else "AI 解读当前画面", fontSize = 13.sp)
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Text("已检测 $frameCount 帧", color = Color(0xFF9CA3AF), fontSize = 12.sp)
                if (fpsText.isNotEmpty()) Text(fpsText, color = Color(0xFF60A5FA), fontSize = 12.sp)
                Text("目标 ${detections.size}", color = Color(0xFFEF4444), fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(6.dp))
            Text(
                if (detections.isNotEmpty())
                    detections.joinToString(" · ") { "${ModelMapping.CLASS_CN[it.className] ?: it.className} ${(it.confidence * 100).toInt()}%" }
                else "对准叶片，自动检测中...",
                color = Color.White, fontSize = 12.sp
            )
            lastError?.let {
                Spacer(Modifier.height(6.dp))
                Text(it, color = Color(0xFFFCA5A5), fontSize = 11.sp)
            }
        }

        // AI 解读面板
        if (showAiPanel) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.68f)
                    .align(Alignment.BottomCenter)
                    .background(Color(0xF20F172A), RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
                    .padding(16.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.AutoAwesome, null, tint = Color(0xFF22C55E), modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("AI 智能诊断", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = { showAiPanel = false }) {
                        Text(if (isAiDiagnosing) "后台继续" else "关闭", color = Color(0xFF22C55E), fontSize = 13.sp)
                    }
                }
                Spacer(Modifier.height(10.dp))
                // 朗读 / 导出 PDF（固定在面板顶部，确保可见）
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = { speakAi() },
                        modifier = Modifier.weight(1f),
                        enabled = aiAdvice.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF22C55E))
                    ) {
                        Icon(Icons.Default.VolumeUp, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("朗读", fontSize = 12.sp)
                    }
                    Button(
                        onClick = { exportAiPdf() },
                        modifier = Modifier.weight(1f),
                        enabled = aiAdvice.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF3B82F6))
                    ) {
                        Icon(Icons.Default.FileDownload, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("导出PDF", fontSize = 12.sp)
                    }
                }
                if (isAiDiagnosing && aiThinking.isNotEmpty()) {
                    Text(
                        "思考中: " + aiThinking.takeLast(160),
                        color = Color(0xFF64748B), fontSize = 10.sp, maxLines = 2
                    )
                    Spacer(Modifier.height(6.dp))
                }
                if (aiAdvice.isEmpty() && isAiDiagnosing) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            color = Color(0xFF22C55E),
                            strokeWidth = 2.dp
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("AI 正在分析当前画面...", color = Color(0xFF9CA3AF), fontSize = 12.sp)
                    }
                }
                Spacer(Modifier.height(8.dp))
                Column(
                    modifier = Modifier.weight(1f).verticalScroll(rememberScrollState())
                ) {
                    Text(
                        aiAdvice,
                        color = Color(0xFFE5E7EB), fontSize = 12.sp, lineHeight = 19.sp
                    )
                }
                aiError?.let {
                    Spacer(Modifier.height(6.dp))
                    Text(it, color = Color(0xFFFCA5A5), fontSize = 11.sp)
                }
            }
        }
    }
}

/** 处理一帧：按节流间隔转 JPEG、上传后端检测（在分析线程执行，UI 更新切回主线程） */
private fun handleFrame(
    imageProxy: ImageProxy,
    repository: DetectionRepository,
    lastAnalyze: java.util.concurrent.atomic.AtomicLong,
    busy: AtomicBoolean,
    scope: kotlinx.coroutines.CoroutineScope,
    onImageSize: (Int, Int) -> Unit,
    onDetections: (LiveFrame) -> Unit,
    onError: (String) -> Unit,
    onFps: (String) -> Unit
) {
    val now = android.os.SystemClock.elapsedRealtime()
    if (now - lastAnalyze.get() < 700 || !busy.compareAndSet(false, true)) {
        imageProxy.close()
        return
    }
    lastAnalyze.set(now)
    try {
        var bitmap = imageProxy.toBitmap()
        try {
            val rotation = imageProxy.imageInfo.rotationDegrees
            if (rotation != 0) {
                val matrix = Matrix().apply { postRotate(rotation.toFloat()) }
                val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
                if (rotated !== bitmap) bitmap.recycle()
                bitmap = rotated
            }
            val w = bitmap.width
            val h = bitmap.height
            val jpeg = ByteArrayOutputStream().use {
                check(bitmap.compress(Bitmap.CompressFormat.JPEG, 70, it)) { "无法编码摄像头画面" }
                it.toByteArray()
            }
            scope.launch {
                repository.detectFrame(jpeg, 0.5f)
                    .onSuccess {
                        onImageSize(w, h)
                        onDetections(LiveFrame(jpeg, it.detections, it.timeMs))
                        onFps("${android.os.SystemClock.elapsedRealtime() - now}ms/帧")
                    }
                    .onFailure { onError("连接失败: ${it.message}") }
            }.invokeOnCompletion { busy.set(false) }
        } finally {
            bitmap.recycle()
        }
    } catch (e: Exception) {
        busy.set(false)
        scope.launch { onError("帧处理失败: ${e.message}") }
    } finally {
        imageProxy.close()
    }
}
