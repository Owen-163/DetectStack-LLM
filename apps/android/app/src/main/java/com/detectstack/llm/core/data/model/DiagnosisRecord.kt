package com.detectstack.llm.core.data.model

data class DiagnosisRecord(
    val timestamp: Long = System.currentTimeMillis(),
    val diseaseName: String = "未知",
    val confidence: Float = 0f,
    val isHealthy: Boolean = false,
    val timeMs: Float = 0f,
    val modelName: String = ""
)
