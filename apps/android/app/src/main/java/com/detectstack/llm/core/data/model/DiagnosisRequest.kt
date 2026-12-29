package com.detectstack.llm.core.data.model

import okhttp3.MultipartBody
import okhttp3.RequestBody

/**
 * 诊断请求参数封装
 *
 * 用于构建 /api/diagnose 或 /api/diagnose-stream 的 multipart 请求体
 */
data class DiagnosisRequest(
    val imageBytes: ByteArray,
    val filename: String,
    val confidence: Float = 0.9f,
    val mode: DiagnosisMode = DiagnosisMode.QUICK
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is DiagnosisRequest) return false
        return imageBytes.contentEquals(other.imageBytes) &&
                filename == other.filename &&
                confidence == other.confidence &&
                mode == other.mode
    }

    override fun hashCode(): Int {
        var result = imageBytes.contentHashCode()
        result = 31 * result + filename.hashCode()
        result = 31 * result + confidence.hashCode()
        result = 31 * result + mode.hashCode()
        return result
    }
}
