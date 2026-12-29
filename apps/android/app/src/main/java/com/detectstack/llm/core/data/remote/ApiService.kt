package com.detectstack.llm.core.data.remote

import com.detectstack.llm.core.data.model.BatchDiagnosisResponse
import com.detectstack.llm.core.data.model.DetectionResponse
import com.detectstack.llm.core.data.model.DiagnosisResult
import com.detectstack.llm.core.data.model.VideoAdviceRequest
import com.detectstack.llm.core.data.model.VideoAdviceResponse
import okhttp3.MultipartBody
import okhttp3.RequestBody
import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.Field
import retrofit2.http.FormUrlEncoded
import retrofit2.http.Multipart
import retrofit2.http.Streaming
import retrofit2.http.POST
import retrofit2.http.Part

/**
 * 后端 API 接口定义，对应原始项目 app.py 中的所有 REST 端点
 *
 * 基础 URL 在 NetworkModule 中配置，默认为空，仅连接用户显式设置的地址
 */
interface ApiService {

    /**
     * 仅 YOLO 检测（无 AI 建议），用于实时摄像头场景
     *
     * 对应: POST /api/detect
     * 原始代码: app.py detect_only
     */
    @Multipart
    @POST("/api/detect")
    suspend fun detect(
        @Part image: MultipartBody.Part,
        @Part("conf") confidence: RequestBody
    ): Response<DetectionResponse>

    /**
     * 完整诊断（YOLO 检测 + AI 建议），非流式
     *
     * 对应: POST /api/diagnose
     * 原始代码: app.py diagnose
     */
    @Multipart
    @POST("/api/diagnose")
    suspend fun diagnose(
        @Part image: MultipartBody.Part,
        @Part("conf") confidence: RequestBody,
        @Part("mode") mode: RequestBody
    ): Response<DiagnosisResult>

    /**
     * 流式诊断（YOLO 检测 + AI 建议，SSE 实时推送）
     *
     * 对应: POST /api/diagnose-stream
     * 原始代码: app.py diagnose_stream
     *
     * 返回原始 ResponseBody，由调用方解析 SSE 事件流
     */
    @Multipart
    @Streaming
    @POST("/api/diagnose-stream")
    suspend fun diagnoseStream(
        @Part image: MultipartBody.Part,
        @Part("conf") confidence: RequestBody,
        @Part("mode") mode: RequestBody
    ): Response<ResponseBody>

    /**
     * 批量诊断（多张图片一起处理）
     *
     * 对应: POST /api/batch-diagnose
     * 原始代码: app.py batch_diagnose
     */
    @Multipart
    @POST("/api/batch-diagnose")
    suspend fun batchDiagnose(
        @Part images: List<MultipartBody.Part>,
        @Part("conf") confidence: RequestBody,
        @Part("mode") mode: RequestBody
    ): Response<BatchDiagnosisResponse>

    /**
     * 视频检测（SSE 流式返回逐帧结果）
     *
     * 对应: POST /api/video-detect
     * 原始代码: app.py video_detect
     */
    @Multipart
    @Streaming
    @POST("/api/video-detect")
    suspend fun videoDetect(
        @Part video: MultipartBody.Part,
        @Part("conf") confidence: RequestBody,
        @Part("interval") interval: RequestBody
    ): Response<ResponseBody>

    /**
     * 导出 PDF 报告
     *
     * 对应: POST /api/export-pdf
     * 原始代码: app.py export_pdf
     */
    @FormUrlEncoded
    @POST("/api/export-pdf")
    suspend fun exportPdf(
        @Field("image") annotatedImage: String,
        @Field("original_image") originalImage: String = "",
        @Field("detections") detections: String,
        @Field("time_ms") timeMs: Float,
        @Field("thinking") thinking: String = "",
        @Field("advice") advice: String,
        @Field("filename") filename: String = ""
    ): Response<ResponseBody>

    /**
     * 文字转语音
     *
     * 对应: POST /api/tts
     * 原始代码: app.py text_to_speech
     */
    @FormUrlEncoded
    @POST("/api/tts")
    suspend fun textToSpeech(
        @Field("text") text: String,
        @Field("voice") voice: String = "zh-CN-XiaoxiaoNeural"
    ): Response<ResponseBody>

    /** 视频 AI 诊断（快速/仔细），根据检测统计生成防治建议 */
    @POST("/api/video-advice")
    suspend fun videoAdvice(@Body body: VideoAdviceRequest): Response<VideoAdviceResponse>

    /** 导出视频诊断 PDF */
    @POST("/api/video-export-pdf")
    suspend fun videoExportPdf(@Body body: Map<String, Any>): Response<ResponseBody>

    /** 导出图片诊断 PDF（JSON body，对应后端 PDFRequest） */
    @POST("/api/export-pdf")
    suspend fun exportPdfJson(@Body body: Map<String, Any>): Response<ResponseBody>
}
