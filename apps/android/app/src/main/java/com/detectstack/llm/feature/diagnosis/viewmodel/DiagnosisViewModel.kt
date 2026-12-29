package com.detectstack.llm.feature.diagnosis.viewmodel

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.detectstack.llm.core.data.model.DiagnosisMode
import com.detectstack.llm.core.data.model.DiagnosisResult
import com.detectstack.llm.core.data.model.ModelMapping
import com.detectstack.llm.core.data.model.SSEEvent
import com.detectstack.llm.core.data.repository.DetectionRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

data class DiagnosisModule(val index: Int, val name: String, val content: String, val isComplete: Boolean = false)

data class DiagnosisUiState(
    val diagnosisResult: DiagnosisResult? = null,
    val modules: List<DiagnosisModule> = emptyList(),
    val mode: DiagnosisMode = DiagnosisMode.QUICK,
    val isLoading: Boolean = false,
    val thinking: String = "",
    val rawAdvice: String = "",
    val errorMessage: String? = null,
    val isTtsPlaying: Boolean = false,
    val ttsCurrentModule: Int = -1,
    val batchResults: List<DiagnosisResult> = emptyList(),
    val batchProgress: Float = 0f
)

class DiagnosisViewModel(
    private val repository: DetectionRepository = DetectionRepository.getInstance()
) : ViewModel() {
    private val _uiState = MutableStateFlow(DiagnosisUiState())
    val uiState: StateFlow<DiagnosisUiState> = _uiState.asStateFlow()

    fun diagnose(context: Context, imageUri: Uri, mode: DiagnosisMode = DiagnosisMode.QUICK) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, mode = mode, thinking = "", rawAdvice = "", modules = emptyList(), errorMessage = null) }
            try {
                val imageFile = uriToFile(context, imageUri)
                if (imageFile == null) { _uiState.update { it.copy(isLoading = false, errorMessage = "无法读取图片") }; return@launch }
                val flowResult = repository.diagnoseStream(imageFile = imageFile, confidence = 0.9f, mode = mode)
                if (flowResult.isFailure) { _uiState.update { it.copy(isLoading = false, errorMessage = "诊断请求失败: ${flowResult.exceptionOrNull()?.message}") }; return@launch }
                var thinkingText = ""
                var adviceText = ""
                flowResult.getOrNull()?.collect { event ->
                    when (event) {
                        is SSEEvent.Thinking -> { thinkingText = event.content; _uiState.update { it.copy(thinking = thinkingText) } }
                        is SSEEvent.AdviceChunk -> { adviceText += event.content; _uiState.update { it.copy(rawAdvice = adviceText, modules = parseAdviceModules(adviceText)) } }
                        is SSEEvent.AdviceDone -> { adviceText = event.content.ifEmpty { adviceText }; _uiState.update { it.copy(rawAdvice = adviceText, modules = parseAdviceModules(adviceText), thinking = thinkingText, isLoading = false) } }
                        is SSEEvent.Done -> { _uiState.update { it.copy(isLoading = false) } }
                        is SSEEvent.Error -> { _uiState.update { it.copy(isLoading = false, errorMessage = event.message) } }
                        else -> {}
                    }
                }
            } catch (e: Exception) { _uiState.update { it.copy(isLoading = false, errorMessage = "诊断失败: ${e.message}") } }
        }
    }

    fun setMode(mode: DiagnosisMode) { _uiState.update { it.copy(mode = mode) } }
    fun clearResults() { _uiState.update { DiagnosisUiState(mode = _uiState.value.mode) } }
    fun clearError() { _uiState.update { it.copy(errorMessage = null) } }
    fun stopTts() { _uiState.update { it.copy(isTtsPlaying = false, ttsCurrentModule = -1) } }

    private fun parseAdviceModules(adviceText: String): List<DiagnosisModule> {
        if (adviceText.isBlank()) return emptyList()
        val moduleNames = ModelMapping.MODULE_NAMES
        val result = mutableListOf<DiagnosisModule>()
        val pattern = Regex("""\d+\.\s*(病害描述|发病原因|不治疗后果|救治措施|预防管理|易混淆病害区分|安全注意事项)[：:]?\s*""")
        val parts = pattern.split(adviceText)
        if (parts.size > 1) {
            for (i in 1 until parts.size step 2) {
                val nameIdx = (i - 1) / 2
                val content = (parts.getOrElse(i + 1) { "" }).trim()
                if (nameIdx < moduleNames.size) {
                    result.add(DiagnosisModule(index = nameIdx, name = moduleNames[nameIdx], content = content.ifBlank { "暂无数据" }, isComplete = true))
                }
            }
        }
        if (result.isEmpty()) {
            val fallbackPattern = Regex("""\d+\.\s+""")
            val sections = adviceText.split(fallbackPattern).filter { it.isNotBlank() }
            for ((i, section) in sections.withIndex()) {
                if (i < moduleNames.size) {
                    result.add(DiagnosisModule(index = i, name = moduleNames[i], content = section.trim(), isComplete = true))
                }
            }
        }
        while (result.size < moduleNames.size) {
            result.add(DiagnosisModule(index = result.size, name = moduleNames[result.size], content = "暂无数据", isComplete = false))
        }
        return result.take(7)
    }

    private fun uriToFile(context: Context, uri: Uri): File? {
        return try {
            val inputStream = context.contentResolver.openInputStream(uri) ?: return null
            val file = File(context.cacheDir, "diag_${System.currentTimeMillis()}.jpg")
            java.io.FileOutputStream(file).use { out -> inputStream.copyTo(out) }
            inputStream.close()
            file
        } catch (_: Exception) { null }
    }
}
