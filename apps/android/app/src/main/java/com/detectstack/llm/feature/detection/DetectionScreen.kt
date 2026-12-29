package com.detectstack.llm.feature.detection

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ImageDecoder
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Base64
import android.util.Log
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.activity.compose.BackHandler
import com.detectstack.llm.core.data.model.DiagnosisMode
import com.detectstack.llm.core.data.model.Detection
import com.detectstack.llm.core.data.model.DiagnosisRecord
import com.detectstack.llm.core.data.model.ModelMapping
import com.detectstack.llm.core.detection.YOLODetector
import com.detectstack.llm.core.detection.DetectionDrawer
import com.detectstack.llm.core.data.model.SSEEvent
import com.detectstack.llm.core.data.model.DetectorSettings
import com.detectstack.llm.core.data.remote.NetworkModule
import com.detectstack.llm.core.data.repository.DiagnosisHistory
import com.detectstack.llm.core.data.repository.DetectionRepository
import com.detectstack.llm.core.ui.components.TopHero
import com.detectstack.llm.core.ui.theme.Primary500
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.io.File

private data class AdviceModule(val title: String, val content: String)

@Composable
fun DetectionScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repository = remember { DetectionRepository.getInstance() }
    val localTts = rememberLocalTts()

    // === 状态 ===
    var selectedBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var selectedFileName by remember { mutableStateOf<String?>(null) }
    var isDetecting by remember { mutableStateOf(false) }
    var hasStarted by remember { mutableStateOf(false) } // 是否已点"开始诊断"
    var detectionResults by remember { mutableStateOf<List<Detection>>(emptyList()) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var aiThinking by remember { mutableStateOf("") }
    var aiAdvice by remember { mutableStateOf("") }
    var annotatedBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var detectedTimeMs by remember { mutableStateOf(0f) }
    var showModelDialog by remember { mutableStateOf(false) }
    var selectedModel by remember { mutableStateOf("后端配置 LLM") }
    var diagnosisMode by remember { mutableStateOf(DiagnosisMode.QUICK) }

    // === 视频检测状态 ===
    var showVideoDemo by remember { mutableStateOf(false) }
    var showCameraLive by remember { mutableStateOf(false) }
    var videoUri by remember { mutableStateOf<Uri?>(null) }
    var isVideoProcessing by remember { mutableStateOf(false) }
    var videoProgress by remember { mutableStateOf(0) }
    var videoStatsText by remember { mutableStateOf("") }
    var videoFrameBitmap by remember { mutableStateOf<Bitmap?>(null) }

    // === TTS（调用后端 Edge TTS）===
    var isSpeaking by remember { mutableStateOf(false) }
    var mediaPlayer by remember { mutableStateOf<android.media.MediaPlayer?>(null) }
    var ttsJob by remember { mutableStateOf<Job?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            mediaPlayer?.stop()
            mediaPlayer?.release()
        }
    }

    val models = listOf("后端配置 LLM", "OpenAI 兼容接口", "本地 Ollama / vLLM", "模拟演示 (Mock)")

    // === 相机 ===
    var photoUri by remember { mutableStateOf<Uri?>(null) }
    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { success ->
        if (success) {
            photoUri?.let { uri ->
                selectedBitmap = getBitmapFromUri(context, uri)
                selectedFileName = "拍照_${System.currentTimeMillis()}.jpg"
                hasStarted = false
                detectionResults = emptyList()
                annotatedBitmap = null
                aiThinking = ""; aiAdvice = ""; errorMessage = null
                Toast.makeText(context, "✅ 拍照成功", Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun remoteMediaAllowed(): Boolean {
        if (DetectorSettings.get(context) != DetectorSettings.LOCAL) return true
        Toast.makeText(context, "本地模式仅支持图片。摄像头和视频需要手动切换到联网模式，当前不会上传。", Toast.LENGTH_LONG).show()
        return false
    }

    fun openCamera() {
        if (!remoteMediaAllowed()) return
        // 打开实时摄像头检测页（CameraX 预览 + 上传后端检测）
        showCameraLive = true
    }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        uri?.let {
            selectedBitmap = getBitmapFromUri(context, it)
            selectedFileName = getFileName(context, it)
            hasStarted = false
            detectionResults = emptyList()
            annotatedBitmap = null
            aiThinking = ""; aiAdvice = ""; errorMessage = null
        }
    }

    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        uri?.let { Toast.makeText(context, "✅ 文件夹已选择", Toast.LENGTH_SHORT).show() }
    }

    val videoPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null && remoteMediaAllowed()) {
            selectedFileName = getFileName(context, uri)
            videoUri = uri
            // 进入真实视频检测流程：上传 → 逐帧检测 → 播放叠加框 → 选诊断方式 → AI 结果
            showVideoDemo = true
        }
    }

    // === 朗读（调用后端 Edge TTS）===
    fun stopSpeaking() {
        ttsJob?.cancel()
        try { mediaPlayer?.stop() } catch (_: Exception) {}
        try { mediaPlayer?.release() } catch (_: Exception) {}
        mediaPlayer = null
        isSpeaking = false
    }

    fun speakText(text: String) {
        if (text.isBlank()) return
        stopSpeaking()
        isSpeaking = true
        // 使用手机本地语音引擎（离线，不依赖后端 TTS）
        val ok = localTts.speak(text)
        if (!ok) {
            isSpeaking = false
            Toast.makeText(
                context,
                localTts.initError ?: "语音引擎未就绪，请稍后再试",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    fun speakModule(module: AdviceModule) {
        speakText(module.title + "：" + module.content)
    }

    fun speakAllAdvice() {
        speakText(aiAdvice)
    }

    // === 诊断 ===
    fun performDiagnosis() {
        val bitmap = selectedBitmap ?: return
        hasStarted = true
        scope.launch {
            isDetecting = true
            errorMessage = null
            aiThinking = ""; aiAdvice = ""
            annotatedBitmap = null
            detectedTimeMs = 0f
            try {
                if (DetectorSettings.get(context) == DetectorSettings.LOCAL) {
                    val localDetector = YOLODetector()
                    if (!localDetector.isModelAvailable(context)) {
                        errorMessage = "未检测到本地 ONNX 模型。请前往「我的 → 设置 → 本地模型管理」导入 .onnx 文件，或在「我的 → 选择检测模型」切换为「联网模型」连接电脑局域网服务端。"
                        isDetecting = false
                        return@launch
                    }
                    localDetector.loadModel(context).onFailure { e ->
                        errorMessage = e.message ?: "本地模型加载失败"
                        isDetecting = false
                        return@launch
                    }
                    localDetector.detect(bitmap, conf = 0.5f, iou = ModelMapping.DEFAULT_IOU).fold(
                        onSuccess = { (dets, timeMs) ->
                            detectionResults = dets
                            detectedTimeMs = timeMs
                            annotatedBitmap = DetectionDrawer.draw(bitmap, dets)
                            aiAdvice = "1. 本地检测完成：共检测到 ${dets.size} 个目标（耗时 ${timeMs.toInt()}ms）。\n2. 说明：当前为离线 ONNX 检测模式，未调用远程大模型分析接口。"
                            if (dets.isNotEmpty() && dets.all { it.isLeafLabel }) {
                                val topDet = dets.filterNot { it.isHealthy }.ifEmpty { dets }.maxByOrNull { it.confidence }
                                DiagnosisHistory.saveRecord(context, DiagnosisRecord(
                                    timestamp = System.currentTimeMillis(),
                                    diseaseName = topDet?.displayName ?: "object",
                                    confidence = topDet?.confidence ?: 0f,
                                    isHealthy = dets.all { it.isHealthy },
                                    timeMs = timeMs,
                                    modelName = "Local-ONNX"
                                ))
                            }
                            Toast.makeText(context, "本地检测完成", Toast.LENGTH_SHORT).show()
                        },
                        onFailure = { e -> errorMessage = e.message ?: "本地检测失败" }
                    )
                    localDetector.release()
                    isDetecting = false
                    return@launch
                }
                // 压缩图片：最大 400px 宽，质量 50，确保秒传到手机
                val maxDim = maxOf(bitmap.width, bitmap.height)
                val scale = if (maxDim > 400) 400f / maxDim else 1f
                val scaledBitmap = if (scale < 1f) {
                    Bitmap.createScaledBitmap(bitmap, (bitmap.width * scale).toInt(), (bitmap.height * scale).toInt(), true)
                } else bitmap
                val tempFile = File(context.cacheDir, "detect_${System.currentTimeMillis()}.jpg")
                java.io.FileOutputStream(tempFile).use { out -> scaledBitmap.compress(Bitmap.CompressFormat.JPEG, 50, out) }
                Log.d("DetectionScreen", "Image compressed: ${tempFile.length() / 1024}KB")
                if (scaledBitmap !== bitmap) scaledBitmap.recycle()
                Toast.makeText(context, "🔍 正在检测...", Toast.LENGTH_SHORT).show()

                var receivedDetection = false
                repository.diagnoseStream(imageFile = tempFile, confidence = 0.9f, mode = diagnosisMode).fold(
                    onSuccess = { flow ->
                        flow.collect { event ->
                            when (event) {
                                is SSEEvent.DetectionEvent -> {
                                    receivedDetection = true
                                    detectionResults = event.detections
                                    detectedTimeMs = event.timeMs
                                    annotatedBitmap = try {
                                        if (event.annotatedImageBase64.isNotBlank()) {
                                            val bytes = Base64.decode(event.annotatedImageBase64, Base64.DEFAULT)
                                            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                                        } else null
                                    } catch (e: Exception) {
                                        Log.e("DetectionScreen", "Failed to decode image", e); null
                                    }
                                }
                                is SSEEvent.Thinking -> { aiThinking = event.content }
                                is SSEEvent.AdviceChunk -> { aiAdvice += event.content }
                                is SSEEvent.AdviceDone -> { aiAdvice = event.content.ifEmpty { aiAdvice } }
                                is SSEEvent.Done -> {
                                    Toast.makeText(context, "✅ 诊断完成", Toast.LENGTH_SHORT).show()
                                    // 保存诊断记录到本地
                                    if (detectionResults.isNotEmpty() && detectionResults.all { it.isLeafLabel }) {
                                        val topDet = detectionResults.filterNot { it.isHealthy }.ifEmpty { detectionResults }.maxByOrNull { it.confidence }
                                        val record = DiagnosisRecord(
                                            timestamp = System.currentTimeMillis(),
                                            diseaseName = topDet?.displayName ?: "未知",
                                            confidence = topDet?.confidence ?: 0f,
                                            isHealthy = detectionResults.all { it.isHealthy },
                                            timeMs = detectedTimeMs,
                                            modelName = selectedModel
                                        )
                                        DiagnosisHistory.saveRecord(context, record)
                                    }
                                }
                                is SSEEvent.Error -> {
                                    aiAdvice = ""
                                    aiThinking = ""
                                    errorMessage = if (receivedDetection) "检测结果已保留，AI 分析未完成：${event.message}" else event.message
                                    Toast.makeText(context, errorMessage, Toast.LENGTH_LONG).show()
                                }
                                else -> {}
                            }
                        }
                    },
                    onFailure = { e ->
                        val msg = e.message ?: "未知错误"
                        errorMessage = when {
                            msg.contains("网络错误") || msg.contains("timeout", true) || msg.contains("connect", true) ->
                                "无法连接服务器（${NetworkModule.getBaseUrl()}）。请确认电脑服务已启动、热点已连，并到「我的 → 设置」手动配置电脑局域网 IP（当前默认不自动连接）"
                            msg.contains("404") -> "服务未找到，请确认后端服务已启动（端口7860）"
                            msg.contains("500") -> "服务器内部错误，请稍后重试"
                            msg.contains("流式") -> "流式诊断请求失败，请检查网络连接"
                            else -> msg  // 直接显示原始错误信息，标题已有"诊断失败"
                        }
                        // 显示 Toast 提示
                        Toast.makeText(context, "❌ 诊断失败: $errorMessage", Toast.LENGTH_LONG).show()
                    }
                )
                tempFile.delete()
            } catch (e: Exception) {
                val msg = e.message ?: "未知异常"
                errorMessage = when {
                    msg.contains("网络", true) || msg.contains("timeout", true) || msg.contains("connect", true) ->
                        "网络连接失败，请检查手机与电脑是否在同一局域网"
                    else -> msg  // 直接显示原始错误信息
                }
                Toast.makeText(context, "❌ 诊断错误: $errorMessage", Toast.LENGTH_LONG).show()
            }
            isDetecting = false
        }
    }

    // === 清除 ===
    fun clearAll() {
        selectedBitmap = null; selectedFileName = null
        hasStarted = false; detectionResults = emptyList(); annotatedBitmap = null
        aiThinking = ""; aiAdvice = ""; errorMessage = null
        isDetecting = false; isSpeaking = false; stopSpeaking()
    }

    // === 返回键处理：返回上一步 ===
    BackHandler(enabled = hasStarted || selectedBitmap != null) {
        when {
            hasStarted -> {
                hasStarted = false
                detectionResults = emptyList()
                annotatedBitmap = null
                aiThinking = ""; aiAdvice = ""; errorMessage = null
                isDetecting = false; isSpeaking = false; stopSpeaking()
            }
            selectedBitmap != null -> {
                clearAll()
            }
        }
    }

    // ======================== UI ========================
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFFF5F7FA))
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp)
                .padding(top = 56.dp)  // 添加状态栏高度的padding
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
        // ====== 状态1：未选图片 → 显示使用指南 + 上传按钮 ======
        if (selectedBitmap == null) {
            Spacer(modifier = Modifier.height(8.dp))
            // 使用指南（钉钉风格卡片）
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(modifier = Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)).background(Color(0xFF10B981).copy(alpha = 0.12f)), contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.Info, null, Modifier.size(20.dp), tint = Color(0xFF10B981))
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Text("使用指南", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Color(0xFF333333))
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    GuideStep("1", "选择图片", "点击下方按钮从相册选择叶片图片")
                    Spacer(modifier = Modifier.height(6.dp))
                    GuideStep("2", "选择模型", "选择 AI 模型和诊断模式")
                    Spacer(modifier = Modifier.height(6.dp))
                    GuideStep("3", "开始诊断", "点击诊断按钮，AI 自动分析并给出建议")
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
            // 上传按钮 2x2（钉钉风格网格）
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OptionButton(Modifier.weight(1f), Icons.Default.PhotoLibrary, "上传图片", "从相册选择", listOf(Color(0xFF10B981), Color(0xFF059669))) { imagePicker.launch("image/*") }
                        OptionButton(Modifier.weight(1f), Icons.Default.Folder, "上传文件夹", "批量选择", listOf(Color(0xFF3B82F6), Color(0xFF2563EB))) { folderPicker.launch(null) }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OptionButton(Modifier.weight(1f), Icons.Default.Videocam, "上传视频", "逐帧检测", listOf(Color(0xFFF59E0B), Color(0xFFD97706))) { videoPicker.launch("video/*") }
                        OptionButton(Modifier.weight(1f), Icons.Default.CameraAlt, "打开摄像头", "实时检测", listOf(Color(0xFFEF4444), Color(0xFFDC2626))) { openCamera() }
                    }
                }
            }
            // 视频检测进度与结果
            if (isVideoProcessing || videoProgress > 0 || videoStatsText.isNotEmpty()) {
                Spacer(modifier = Modifier.height(10.dp))
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                if (isVideoProcessing) "🎬 视频检测中..." else "🎬 视频检测完成",
                                fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color(0xFF333333)
                            )
                            Spacer(modifier = Modifier.weight(1f))
                            Text("$videoProgress%", fontSize = 12.sp, color = Color(0xFFF59E0B), fontWeight = FontWeight.Bold)
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        LinearProgressIndicator(
                            progress = videoProgress / 100f,
                            modifier = Modifier.fillMaxWidth(),
                            color = Color(0xFFF59E0B),
                            trackColor = Color(0xFFFEF3C7)
                        )
                        if (videoStatsText.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(videoStatsText, fontSize = 11.sp, color = Color(0xFF6B7280))
                        }
                        videoFrameBitmap?.let { bmp ->
                            Spacer(modifier = Modifier.height(8.dp))
                            androidx.compose.foundation.Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = "视频检测帧",
                                modifier = Modifier.fillMaxWidth().height(160.dp).clip(RoundedCornerShape(8.dp)),
                                contentScale = androidx.compose.ui.layout.ContentScale.Fit
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
            // 模型选择 + 诊断模式（钉钉风格）
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Row(modifier = Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedCard(modifier = Modifier.weight(1f).height(48.dp).clickable { showModelDialog = true }, shape = RoundedCornerShape(8.dp)) {
                        Row(modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                            Icon(Icons.Default.SmartToy, null, Modifier.size(18.dp), tint = Color(0xFF10B981))
                            Spacer(modifier = Modifier.width(6.dp))
                            Column { Text("模型", fontSize = 10.sp, color = Color(0xFF999999)); Text(selectedModel, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF333333)) }
                            Icon(Icons.Default.ExpandMore, null, Modifier.size(14.dp))
                        }
                    }
                    OutlinedCard(modifier = Modifier.weight(1f).height(48.dp).clickable { diagnosisMode = if (diagnosisMode == DiagnosisMode.QUICK) DiagnosisMode.DETAILED else DiagnosisMode.QUICK }, shape = RoundedCornerShape(8.dp)) {
                        Row(modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                            Icon(Icons.Default.Speed, null, Modifier.size(18.dp), tint = Color(0xFF10B981))
                            Spacer(modifier = Modifier.width(6.dp))
                            Column { Text("诊断模式", fontSize = 10.sp, color = Color(0xFF999999)); Text(if (diagnosisMode == DiagnosisMode.QUICK) "快速诊断" else "仔细诊断", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF333333)) }
                        }
                    }
                }
            }
        }

        // ====== 状态2：已选图片 → 显示上传照片 + 模型选择 + 诊断按钮 ======
        if (selectedBitmap != null && !hasStarted) {
            // 上传的照片
            Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(modifier = Modifier.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Image(bitmap = selectedBitmap!!.asImageBitmap(), contentDescription = "叶片照片", modifier = Modifier.fillMaxWidth().height(200.dp).clip(RoundedCornerShape(12.dp)))
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(selectedFileName ?: "叶片照片", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Spacer(modifier = Modifier.height(12.dp))

            // 模型选择 + 诊断模式
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedCard(modifier = Modifier.weight(1f).height(50.dp).clickable { showModelDialog = true }, shape = RoundedCornerShape(12.dp)) {
                    Row(modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                        Icon(Icons.Default.SmartToy, null, Modifier.size(18.dp), tint = Primary500)
                        Spacer(modifier = Modifier.width(6.dp))
                        Column { Text("模型", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant); Text(selectedModel, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                        Icon(Icons.Default.ExpandMore, null, Modifier.size(14.dp))
                    }
                }
                OutlinedCard(modifier = Modifier.weight(1f).height(50.dp).clickable { diagnosisMode = if (diagnosisMode == DiagnosisMode.QUICK) DiagnosisMode.DETAILED else DiagnosisMode.QUICK }, shape = RoundedCornerShape(12.dp)) {
                    Row(modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                        Icon(Icons.Default.Speed, null, Modifier.size(18.dp), tint = Primary500)
                        Spacer(modifier = Modifier.width(6.dp))
                        Column { Text("诊断模式", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant); Text(if (diagnosisMode == DiagnosisMode.QUICK) "快速诊断" else "仔细诊断", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                    }
                }
            }
            Spacer(modifier = Modifier.height(12.dp))

            // 诊断按钮
            Button(onClick = { performDiagnosis() }, modifier = Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(14.dp), colors = ButtonDefaults.buttonColors(containerColor = Primary500)) {
                Icon(Icons.Default.SmartToy, null, Modifier.size(22.dp), tint = Color.White)
                Spacer(modifier = Modifier.width(8.dp))
                Text(if (diagnosisMode == DiagnosisMode.QUICK) "快速诊断" else "仔细诊断", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            }
            Spacer(modifier = Modifier.height(8.dp))
            // 重新选择
            TextButton(onClick = { clearAll() }) { Text("重新选择图片", fontSize = 12.sp, color = Color(0xFF6B7280)) }
        }

        // ====== 状态3：已开始诊断 → 显示结果 ======
        if (hasStarted) {
            // ---- 3a. 带框检测结果图（直接输出）----
            Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), border = BorderStroke(1.dp, Color(0xFFE5E7EB))) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Default.CheckCircle, null, Modifier.size(20.dp), tint = Color(0xFF10B981))
                            Text("检测结果", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        }
                        if (isDetecting && detectionResults.isEmpty()) CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    val displayBitmap = annotatedBitmap ?: selectedBitmap
                    if (displayBitmap != null) {
                        Image(bitmap = displayBitmap.asImageBitmap(), contentDescription = "检测结果", modifier = Modifier.fillMaxWidth().height(300.dp).clip(RoundedCornerShape(12.dp)))
                    } else {
                        Box(modifier = Modifier.fillMaxWidth().height(200.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xFFF3F4F6)), contentAlignment = Alignment.Center) { Text("正在等待检测图...", color = Color(0xFF9CA3AF)) }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    if (detectionResults.isNotEmpty()) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            Text("推理耗时: ${"%.0f".format(detectedTimeMs)}ms", fontSize = 12.sp, color = Color(0xFF6B7280))
                            Text("检测到 ${detectionResults.size} 个目标", fontSize = 12.sp, color = Color(0xFF334155))
                        }
                    } else {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            Text("推理耗时: ${"%.0f".format(detectedTimeMs)}ms", fontSize = 12.sp, color = Color(0xFF6B7280))
                            Text(when { isDetecting -> "检测中..."; errorMessage != null -> "检测失败"; else -> "未检测到目标，状态未知" }, fontSize = 12.sp, color = Color(0xFFF59E0B))
                        }
                    }
                    // 目标置信度
                    if (detectionResults.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            detectionResults.forEach { det ->
                                val color = Color(0xFF2563EB)
                                val label = "${det.displayName} · 置信度 ${(det.confidence * 100).toInt()}%"
                                Row(modifier = Modifier.border(BorderStroke(1.dp, color.copy(alpha = 0.3f)), RoundedCornerShape(20.dp)).padding(horizontal = 10.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Box(modifier = Modifier.size(6.dp).clip(RoundedCornerShape(3.dp)).background(color))
                                    Text(label, fontSize = 11.sp, fontWeight = FontWeight.Medium, color = color)
                                }
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(12.dp))

            // ---- 3b. AI 思考过程（实时流式输出，带模型名）----
            if (aiThinking.isNotBlank()) {
                Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), border = BorderStroke(1.dp, Color(0xFFE5E7EB))) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Default.SmartToy, null, Modifier.size(20.dp), tint = Primary500)
                            Text("由 $selectedModel 大模型进行诊断", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Primary500)
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Box(modifier = Modifier.fillMaxWidth().height(120.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xFFF8F9FA)).padding(12.dp).verticalScroll(rememberScrollState())) {
                            Text(text = aiThinking.ifBlank { "等待模型输出思考过程..." }, fontSize = 12.sp, color = Color(0xFF6B7280), lineHeight = 18.sp)
                        }
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
            }

            // ---- 3c. AI 诊断建议（7个模块）----
            if (aiAdvice.isNotBlank()) {
                Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), border = BorderStroke(1.dp, Color(0xFFE5E7EB))) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("诊断建议", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                // 导出PDF
                                Button(onClick = { exportPdf(context, annotatedBitmap ?: selectedBitmap, detectionResults, aiAdvice, selectedModel, detectedTimeMs) },
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF6366F1)), shape = RoundedCornerShape(8.dp)) {
                                    Icon(Icons.Default.Description, null, Modifier.size(14.dp)); Spacer(modifier = Modifier.width(4.dp)); Text("导出PDF", fontSize = 11.sp)
                                }
                                if (isSpeaking) {
                                    Button(onClick = { stopSpeaking() }, colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444)), shape = RoundedCornerShape(8.dp)) {
                                        Icon(Icons.Default.Stop, null, Modifier.size(14.dp)); Spacer(modifier = Modifier.width(4.dp)); Text("停止", fontSize = 11.sp)
                                    }
                                }
                                Button(onClick = { speakAllAdvice() }, colors = ButtonDefaults.buttonColors(containerColor = Primary500), shape = RoundedCornerShape(8.dp)) {
                                    Icon(Icons.Default.VolumeUp, null, Modifier.size(14.dp)); Spacer(modifier = Modifier.width(4.dp)); Text("朗读全部", fontSize = 11.sp)
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        val modules = remember(aiAdvice) { parseAdviceModules(aiAdvice) }
                        if (modules.isEmpty()) {
                            Text(aiAdvice, fontSize = 13.sp, lineHeight = 20.sp)
                        } else {
                            modules.forEach { module ->
                                AdviceModuleCard(module = module, onSpeak = { speakModule(module) })
                                Spacer(modifier = Modifier.height(8.dp))
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
            }

            // 错误提示卡片
            if (errorMessage != null) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFFFEF2F2)),
                    border = BorderStroke(1.dp, Color(0xFFFECACA))
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)).background(Color(0xFFDC2626).copy(alpha = 0.12f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.Info, null, Modifier.size(20.dp), tint = Color(0xFFDC2626))
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("诊断失败", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Color(0xFFDC2626))
                                Text(
                                    text = errorMessage!!,
                                    fontSize = 12.sp,
                                    color = Color(0xFF991B1B),
                                    lineHeight = 18.sp
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        Button(
                            onClick = { performDiagnosis() },
                            modifier = Modifier.fillMaxWidth().height(40.dp),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626))
                        ) {
                            Icon(Icons.Default.SmartToy, null, Modifier.size(16.dp), tint = Color.White)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("重新诊断", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        }
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
            }

            // 清除按钮
            Button(onClick = { clearAll() }, modifier = Modifier.fillMaxWidth().height(44.dp), shape = RoundedCornerShape(12.dp), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444))) {
                Icon(Icons.Default.Clear, null, Modifier.size(18.dp)); Spacer(modifier = Modifier.width(8.dp)); Text("清除结果，重新诊断", fontWeight = FontWeight.Bold)
            }
        }
    }
}

    // 模型选择对话框
    if (showModelDialog) {
        AlertDialog(onDismissRequest = { showModelDialog = false }, title = { Text("选择 AI 模型") }, text = {
            Column { models.forEach { model -> DropdownMenuItem(text = { Column { Text(model, color = if (model == selectedModel) Primary500 else MaterialTheme.colorScheme.onSurface, fontWeight = if (model == selectedModel) FontWeight.Bold else FontWeight.Normal); if (model == "后端配置 LLM") { Text("由电脑局域网后端 .env 配置决定", fontSize = 10.sp, color = Color(0xFF6B7280)) } } }, onClick = { selectedModel = model; showModelDialog = false }) } }
        }, confirmButton = { TextButton(onClick = { showModelDialog = false }) { Text("取消") } })
    }

    // 真实视频检测（全屏覆盖）
    if (showVideoDemo && videoUri != null) {
        VideoDetectScreen(
            videoUri = videoUri!!,
            fileName = selectedFileName ?: "叶片巡检视频.mp4",
            onClose = { showVideoDemo = false; videoUri = null }
        )
    }
    // 实时摄像头检测（全屏覆盖）
    if (showCameraLive) {
        CameraLiveScreen(onClose = { showCameraLive = false })
    }
}

// ===== 模块卡片 =====
@Composable
private fun AdviceModuleCard(module: AdviceModule, onSpeak: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp), colors = CardDefaults.cardColors(containerColor = Color(0xFFF8F9FA)), border = BorderStroke(1.dp, Color(0xFFE5E7EB))) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(module.title, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Primary500)
                IconButton(onClick = onSpeak, modifier = Modifier.size(28.dp)) { Icon(Icons.Default.VolumeUp, "朗读", modifier = Modifier.size(16.dp), tint = Primary500) }
            }
            Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(Color(0xFFE5E7EB)))
            Text(module.content.ifBlank { "..." }, fontSize = 13.sp, lineHeight = 20.sp)
        }
    }
}

// ===== 解析7个模块 =====
private fun parseAdviceModules(text: String): List<AdviceModule> {
    if (text.isBlank()) return emptyList()
    val clean = text.replace("**", "").replace(Regex("^#+\\s*"), "").replace(Regex("-{3,}"), "").trim()
    val pattern = Regex("(\\d+[\\.、]?\\s*(病害描述|发病原因|不治疗后果|救治措施|预防管理|易混淆病害区分|安全注意事项)[：:]*)")
    val matches = pattern.findAll(clean).toList()
    if (matches.size >= 5) {
        return matches.mapIndexed { i, m ->
            val start = m.range.last + 1
            val end = if (i < matches.lastIndex) matches[i + 1].range.first else clean.length
            AdviceModule(m.groupValues[2].trim(), clean.substring(start, end).trim())
        }
    }
    val moduleNames = listOf("病害描述", "发病原因", "不治疗后果", "救治措施", "预防管理", "易混淆病害区分", "安全注意事项")
    val indices = mutableListOf<Pair<Int, String>>()
    moduleNames.forEach { name -> val idx = clean.indexOf(name); if (idx != -1) indices.add(idx to name) }
    indices.sortBy { it.first }
    if (indices.size >= 5) {
        return indices.mapIndexed { i, (idx, name) ->
            val start = idx + name.length
            var s = start; while (s < clean.length && Regex("[\\s：:]").matches(clean[s].toString())) s++
            val end = if (i < indices.lastIndex) indices[i + 1].first else clean.length
            AdviceModule(name, clean.substring(s, end).trim())
        }
    }
    val paragraphs = clean.split(Regex("\\n\\s*\\n")).filter { it.trim().length > 10 }
    if (paragraphs.size >= 5) return paragraphs.mapIndexed { i, p -> AdviceModule(moduleNames.getOrElse(i) { "建议${i + 1}" }, p.trim()) }
    return listOf(AdviceModule("诊断建议", clean))
}

/** 把相册选中的视频复制到缓存目录，供上传使用 */
internal fun copyUriToFile(context: Context, uri: Uri, dir: File): File? {
    return try {
        val file = File(dir, "video_${System.currentTimeMillis()}.mp4")
        context.contentResolver.openInputStream(uri)?.use { input ->
            file.outputStream().use { output -> input.copyTo(output) }
        }
        if (file.exists() && file.length() > 0) file else null
    } catch (e: Exception) {
        null
    }
}

/** base64 字符串转 Bitmap（视频帧） */
private fun base64ToBitmap(b64: String): Bitmap? {
    return try {
        val bytes = android.util.Base64.decode(b64, android.util.Base64.DEFAULT)
        android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
    } catch (e: Exception) {
        null
    }
}

private fun getBitmapFromUri(context: Context, uri: Uri): Bitmap? {
    return try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) { val src = ImageDecoder.createSource(context.contentResolver, uri); ImageDecoder.decodeBitmap(src) { decoder, _, _ -> decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE } }
        else { @Suppress("DEPRECATION") MediaStore.Images.Media.getBitmap(context.contentResolver, uri) }
    } catch (e: Exception) { null }
}

private fun getFileName(context: Context, uri: Uri): String {
    var name = "unknown"
    context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
        val i = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
        if (cursor.moveToFirst() && i >= 0) name = cursor.getString(i)
    }
    return name
}

@Composable
private fun GuideStep(number: String, title: String, description: String) {
    Row(verticalAlignment = Alignment.Top) {
        Box(modifier = Modifier.size(22.dp).clip(androidx.compose.foundation.shape.CircleShape).background(Primary500), contentAlignment = Alignment.Center) { Text(number, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White) }
        Spacer(modifier = Modifier.width(10.dp))
        Column { Text(title, fontSize = 13.sp, fontWeight = FontWeight.Bold); Text(description, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}

@Composable
private fun OptionButton(modifier: Modifier, icon: ImageVector, title: String, subtitle: String, colors: List<Color>, onClick: () -> Unit) {
    Card(modifier = modifier.height(80.dp).clickable(onClick = onClick), shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = Color.Transparent)) {
        Box(modifier = Modifier.fillMaxSize().background(Brush.linearGradient(colors), RoundedCornerShape(14.dp)).padding(10.dp), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(icon, null, Modifier.size(22.dp), tint = Color.White)
                Spacer(modifier = Modifier.height(4.dp))
                Text(title, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White)
                Text(subtitle, fontSize = 9.sp, color = Color.White.copy(alpha = 0.8f))
            }
        }
    }
}

// ===== PDF 导出（本地生成，供图片/摄像头/视频页共用）=====
internal fun exportPdf(
    context: Context, bitmap: Bitmap?, detections: List<Detection>,
    advice: String, model: String, timeMs: Float?, resultTitle: String = "检测结果"
) {
    try {
        val doc = PdfDocument()
        try {
            var number = 1
            fun newPage() = doc.startPage(PdfDocument.PageInfo.Builder(595, 842, number++).create())
            var page = newPage()
            var y = 40f
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            fun nextPageIfNeeded(height: Float) {
                if (y + height <= 810f) return
                doc.finishPage(page)
                page = newPage()
                y = 40f
            }
            fun paragraph(value: String, size: Float = 11f, bold: Boolean = false) {
                paint.textSize = size
                paint.isFakeBoldText = bold
                paint.color = android.graphics.Color.DKGRAY
                val lineHeight = size + 6f
                for (part in value.lineSequence()) {
                    for (line in breakText(part, 515f, paint).ifEmpty { listOf("") }) {
                        nextPageIfNeeded(lineHeight)
                        page.canvas.drawText(line, 40f, y, paint)
                        y += lineHeight
                    }
                }
            }
            try {
                paragraph("DetectStack-LLM - 检测分析报告", 18f, true)
                val generated = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.getDefault()).format(java.util.Date())
                val measured = timeMs?.let { "%.0f ms".format(it) } ?: "未提供"
                paragraph("生成时间: $generated  |  模型: $model  |  推理耗时: $measured", 10f)
                if (bitmap != null) {
                    val scale = minOf(515f / bitmap.width, 300f / bitmap.height)
                    val w = bitmap.width * scale
                    val h = bitmap.height * scale
                    nextPageIfNeeded(h + 15)
                    val left = (595f - w) / 2
                    page.canvas.drawBitmap(bitmap, null, android.graphics.RectF(left, y, left + w, y + h), null)
                    y += h + 15
                }
                paragraph(resultTitle, 13f, true)
                if (detections.isEmpty()) paragraph("未检测到目标，状态未知")
                for (d in detections) paragraph("${d.displayName}  置信度: ${(d.confidence * 100).toInt()}%")
                paragraph("分析说明", 13f, true)
                paragraph(advice.ifBlank { "暂无分析说明" })
            } finally {
                doc.finishPage(page)
            }

            val fileName = "DetectStack-LLM_Report_${java.util.UUID.randomUUID()}.pdf"
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val resolver = context.contentResolver
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                    put(MediaStore.Downloads.MIME_TYPE, "application/pdf")
                    put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
                val uri = checkNotNull(resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)) { "无法创建下载文件" }
                try {
                    checkNotNull(resolver.openOutputStream(uri)) { "无法打开下载文件" }.use { doc.writeTo(it) }
                    check(resolver.update(uri, ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }, null, null) > 0) { "文件未发布" }
                } catch (e: Exception) {
                    runCatching { resolver.delete(uri, null, null) }
                    throw e
                }
            } else {
                val dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                val file = File(dir, fileName)
                try {
                    file.outputStream().use { doc.writeTo(it) }
                } catch (e: Exception) {
                    file.delete()
                    throw e
                }
            }
        } finally {
            doc.close()
        }
        Toast.makeText(context, "PDF 已保存到下载目录", Toast.LENGTH_LONG).show()
    } catch (e: Exception) {
        Toast.makeText(context, "导出失败: ${e.message}", Toast.LENGTH_LONG).show()
    }
}

private fun breakText(text: String, maxWidth: Float, paint: Paint): List<String> {
    val lines = mutableListOf<String>()
    var start = 0
    val chars = text.toCharArray()
    while (start < chars.size) {
        // 第三个参数是"从 start 开始要测量的字符数"，必须是剩余长度，否则越界导致导出失败
        val count = paint.breakText(chars, start, chars.size - start, maxWidth, null)
        if (count <= 0) break
        lines.add(text.substring(start, start + count))
        start += count
    }
    return lines
}