package com.detectstack.llm.core.data.model

import com.google.gson.annotations.SerializedName

/**
 * /api/detect 接口返回值
 *
 * 原始 Python 代码 (app.py detect_only):
 *   { "detections": [...], "time_ms": float, "width": int, "height": int }
 */
data class DetectionResponse(
    @SerializedName("detections") val detections: List<Detection> = emptyList(),
    @SerializedName("time_ms") val timeMs: Float = 0f,
    @SerializedName("width") val width: Int = 0,
    @SerializedName("height") val height: Int = 0,
    @SerializedName("error") val error: String? = null
)
