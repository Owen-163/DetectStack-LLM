package com.detectstack.llm.feature.profile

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Eco
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import com.detectstack.llm.core.data.model.DetectorSettings
import com.detectstack.llm.core.detection.YOLODetector
import com.detectstack.llm.core.data.remote.NetworkModule
import com.detectstack.llm.core.data.repository.DiagnosisHistory
import kotlinx.coroutines.launch
import com.detectstack.llm.core.ui.components.TopHero
import com.detectstack.llm.core.ui.theme.Primary500

private data class MenuItem(
    val title: String, val subtitle: String, val icon: ImageVector,
    val gradientColors: List<Color>
)

@Composable
fun ProfileScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var showTutorial by remember { mutableStateOf(false) }
    var showHistory by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var showNotification by remember { mutableStateOf(false) }
    var showAbout by remember { mutableStateOf(false) }
    var showAiModelDialog by remember { mutableStateOf(false) }
    var showDetectionModelDialog by remember { mutableStateOf(false) }
    var showCropSelectionDialog by remember { mutableStateOf(false) }

    // 加载保存的模型选择
    var selectedAiModel by remember { mutableStateOf(loadAiModel(context)) }
    var selectedDetectionModel by remember { mutableStateOf(DetectorSettings.get(context)) }
    var selectedCrop by remember { mutableStateOf(loadSelectedCrop(context)) }

    val totalCount = remember { DiagnosisHistory.getTotalCount(context) }
    val healthyCount = remember { DiagnosisHistory.getHealthyCount(context) }

    val menuItems = listOf(
        MenuItem("新手教程", "了解应用功能和使用方法", Icons.Default.School, listOf(Color(0xFF10B981), Color(0xFF059669))),
        MenuItem("诊断历史", "查看过去的检测记录", Icons.Default.History, listOf(Color(0xFF3B82F6), Color(0xFF2563EB))),
        MenuItem("通知设置", "开启检测提醒", Icons.Default.Notifications, listOf(Color(0xFFF59E0B), Color(0xFFD97706))),
        MenuItem("选择AI模型", "当前：$selectedAiModel", Icons.Default.SmartToy, listOf(Color(0xFF8B5CF6), Color(0xFF7C3AED))),
        MenuItem("选择检测模型", "当前：$selectedDetectionModel", Icons.Default.Memory, listOf(Color(0xFF3B82F6), Color(0xFF2563EB))),
        MenuItem("选择检测作物", "当前：$selectedCrop", Icons.Default.Eco, listOf(Color(0xFF10B981), Color(0xFF059669))),
        MenuItem("设置", "检测参数、AI 模型配置", Icons.Default.Settings, listOf(Color(0xFF6366F1), Color(0xFF4F46E5))),
        MenuItem("关于", "版本与框架说明", Icons.Default.Info, listOf(Color(0xFF6B7280), Color(0xFF4B5563)))
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFFF5F7FA))
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp).padding(top = 56.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Spacer(modifier = Modifier.height(8.dp))
            }

            // 用户卡片
            item {
                Box(modifier = Modifier.fillMaxWidth().shadow(8.dp, RoundedCornerShape(16.dp))
                    .clip(RoundedCornerShape(16.dp))
                    .background(Brush.linearGradient(listOf(Color(0xFF10B981), Color(0xFF059669))))
                    .padding(24.dp), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(modifier = Modifier.size(90.dp).shadow(12.dp, CircleShape).clip(CircleShape)
                        .background(Brush.linearGradient(listOf(Color.White.copy(alpha = 0.25f), Color.White.copy(alpha = 0.1f))))
                        .padding(3.dp).clip(CircleShape)
                        .background(Brush.linearGradient(listOf(Color(0xFF10B981), Color(0xFF047857)))),
                        contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.Person, null, Modifier.size(42.dp), tint = Color.White)
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                    Text("用户", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text("AI 协同检测 · 科学守护黄瓜", fontSize = 13.sp, color = Color.White.copy(alpha = 0.7f))
                    Spacer(modifier = Modifier.height(14.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        ProfileStat("检测", "$totalCount", "次")
                        Box(modifier = Modifier.width(1.dp).height(32.dp).background(Color.White.copy(alpha = 0.2f)))
                        ProfileStat("诊断", "$totalCount", "次")
                        Box(modifier = Modifier.width(1.dp).height(32.dp).background(Color.White.copy(alpha = 0.2f)))
                        ProfileStat("健康", "$healthyCount", "片")
                    }
                }
            }
        }

            // 菜单（钉钉风格卡片）
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                ) {
                    Column {
                        menuItems.forEachIndexed { index, item ->
                            if (index > 0) {
                                Box(modifier = Modifier.fillMaxWidth().height(0.5.dp).background(Color(0xFFF0F0F0)))
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        when (index) { 0 -> showTutorial = true; 1 -> showHistory = true; 2 -> showNotification = true; 3 -> showAiModelDialog = true; 4 -> showDetectionModelDialog = true; 5 -> showCropSelectionDialog = true; 6 -> showSettings = true; 7 -> showAbout = true }
                                    }
                                    .padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(modifier = Modifier.size(40.dp).clip(RoundedCornerShape(10.dp))
                                    .background(item.gradientColors[0].copy(alpha = 0.12f)),
                                    contentAlignment = Alignment.Center) {
                                    Icon(item.icon, null, Modifier.size(20.dp), tint = item.gradientColors[0])
                                }
                                Spacer(modifier = Modifier.width(14.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(item.title, fontWeight = FontWeight.Medium, fontSize = 15.sp, color = Color(0xFF333333))
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(item.subtitle, fontSize = 12.sp, color = Color(0xFF999999))
                                }
                                Icon(Icons.Default.ArrowForward, null, Modifier.size(16.dp), tint = Color(0xFFCCCCCC))
                            }
                        }
                    }
                }
            }
        }
    }

    // === 新手教程弹窗 ===
    if (showTutorial) {
        TutorialDialog(onDismiss = { showTutorial = false })
    }

    // === 诊断历史弹窗 ===
    if (showHistory) {
        HistoryDialog(onDismiss = { showHistory = false })
    }

    // === 通知设置弹窗 ===
    if (showNotification) {
        NotificationDialog(onDismiss = { showNotification = false })
    }

    // === 选择AI模型弹窗 ===
    if (showAiModelDialog) {
        AiModelDialog(
            currentModel = selectedAiModel,
            onConfirm = { model ->
                selectedAiModel = model
                saveAiModel(context, model)
                showAiModelDialog = false
            },
            onDismiss = { showAiModelDialog = false }
        )
    }

    // === 选择检测模型弹窗 ===
    if (showDetectionModelDialog) {
        DetectionModelDialog(
            currentModel = selectedDetectionModel,
            onConfirm = { model ->
                selectedDetectionModel = model
                DetectorSettings.set(context, model)
                showDetectionModelDialog = false
            },
            onDismiss = { showDetectionModelDialog = false }
        )
    }

    // === 选择检测作物弹窗 ===
    if (showCropSelectionDialog) {
        CropSelectionDialog(
            currentCrop = selectedCrop,
            onConfirm = { crop ->
                selectedCrop = crop
                saveSelectedCrop(context, crop)
                showCropSelectionDialog = false
            },
            onDismiss = { showCropSelectionDialog = false }
        )
    }

    // === 设置弹窗 ===
    if (showSettings) {
        SettingsDialog(onDismiss = { showSettings = false })
    }

    // === 关于弹窗 ===
    if (showAbout) {
        AboutDialog(onDismiss = { showAbout = false })
    }
}

@Composable
private fun TutorialDialog(onDismiss: () -> Unit) {
    AlertDialog(onDismissRequest = onDismiss, title = { Text("新手教程", fontWeight = FontWeight.Bold) }, text = {
        Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            TutorialStep("1", "选择图片", "从相册选择或拍照上传黄瓜叶片照片，确保叶片清晰完整")
            TutorialStep("2", "选择模型", "支持通过局域网电脑服务端配置任意 OpenAI 兼容 API、vLLM 或 Ollama 模型，支持快速/仔细两种模式")
            TutorialStep("3", "开始诊断", "点击诊断按钮，YOLO 模型几毫秒出检测结果，AI 大模型实时输出思考过程和防治建议")
            TutorialStep("4", "朗读结果", "点击诊断建议旁的喇叭图标，可朗读单个模块或全部建议")
            TutorialStep("5", "查看统计", "统计页面展示病害分布、趋势图等数据，每次诊断自动记录")
        }
    }, confirmButton = { TextButton(onClick = onDismiss) { Text("知道了") } })
}

@Composable
private fun HistoryDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val records = remember { DiagnosisHistory.getAllRecords(context).take(20) }

    AlertDialog(onDismissRequest = onDismiss, title = { Text("诊断历史", fontWeight = FontWeight.Bold) }, text = {
        if (records.isEmpty()) {
            Text("暂无诊断记录", fontSize = 13.sp, color = Color(0xFF9CA3AF))
        } else {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                records.forEach { record ->
                    val timeStr = java.text.SimpleDateFormat("MM/dd HH:mm", java.util.Locale.getDefault()).format(java.util.Date(record.timestamp))
                    val color = if (record.isHealthy) Color(0xFF10B981) else Color(0xFFEF4444)
                    Row(modifier = Modifier.fillMaxWidth().border(1.dp, Color(0xFFE5E7EB), RoundedCornerShape(10.dp)).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(color))
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(record.diseaseName, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF1F2937))
                            Text(timeStr, fontSize = 11.sp, color = Color(0xFF9CA3AF))
                        }
                        Text("${(record.confidence * 100).toInt()}%", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = color)
                    }
                }
            }
        }
    }, confirmButton = { TextButton(onClick = onDismiss) { Text("关闭") } })
}

@Composable
private fun SettingsDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val detector = remember { YOLODetector() }
    var serverUrl by remember { mutableStateOf(NetworkModule.getBaseUrl().trimEnd('/')) }
    var modelInfo by remember { mutableStateOf(detector.getModelInfo(context)) }
    var statusMsg by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }

    val modelPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                busy = true
                statusMsg = "正在校验并导入 ONNX 模型..."
                val name = try {
                    context.contentResolver.query(uri, null, null, null, null)?.use { c ->
                        val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0 && c.moveToFirst()) c.getString(idx) else null
                    }
                } catch (_: Exception) { null }
                detector.importModel(context, uri, name).fold(
                    onSuccess = { info ->
                        modelInfo = info
                        statusMsg = "已导入：${info.fileName}。请导入配套标签，否则显示类别编号。"
                    },
                    onFailure = { e -> statusMsg = e.message ?: "导入失败" }
                )
                busy = false
            }
        }
    }

    val labelsPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                busy = true
                detector.importLabels(context, uri).fold(
                    onSuccess = { count ->
                        modelInfo = detector.getModelInfo(context)
                        statusMsg = "已导入 $count 个类别标签"
                    },
                    onFailure = { e -> statusMsg = e.message ?: "标签导入失败" }
                )
                busy = false
            }
        }
    }

    AlertDialog(onDismissRequest = onDismiss, title = { Text("设置", fontWeight = FontWeight.Bold) }, text = {
        Column(
            modifier = Modifier.verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Column {
                Text("局域网后端地址（电脑服务端）", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF1F2937))
                Spacer(modifier = Modifier.height(4.dp))
                Text("默认留空不自动连接/不自动扫描，请手动输入电脑局域网地址", fontSize = 11.sp, color = Color(0xFF6B7280))
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedTextField(
                    value = serverUrl,
                    onValueChange = { serverUrl = it },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("例如 http://192.168.1.100:7860", fontSize = 12.sp) }
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("本地检测模型接口（ONNX Runtime）", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF1F2937))
                val infoText = if (modelInfo.source == "none") {
                    "当前未加载本地模型（不包含私有权重）"
                } else {
                    "当前模型：${modelInfo.fileName}（${modelInfo.sizeBytes / 1024} KB · ${modelInfo.labelCount} 个标签）"
                }
                Text(infoText, fontSize = 11.sp, color = Color(0xFF6B7280))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        enabled = !busy,
                        onClick = { modelPicker.launch(arrayOf("*/*")) },
                        shape = RoundedCornerShape(8.dp)
                    ) { Text("导入 .onnx", fontSize = 12.sp) }
                    OutlinedButton(
                        enabled = !busy,
                        onClick = { labelsPicker.launch(arrayOf("text/*")) },
                        shape = RoundedCornerShape(8.dp)
                    ) { Text("导入标签", fontSize = 12.sp) }
                }
                if (modelInfo.source == "imported") {
                    TextButton(
                        enabled = !busy,
                        onClick = {
                            detector.clearImportedModel(context)
                            modelInfo = detector.getModelInfo(context)
                            statusMsg = "已清除导入的本地模型"
                        }
                    ) { Text("清除已导入模型", fontSize = 12.sp, color = Color(0xFFEF4444)) }
                }
                if (statusMsg.isNotEmpty()) {
                    Text(statusMsg, fontSize = 11.sp, color = Primary500)
                }
            }
            Column {
                Text("语音朗读", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF1F2937))
                Text("使用设备本地离线 TTS 引擎", fontSize = 12.sp, color = Color(0xFF6B7280))
            }
        }
    }, confirmButton = {
        TextButton(onClick = {
            try {
                NetworkModule.setBaseUrl(context, serverUrl)
            } catch (e: IllegalArgumentException) {
                Toast.makeText(context, e.message, Toast.LENGTH_LONG).show()
                return@TextButton
            }
            Toast.makeText(context, if (serverUrl.isBlank()) "已清空后端地址" else "已保存后端地址", Toast.LENGTH_SHORT).show()
            onDismiss()
        }) { Text("保存并关闭") }
    }, dismissButton = {
        TextButton(onClick = onDismiss) { Text("取消") }
    })
}

@Composable
private fun NotificationDialog(onDismiss: () -> Unit) {
    var enabled by remember { mutableStateOf(true) }
    var sound by remember { mutableStateOf(true) }
    var vibration by remember { mutableStateOf(true) }

    AlertDialog(onDismissRequest = onDismiss, title = { Text("通知设置", fontWeight = FontWeight.Bold) }, text = {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column { Text("检测完成提醒", fontSize = 13.sp, fontWeight = FontWeight.SemiBold); Text("诊断完成后弹出通知", fontSize = 11.sp, color = Color(0xFF9CA3AF)) }
                SwitchCompat(checked = enabled, onCheckedChange = { enabled = it })
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column { Text("提示音", fontSize = 13.sp, fontWeight = FontWeight.SemiBold); Text("通知时播放提示音", fontSize = 11.sp, color = Color(0xFF9CA3AF)) }
                SwitchCompat(checked = sound, onCheckedChange = { sound = it })
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column { Text("震动提醒", fontSize = 13.sp, fontWeight = FontWeight.SemiBold); Text("通知时手机震动", fontSize = 11.sp, color = Color(0xFF9CA3AF)) }
                SwitchCompat(checked = vibration, onCheckedChange = { vibration = it })
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text("风险预警", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color(0xFFEF4444))
            Text("检测置信度只表示模型匹配程度，不代表病害严重程度。请结合实际情况复核。", fontSize = 12.sp, color = Color(0xFF6B7280), lineHeight = 18.sp)
        }
    }, confirmButton = { TextButton(onClick = onDismiss) { Text("确定") } })
}

@Composable
private fun SwitchCompat(checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Box(modifier = Modifier.size(48.dp, 26.dp).clip(RoundedCornerShape(13.dp))
        .background(if (checked) Primary500 else Color(0xFFD1D5DB))
        .clickable { onCheckedChange(!checked) }
        .padding(2.dp)) {
        Box(modifier = Modifier.size(22.dp).clip(CircleShape).background(Color.White)
            .graphicsLayer { translationX = if (checked) 22.dp.toPx() else 0f })
    }
}

@Composable
private fun AboutDialog(onDismiss: () -> Unit) {
    AlertDialog(onDismissRequest = onDismiss, title = { Text("关于", fontWeight = FontWeight.Bold) }, text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("DetectStack-LLM", fontSize = 18.sp, fontWeight = FontWeight.Black, color = Primary500)
            Text("目标检测与大模型协同分析框架", fontSize = 13.sp, color = Color(0xFF6B7280))
            Spacer(modifier = Modifier.height(8.dp))
            Text("版本：v1.0.0", fontSize = 12.sp, color = Color(0xFF9CA3AF))
            Text("技术栈：Kotlin + Jetpack Compose + ONNX Runtime", fontSize = 12.sp, color = Color(0xFF9CA3AF))
            Text("项目署名：MDM · LXY · ZJH", fontSize = 12.sp, color = Color(0xFF9CA3AF))
        }
    }, confirmButton = { TextButton(onClick = onDismiss) { Text("确定") } })
}

@Composable
private fun AiModelDialog(currentModel: String, onConfirm: (String) -> Unit, onDismiss: () -> Unit) {
    val models = listOf("后端配置 LLM", "OpenAI 兼容接口", "本地 Ollama / vLLM", "模拟演示 (Mock)")
    var selected by remember { mutableStateOf(currentModel) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("选择AI模型", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("选择用于诊断分析的AI大模型", fontSize = 12.sp, color = Color(0xFF6B7280))
                Spacer(modifier = Modifier.height(8.dp))
                models.forEach { model ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { selected = model }
                            .padding(vertical = 8.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = selected == model,
                            onClick = { selected = model },
                            colors = RadioButtonDefaults.colors(selectedColor = Color(0xFF8B5CF6))
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(model, fontSize = 14.sp, color = Color(0xFF333333))
                                if (model == "后端配置 LLM") {
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("默认", fontSize = 11.sp, color = Color(0xFF8B5CF6),
                                        modifier = Modifier
                                            .border(1.dp, Color(0xFF8B5CF6), RoundedCornerShape(4.dp))
                                            .padding(horizontal = 6.dp, vertical = 2.dp))
                                }
                            }
                            if (model == "后端配置 LLM") {
                                Text("由电脑局域网后端 .env 配置决定，不内置任何密钥", fontSize = 10.sp, color = Color(0xFF6B7280))
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(selected) }) { Text("确定", color = Color(0xFF8B5CF6)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )
}

@Composable
private fun DetectionModelDialog(currentModel: String, onConfirm: (String) -> Unit, onDismiss: () -> Unit) {
    val models = listOf(
        Pair("联网模型", "使用云端YOLOv8模型，精度高，需要网络"),
        Pair("本地模型", "使用手机端轻量模型，无需网络，速度更快")
    )
    var selected by remember { mutableStateOf(currentModel) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("选择检测模型", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("选择病害检测使用的模型类型", fontSize = 12.sp, color = Color(0xFF6B7280))
                Spacer(modifier = Modifier.height(8.dp))
                models.forEach { (name, desc) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { selected = name }
                            .padding(vertical = 8.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        RadioButton(
                            selected = selected == name,
                            onClick = { selected = name },
                            colors = RadioButtonDefaults.colors(selectedColor = Color(0xFF3B82F6)),
                            modifier = Modifier.padding(top = 2.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(name, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = Color(0xFF333333))
                            Text(desc, fontSize = 12.sp, color = Color(0xFF9CA3AF), lineHeight = 17.sp)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(selected) }) { Text("确定", color = Color(0xFF3B82F6)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )
}

@Composable
private fun CropSelectionDialog(currentCrop: String, onConfirm: (String) -> Unit, onDismiss: () -> Unit) {
    val crops = listOf("黄瓜", "番茄", "辣椒", "茄子", "白菜", "苹果", "葡萄", "草莓")
    var selected by remember { mutableStateOf(currentCrop) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("选择检测作物", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("选择默认检测的作物类型", fontSize = 12.sp, color = Color(0xFF6B7280))
                Spacer(modifier = Modifier.height(8.dp))
                crops.forEach { crop ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { selected = crop }
                            .padding(vertical = 8.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = selected == crop,
                            onClick = { selected = crop },
                            colors = RadioButtonDefaults.colors(selectedColor = Color(0xFF10B981))
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(crop, fontSize = 14.sp, color = Color(0xFF333333))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(selected) }) { Text("确定", color = Color(0xFF10B981)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )
}

// === SharedPreferences 读写 ===

private const val PREF_NAME = "profile_settings"

private fun loadAiModel(context: Context): String {
    return (context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        .getString("ai_model", "后端配置 LLM") ?: "后端配置 LLM").let { if (it == "后端配置 LLM") "后端配置 LLM" else it }
}

private fun saveAiModel(context: Context, model: String) {
    context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        .edit().putString("ai_model", model).apply()
}

private fun loadSelectedCrop(context: Context): String {
    return context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        .getString("selected_crop", "黄瓜") ?: "黄瓜"
}

private fun saveSelectedCrop(context: Context, crop: String) {
    context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        .edit().putString("selected_crop", crop).apply()
}

@Composable
private fun TutorialStep(number: String, title: String, desc: String) {
    Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(modifier = Modifier.size(24.dp).clip(RoundedCornerShape(8.dp)).background(Primary500), contentAlignment = Alignment.Center) {
            Text(number, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White)
        }
        Column {
            Text(title, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color(0xFF1F2937))
            Text(desc, fontSize = 12.sp, color = Color(0xFF6B7280), lineHeight = 18.sp)
        }
    }
}

@Composable
private fun ProfileStat(label: String, value: String, unit: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(value, fontSize = 20.sp, fontWeight = FontWeight.Black, color = Color.White)
            Text(unit, fontSize = 11.sp, color = Color.White.copy(alpha = 0.6f), modifier = Modifier.padding(bottom = 2.dp, start = 2.dp))
        }
        Text(label, fontSize = 11.sp, color = Color.White.copy(alpha = 0.6f))
    }
}
