package com.detectstack.llm.core.data.model

import com.google.gson.annotations.SerializedName

/**
 * /api/batch-diagnose 接口返回值
 *
 * 原始 Python 代码 (app.py batch_diagnose):
 *   { "results": [ { filename, original_image, image, detections, time_ms, thinking, advice }, ... ] }
 */
data class BatchDiagnosisResponse(
    @SerializedName("results") val results: List<DiagnosisResult> = emptyList()
)
