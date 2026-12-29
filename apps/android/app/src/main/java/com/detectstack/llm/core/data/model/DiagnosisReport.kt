package com.detectstack.llm.core.data.model

import java.util.UUID

/**
 * 业务层诊断报告，由 ViewModel 在 AI 诊断完成后组装。
 */
data class DiagnosisReport(
    val id: String = UUID.randomUUID().toString(),
    val detectionResult: DetectionResult,
    val diseaseName: String,
    val severity: Severity,
    val analysis: String,
    val recommendations: List<TreatmentRecommendation>,
    val timestamp: Long = System.currentTimeMillis(),
    val isAiGenerated: Boolean = true
) {
    val treatmentCount: Int get() = recommendations.size

    fun getRecommendationsByPriority(): List<TreatmentRecommendation> {
        return recommendations.sortedBy { it.priority }
    }
}

enum class Severity(val displayName: String, val level: Int) {
    MILD("轻度", 1),
    MODERATE("中度", 2),
    SEVERE("重度", 3);

    companion object {
        fun fromLevel(level: Int): Severity? {
            return entries.find { it.level == level }
        }

        fun fromConfidence(confidence: Float): Severity {
            return when {
                confidence < 0.6f -> MILD
                confidence < 0.85f -> MODERATE
                else -> SEVERE
            }
        }
    }
}

data class TreatmentRecommendation(
    val title: String,
    val description: String,
    val priority: Int,
    val type: TreatmentType
)

enum class TreatmentType(val displayName: String) {
    CHEMICAL("化学防治"),
    BIOLOGICAL("生物防治"),
    CULTURAL("农业措施"),
    PREVENTION("预防措施")
}
