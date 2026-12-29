package com.detectstack.llm.core.data.model

import com.google.gson.annotations.SerializedName

/** 视频 AI 诊断请求（对应后端 /api/video-advice） */
data class VideoAdviceRequest(
    @SerializedName("stats") val stats: Map<String, Int>,
    @SerializedName("video_analysis") val videoAnalysis: String = "",
    @SerializedName("mode") val mode: String = "quick",
    @SerializedName("filename") val filename: String = "",
    @SerializedName("class_confidences") val classConfidences: Map<String, Float> = emptyMap()
)

/** 视频 AI 诊断响应 */
data class VideoAdviceResponse(
    @SerializedName("advice") val advice: String = "",
    @SerializedName("error") val error: String? = null
)
