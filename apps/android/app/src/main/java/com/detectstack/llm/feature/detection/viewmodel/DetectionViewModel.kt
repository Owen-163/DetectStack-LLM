package com.detectstack.llm.feature.detection.viewmodel

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.detectstack.llm.core.data.model.Detection
import com.detectstack.llm.core.data.model.DetectionResponse
import com.detectstack.llm.core.data.model.DiagnosisMode
import com.detectstack.llm.core.data.model.DiagnosisResult
import com.detectstack.llm.core.data.model.SSEEvent
import com.detectstack.llm.core.data.repository.DetectionRepository
import com.detectstack.llm.core.detection.DetectionDrawer
import com.detectstack.llm.core.detection.YOLODetector
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

/** 检测/诊断 UI 状态 */
data class DetectionUiState(
    val originalBitmap: Bitmap? = null,
    val annotatedBitmap: Bitmap? = null,
    val detections: List<Detection> = emptyList(),
    val thinking: String = "",
    val advice: String = "",
    val inferenceTimeMs: Float = 0f,
    val isDetecting: Boolean = false,
    val isGeneratingAdvice: Boolean = false,
    val diagnosisMode: DiagnosisMode = DiagnosisMode.QUICK,
    val confidenceThreshold: Float = 0.9f,
    val errorMessage: String? = null,
    val useLocalDetection: Boolean = true,
    val isDiagnosisComplete: Boolean = false
)

class DetectionViewModel(
    private val repository: DetectionRepository = DetectionRepository.getInstance(),
    private val yoloDetector: YOLODetector = YOLODetector()
) : ViewModel() {
    private val _uiState = MutableStateFlow(DetectionUiState())
    val uiState: StateFlow<DetectionUiState> = _uiState.asStateFlow()

    fun loadModel(context: Context) {
        viewModelScope.launch {
            val result = yoloDetector.loadModel(context)
            if (result.isFailure) {
                _uiState.update {
                    it.copy(
                        errorMessage = "本地模型加载失败: ${result.exceptionOrNull()?.message}",
                        useLocalDetection = false
                    )
                }
            }
        }
    }

    fun processImage(context: Context, imageUri: Uri) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(isDetecting = true, errorMessage = null, isDiagnosisComplete = false, thinking = "", advice = "")
            }
            try {
                val bitmap = loadBitmapFromUri(context, imageUri)
                if (bitmap == null) {
                    _uiState.update { it.copy(isDetecting = false, errorMessage = "无法读取图片") }
                    return@launch
                }
                _uiState.update { it.copy(originalBitmap = bitmap) }
                if (_uiState.value.useLocalDetection) {
                    detectLocal(bitmap)
                } else {
                    detectRemote(context, imageUri)
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(isDetecting = false, errorMessage = "检测失败: ${e.message}") }
            }
        }
    }

    fun processImageWithDiagnosis(context: Context, imageUri: Uri) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(isDetecting = true, isGeneratingAdvice = true, errorMessage = null, thinking = "", advice = "", isDiagnosisComplete = false)
            }
            try {
                val imageFile = uriToFile(context, imageUri)
                if (imageFile == null) {
                    _uiState.update { it.copy(isDetecting = false, isGeneratingAdvice = false, errorMessage = "无法读取图片") }
                    return@launch
                }
                val bitmap = loadBitmapFromUri(context, imageUri)
                if (bitmap != null) {
                    _uiState.update { it.copy(originalBitmap = bitmap) }
                }
                val flowResult = repository.diagnoseStream(
                    imageFile = imageFile,
                    confidence = _uiState.value.confidenceThreshold,
                    mode = _uiState.value.diagnosisMode
                )
                if (flowResult.isFailure) {
                    _uiState.update { it.copy(isDetecting = false, isGeneratingAdvice = false, errorMessage = "诊断请求失败: ${flowResult.exceptionOrNull()?.message}") }
                    return@launch
                }
                flowResult.getOrNull()?.collect { event ->
                    when (event) {
                        is SSEEvent.DetectionEvent -> {
                            val annotated = bitmap?.let { bmp -> DetectionDrawer.draw(bmp, event.detections) }
                            _uiState.update { it.copy(detections = event.detections, annotatedBitmap = annotated ?: it.annotatedBitmap, inferenceTimeMs = event.timeMs, isDetecting = false) }
                        }
                        is SSEEvent.Thinking -> { _uiState.update { it.copy(thinking = event.content) } }
                        is SSEEvent.AdviceChunk -> { _uiState.update { it.copy(advice = it.advice + event.content) } }
                        is SSEEvent.AdviceDone -> { _uiState.update { it.copy(advice = event.content.ifEmpty { it.advice }, isGeneratingAdvice = false, isDiagnosisComplete = true) } }
                        is SSEEvent.Done -> { _uiState.update { it.copy(isDetecting = false, isGeneratingAdvice = false, isDiagnosisComplete = true) } }
                        is SSEEvent.Error -> { _uiState.update { it.copy(advice = "", thinking = "", isDetecting = false, isGeneratingAdvice = false, isDiagnosisComplete = false, errorMessage = event.message) } }
                        else -> {}
                    }
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(isDetecting = false, isGeneratingAdvice = false, errorMessage = "诊断失败: ${e.message}") }
            }
        }
    }

    fun setDiagnosisMode(mode: DiagnosisMode) { _uiState.update { it.copy(diagnosisMode = mode) } }
    fun setConfidenceThreshold(conf: Float) { _uiState.update { it.copy(confidenceThreshold = conf.coerceIn(0.1f, 1.0f)) } }
    fun toggleDetectionMode() { _uiState.update { it.copy(useLocalDetection = !it.useLocalDetection) } }
    fun clearResults() { _uiState.update { DetectionUiState(useLocalDetection = it.useLocalDetection, confidenceThreshold = it.confidenceThreshold, diagnosisMode = it.diagnosisMode) } }
    fun clearError() { _uiState.update { it.copy(errorMessage = null) } }

    private suspend fun detectLocal(bitmap: Bitmap) {
        val result = yoloDetector.detect(bitmap = bitmap, conf = _uiState.value.confidenceThreshold, iou = 0.45f)
        result.fold(
            onSuccess = { (detections, timeMs) ->
                val annotated = DetectionDrawer.draw(bitmap, detections)
                _uiState.update { it.copy(detections = detections, annotatedBitmap = annotated, inferenceTimeMs = timeMs, isDetecting = false) }
            },
            onFailure = { e ->
                _uiState.update { it.copy(isDetecting = false, errorMessage = "本地检测失败: ${e.message}", useLocalDetection = false) }
            }
        )
    }

    private suspend fun detectRemote(context: Context, imageUri: Uri) {
        val imageFile = uriToFile(context, imageUri) ?: return
        val result = repository.detectOnly(imageFile = imageFile, confidence = _uiState.value.confidenceThreshold)
        result.fold(
            onSuccess = { response -> _uiState.update { it.copy(detections = response.detections, inferenceTimeMs = response.timeMs, isDetecting = false) } },
            onFailure = { e -> _uiState.update { it.copy(isDetecting = false, errorMessage = "远程检测失败: ${e.message}") } }
        )
    }

    private fun loadBitmapFromUri(context: Context, uri: Uri): Bitmap? {
        return try { context.contentResolver.openInputStream(uri)?.use { stream -> BitmapFactory.decodeStream(stream) } } catch (_: Exception) { null }
    }

    private fun uriToFile(context: Context, uri: Uri): File? {
        return try {
            val bitmap = loadBitmapFromUri(context, uri) ?: return null
            val file = File(context.cacheDir, "temp_${System.currentTimeMillis()}.jpg")
            java.io.FileOutputStream(file).use { out -> bitmap.compress(Bitmap.CompressFormat.JPEG, 90, out) }
            file
        } catch (_: Exception) { null }
    }

    override fun onCleared() { super.onCleared(); yoloDetector.release() }
}

private object ModelMapping { const val DEFAULT_IOU = 0.45f }
