package com.detectstack.llm.core.data.model

import com.google.gson.annotations.SerializedName

/**
 * 视频诊断分析结果
 *
 * 对应原始 Python 代码 (app.py video_detect) 中生成的 video_analysis 文本和 keyframes 数据
 */
data class VideoAnalysis(
    /** 视频基本信息 */
    @SerializedName("fps") val fps: Float = 0f,
    @SerializedName("total_frames") val totalFrames: Int = 0,
    @SerializedName("width") val width: Int = 0,
    @SerializedName("height") val height: Int = 0,
    @SerializedName("duration") val duration: Float = 0f,

    /** 检测统计 { class_name: count } */
    @SerializedName("stats") val stats: Map<String, Int> = emptyMap(),

    /** 关键帧 { class_name: KeyFrame } */
    @SerializedName("keyframes") val keyframes: Map<String, KeyFrame> = emptyMap(),

    /** 综合分析文本 */
    @SerializedName("video_analysis") val analysisText: String = "",

    /** AI 建议（思考过程 + 最终建议） */
    @SerializedName("thinking") val thinking: String = "",
    @SerializedName("advice") val advice: String = "",

    @SerializedName("total_processed") val totalProcessed: Int = 0,

    @SerializedName("error") val error: String? = null
) {
    data class KeyFrame(
        @SerializedName("timestamp") val timestamp: Float = 0f,
        @SerializedName("confidence") val confidence: Float = 0f,
        @SerializedName("image") val imageBase64: String = ""
    )

    /** 健康率百分比 */
    val healthRate: Float?
        get() {
            val total = stats.values.sum()
            if (total == 0 || stats.keys.any { it !in ModelMapping.CLASS_CN }) return null
            val healthCount = stats["Healthy"] ?: 0
            return (healthCount.toFloat() / total) * 100f
        }

    /** 非健康病害统计 */
    val diseaseStats: Map<String, Int>
        get() = stats.filter { it.key in ModelMapping.CLASS_CN && it.key != "Healthy" }
}
