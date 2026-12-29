package com.detectstack.llm.core.data.repository

import com.detectstack.llm.core.data.model.DetectionResponse
import com.detectstack.llm.core.data.model.DiagnosisMode
import com.detectstack.llm.core.data.model.DiagnosisResult
import com.detectstack.llm.core.data.model.SSEEvent
import com.detectstack.llm.core.data.remote.ApiService
import com.detectstack.llm.core.data.remote.NetworkModule
import com.detectstack.llm.core.data.remote.SSEParser
import kotlinx.coroutines.flow.Flow
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File

/**
 * 检测与诊断数据仓库（手动单例，不用 Hilt）
 */
class DetectionRepository(
    // 测试可注入；生产环境传 null，每次动态获取（设置页改地址后立即生效）
    private val injectedApi: ApiService? = null
) {
    private val apiService: ApiService
        get() = injectedApi ?: NetworkModule.apiService

    companion object {
        private val IMAGE_JPEG = "image/jpeg".toMediaTypeOrNull()
        private val MULTIPART_FORM = "multipart/form-data".toMediaTypeOrNull()
        private val TEXT_PLAIN = "text/plain".toMediaTypeOrNull()

        @Volatile
        private var INSTANCE: DetectionRepository? = null

        fun getInstance(): DetectionRepository {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: DetectionRepository().also { INSTANCE = it }
            }
        }
    }

    suspend fun detectOnly(imageFile: File, confidence: Float = 0.9f): Result<DetectionResponse> =
        detectPart(createImagePart(imageFile), confidence)

    suspend fun detectFrame(jpeg: ByteArray, confidence: Float): Result<DetectionResponse> =
        detectPart(framePart(jpeg), confidence)

    private suspend fun detectPart(imagePart: MultipartBody.Part, confidence: Float): Result<DetectionResponse> {
        return try {
            val confBody = confidence.toString().toRequestBody(MULTIPART_FORM)
            val response = apiService.detect(imagePart, confBody)
            if (response.isSuccessful) {
                val body = response.body()
                if (body != null && body.error == null) {
                    Result.success(body)
                } else {
                    Result.failure(Exception(body?.error ?: "检测结果为空"))
                }
            } else {
                Result.failure(Exception("检测请求失败: ${response.code()} ${response.message()}"))
            }
        } catch (e: Exception) {
            Result.failure(Exception("网络错误: ${e.localizedMessage}"))
        }
    }

    suspend fun diagnose(
        imageFile: File,
        confidence: Float = 0.9f,
        mode: DiagnosisMode = DiagnosisMode.QUICK
    ): Result<DiagnosisResult> {
        return try {
            val imagePart = createImagePart(imageFile)
            val confBody = confidence.toString().toRequestBody(MULTIPART_FORM)
            val modeBody = mode.apiValue.toRequestBody(MULTIPART_FORM)
            val response = apiService.diagnose(imagePart, confBody, modeBody)
            if (response.isSuccessful) {
                val body = response.body()
                if (body != null && body.error == null) {
                    Result.success(body)
                } else {
                    Result.failure(Exception(body?.error ?: "诊断结果为空"))
                }
            } else {
                Result.failure(Exception("诊断请求失败: ${response.code()} ${response.message()}"))
            }
        } catch (e: Exception) {
            Result.failure(Exception("网络错误: ${e.localizedMessage}"))
        }
    }

    suspend fun diagnoseStream(
        imageFile: File,
        confidence: Float = 0.9f,
        mode: DiagnosisMode = DiagnosisMode.QUICK
    ): Result<Flow<SSEEvent>> = diagnosePart(createImagePart(imageFile), confidence, mode)

    suspend fun diagnoseFrame(jpeg: ByteArray, confidence: Float): Result<Flow<SSEEvent>> =
        diagnosePart(framePart(jpeg), confidence, DiagnosisMode.QUICK)

    private fun framePart(jpeg: ByteArray) =
        MultipartBody.Part.createFormData("image", "frame.jpg", jpeg.toRequestBody(IMAGE_JPEG))

    private suspend fun diagnosePart(imagePart: MultipartBody.Part, confidence: Float, mode: DiagnosisMode): Result<Flow<SSEEvent>> {
        return try {
            val confBody = confidence.toString().toRequestBody(MULTIPART_FORM)
            val modeBody = mode.apiValue.toRequestBody(MULTIPART_FORM)
            val response = apiService.diagnoseStream(imagePart, confBody, modeBody)
            if (response.isSuccessful) {
                val body = response.body()
                if (body != null) {
                    Result.success(SSEParser.parse(body))
                } else {
                    Result.failure(Exception("流式响应体为空"))
                }
            } else {
                Result.failure(Exception("流式诊断请求失败: ${response.code()}"))
            }
        } catch (e: Exception) {
            Result.failure(Exception("网络错误: ${e.localizedMessage}"))
        }
    }

    suspend fun batchDiagnose(
        imageFiles: List<File>,
        confidence: Float = 0.9f,
        mode: DiagnosisMode = DiagnosisMode.QUICK
    ): Result<List<DiagnosisResult>> {
        return try {
            val imageParts = imageFiles.map { createImagePart(it) }
            val confBody = confidence.toString().toRequestBody(MULTIPART_FORM)
            val modeBody = mode.apiValue.toRequestBody(MULTIPART_FORM)
            val response = apiService.batchDiagnose(imageParts, confBody, modeBody)
            if (response.isSuccessful) {
                val body = response.body()
                if (body != null) {
                    Result.success(body.results)
                } else {
                    Result.failure(Exception("批量诊断结果为空"))
                }
            } else {
                Result.failure(Exception("批量诊断请求失败: ${response.code()}"))
            }
        } catch (e: Exception) {
            Result.failure(Exception("网络错误: ${e.localizedMessage}"))
        }
    }

    suspend fun textToSpeech(text: String, voice: String = "zh-CN-XiaoxiaoNeural"): Result<ByteArray> {
        return try {
            val response = apiService.textToSpeech(text, voice)
            if (response.isSuccessful) {
                val bytes = response.body()?.bytes()
                if (bytes != null && bytes.isNotEmpty()) {
                    Result.success(bytes)
                } else {
                    Result.failure(Exception("TTS 响应为空"))
                }
            } else {
                Result.failure(Exception("TTS 请求失败: ${response.code()}"))
            }
        } catch (e: Exception) {
            Result.failure(Exception("网络错误: ${e.localizedMessage}"))
        }
    }

    /** 视频 AI 诊断：根据检测统计 + 快速/仔细模式生成防治建议 */
    suspend fun videoAdvice(
        stats: Map<String, Int>,
        videoAnalysis: String,
        mode: String,
        classConfidences: Map<String, Float> = emptyMap()
    ): Result<String> {
        return try {
            val resp = apiService.videoAdvice(
                com.detectstack.llm.core.data.model.VideoAdviceRequest(
                    stats = stats,
                    videoAnalysis = videoAnalysis,
                    classConfidences = classConfidences,
                    mode = mode
                )
            )
            val body = resp.body()
            if (resp.isSuccessful && body != null && body.error == null && body.advice.isNotBlank()) {
                Result.success(body.advice)
            } else {
                Result.failure(Exception(body?.error ?: "AI 诊断失败: HTTP ${resp.code()}"))
            }
        } catch (e: Exception) {
            Result.failure(Exception("网络错误: ${e.localizedMessage}"))
        }
    }

    /** 导出图片诊断 PDF，返回 PDF 字节 */
    suspend fun exportImagePdf(payload: Map<String, Any>): Result<ByteArray> {
        return try {
            val resp = apiService.exportPdfJson(payload)
            if (resp.isSuccessful) {
                val bytes = resp.body()?.bytes()
                if (bytes != null && bytes.isNotEmpty()) Result.success(bytes)
                else Result.failure(Exception("PDF 响应为空"))
            } else {
                Result.failure(Exception("PDF 导出失败: HTTP ${resp.code()}"))
            }
        } catch (e: Exception) {
            Result.failure(Exception("网络错误: ${e.localizedMessage}"))
        }
    }

    /** 导出视频诊断 PDF，返回 PDF 字节 */
    suspend fun videoExportPdf(payload: Map<String, Any>): Result<ByteArray> {
        return try {
            val resp = apiService.videoExportPdf(payload)
            if (resp.isSuccessful) {
                val bytes = resp.body()?.bytes()
                if (bytes != null && bytes.isNotEmpty()) Result.success(bytes)
                else Result.failure(Exception("PDF 响应为空"))
            } else {
                Result.failure(Exception("PDF 导出失败: HTTP ${resp.code()}"))
            }
        } catch (e: Exception) {
            Result.failure(Exception("网络错误: ${e.localizedMessage}"))
        }
    }

    /**
     * 视频检测：上传视频后返回逐帧检测事件的流（SSE）
     * 事件顺序：VideoInfo → VideoFrame(多次) → Thinking/AdviceDone → Done
     */
    suspend fun videoDetect(
        videoFile: File,
        confidence: Float = 0.9f,
        interval: Int = 6
    ): Result<Flow<SSEEvent>> {
        return try {
            val videoPart = createVideoPart(videoFile)
            val confBody = confidence.toString().toRequestBody(TEXT_PLAIN)
            val intervalBody = interval.toString().toRequestBody(TEXT_PLAIN)
            val response = apiService.videoDetect(videoPart, confBody, intervalBody)
            val body = response.body()
            if (response.isSuccessful && body != null) {
                Result.success(SSEParser.parse(body))
            } else {
                Result.failure(Exception("视频检测失败: HTTP ${response.code()}"))
            }
        } catch (e: Exception) {
            Result.failure(Exception("网络错误: ${e.localizedMessage}"))
        }
    }

    private fun createImagePart(file: File): MultipartBody.Part {
        val requestBody = file.asRequestBody(IMAGE_JPEG)
        return MultipartBody.Part.createFormData("image", file.name, requestBody)
    }

    private fun createVideoPart(file: File): MultipartBody.Part {
        val videoType = "video/mp4".toMediaTypeOrNull()
        val requestBody = file.asRequestBody(videoType)
        return MultipartBody.Part.createFormData("video", file.name, requestBody)
    }
}
