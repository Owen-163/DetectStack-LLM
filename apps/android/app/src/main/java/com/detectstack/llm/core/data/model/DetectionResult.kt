package com.detectstack.llm.core.data.model

import java.util.UUID

/**
 * 业务层检测结果封装，包装 API 层的 [Detection] 列表，
 * 提供疾病分布、置信度统计等业务方法。
 */
data class DetectionResult(
    val id: String = UUID.randomUUID().toString(),
    val imagePath: String,
    val apiDetections: List<Detection>,
    val timestamp: Long = System.currentTimeMillis(),
    val processingTimeMs: Long = 0L
) {
    val hasDetections: Boolean get() = apiDetections.isNotEmpty()

    val isHealthy: Boolean get() =
        apiDetections.isNotEmpty() && apiDetections.all { it.isHealthy }

    /** 置信度最高的非健康检测 */
    val primaryDetection: Detection? get() =
        apiDetections.filter { !it.isHealthy }
            .maxByOrNull { it.confidence }

    val averageConfidence: Float get() =
        if (apiDetections.isEmpty()) 0f
        else apiDetections.map { it.confidence }.average().toFloat()

    /** 获取指定疾病的检测列表 */
    fun getDetectionsByClassName(className: String): List<Detection> {
        return apiDetections.filter { it.className == className }
    }

    /** 按 className 分组统计 */
    fun getDiseaseDistribution(): Map<String, Int> {
        return apiDetections.groupBy { it.className }.mapValues { it.value.size }
    }
}
