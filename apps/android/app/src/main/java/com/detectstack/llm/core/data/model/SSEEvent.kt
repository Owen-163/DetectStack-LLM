package com.detectstack.llm.core.data.model

import com.google.gson.annotations.SerializedName

/**
 * SSE (Server-Sent Events) 流式事件模型
 */
sealed class SSEEvent {

    /** 检测结果事件 */
    data class DetectionEvent(
        @SerializedName("filename") val filename: String = "",
        @SerializedName("original_image") val originalImageBase64: String = "",
        @SerializedName("image") val annotatedImageBase64: String = "",
        @SerializedName("detections") val detections: List<Detection> = emptyList(),
        @SerializedName("time_ms") val timeMs: Float = 0f
    ) : SSEEvent()

    /** AI 思考过程事件 */
    data class Thinking(
        @SerializedName("content") val content: String,
        @SerializedName("done") val done: Boolean = false
    ) : SSEEvent()

    /** AI 建议增量事件 */
    data class AdviceChunk(
        @SerializedName("content") val content: String
    ) : SSEEvent()

    /** AI 建议完成事件 */
    data class AdviceDone(
        @SerializedName("content") val content: String
    ) : SSEEvent()

    /** 视频基本信息事件 */
    data class VideoInfo(
        val fps: Float = 0f,
        val totalFrames: Int = 0,
        val width: Int = 0,
        val height: Int = 0,
        val duration: Float = 0f
    ) : SSEEvent()

    /** 视频逐帧检测结果事件 */
    data class VideoFrame(
        val frameIdx: Int = 0,
        val timestamp: Float = 0f,
        val imageBase64: String = "",
        val detections: List<Detection> = emptyList(),
        val timeMs: Float = 0f,
        val progress: Int = 0,
        val stats: Map<String, Int> = emptyMap()
    ) : SSEEvent()

    /** 全部完成事件 */
    data object Done : SSEEvent()

    /** 错误事件 */
    data class Error(
        @SerializedName("content") val message: String,
        val code: String = ""
    ) : SSEEvent()

    data class Warning(val code: String, val message: String) : SSEEvent()

    /** 未知事件 */
    data class Unknown(
        val raw: String
    ) : SSEEvent()
}
