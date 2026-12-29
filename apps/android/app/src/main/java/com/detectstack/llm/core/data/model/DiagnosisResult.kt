package com.detectstack.llm.core.data.model

import com.google.gson.annotations.SerializedName

/**
 * /api/diagnose 接口完整返回值
 *
 * 原始 Python 代码 (app.py _diagnose_single):
 *   { "filename", "original_image"(b64), "image"(b64), "detections", "time_ms",
 *     "thinking", "advice" }
 */
data class DiagnosisResult(
    @SerializedName("filename") val filename: String = "",
    @SerializedName("original_image") val originalImageBase64: String = "",
    @SerializedName("image") val annotatedImageBase64: String = "",
    @SerializedName("detections") val detections: List<Detection> = emptyList(),
    @SerializedName("time_ms") val timeMs: Float = 0f,
    @SerializedName("thinking") val thinking: String = "",
    @SerializedName("advice") val advice: String = "",
    @SerializedName("error") val error: String? = null
) {
    /** 是否所有检测结果都是健康 */
    val isAllHealthy: Boolean
        get() = detections.isNotEmpty() && detections.all { it.isHealthy }

    /** 获取非健康的病害列表 */
    val diseaseDetections: List<Detection>
        get() = detections.filter { it.isLeafLabel && !it.isHealthy }

    /** 病害名称摘要（中文） */
    val diseaseSummary: String
        get() {
            if (detections.isEmpty()) return "未检测到目标，状态未知"
            if (detections.any { !it.isLeafLabel }) return detections.joinToString("、") { it.displayName }
            val diseases = diseaseDetections
            if (diseases.isEmpty()) return "叶片健康，无病害"
            return diseases.joinToString("、") {
                "${it.displayName}（置信度 ${(it.confidence * 100).toInt()}%）"
            }
        }

    /** 高风险病害列表（置信度 >= 0.9 且非健康） */
    val highRiskDiseases: List<Detection>
        get() = detections.filter { it.isLeafLabel && it.confidence >= 0.9f && !it.isHealthy }

    /** 是否有高风险病害 */
    val hasHighRisk: Boolean get() = highRiskDiseases.isNotEmpty()
}
