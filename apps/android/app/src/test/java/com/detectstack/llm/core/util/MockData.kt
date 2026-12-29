package com.detectstack.llm.core.util

import com.detectstack.llm.core.data.model.*

/**
 * 测试用 Mock 数据工厂
 */
object MockData {

    fun createDetection(
        className: String = "Healthy",
        confidence: Float = 0.95f,
        box: List<Float> = listOf(10f, 20f, 100f, 150f)
    ) = Detection(
        className = className,
        confidence = confidence,
        box = box
    )

    fun createBlackRotDetection(confidence: Float = 0.92f) =
        createDetection(className = "Black_rot", confidence = confidence)

    fun createDowneyMildewDetection(confidence: Float = 0.88f) =
        createDetection(className = "Downey_mildew", confidence = confidence)

    fun createEscaDetection(confidence: Float = 0.75f) =
        createDetection(className = "Esca", confidence = confidence)

    fun createLeafBlightDetection(confidence: Float = 0.82f) =
        createDetection(className = "Leaf_blight", confidence = confidence)

    fun createHealthyDetection(confidence: Float = 0.97f) =
        createDetection(className = "Healthy", confidence = confidence)

    fun createDetectionResponse(
        detections: List<Detection> = listOf(createHealthyDetection()),
        timeMs: Float = 150f,
        width: Int = 640,
        height: Int = 480
    ) = DetectionResponse(
        detections = detections,
        timeMs = timeMs,
        width = width,
        height = height
    )

    fun createDiagnosisResult(
        filename: String = "test_leaf.jpg",
        detections: List<Detection> = listOf(createBlackRotDetection()),
        thinking: String = "正在分析叶片...",
        advice: String = "1. 病害描述：叶片出现黑腐病症状\n2. 发病原因：高温高湿"
    ) = DiagnosisResult(
        filename = filename,
        originalImageBase64 = "base64data",
        annotatedImageBase64 = "annotated_base64data",
        detections = detections,
        timeMs = 200f,
        thinking = thinking,
        advice = advice
    )

    fun createBatchDiagnosisResponse(
        results: List<DiagnosisResult> = listOf(createDiagnosisResult())
    ) = BatchDiagnosisResponse(results = results)

    fun createDetectionResult(
        imagePath: String = "/test/image.jpg",
        apiDetections: List<Detection> = listOf(createHealthyDetection())
    ) = DetectionResult(
        imagePath = imagePath,
        apiDetections = apiDetections
    )

    fun createDiagnosisReport(
        detectionResult: DetectionResult = createDetectionResult(),
        diseaseName: String = "黑腐病",
        severity: Severity = Severity.MODERATE,
        analysis: String = "叶片出现黑腐病症状",
        recommendations: List<TreatmentRecommendation> = listOf(
            createTreatmentRecommendation()
        )
    ) = DiagnosisReport(
        detectionResult = detectionResult,
        diseaseName = diseaseName,
        severity = severity,
        analysis = analysis,
        recommendations = recommendations
    )

    fun createTreatmentRecommendation(
        title: String = "化学防治",
        description: String = "喷施多菌灵 500 倍液",
        priority: Int = 1,
        type: TreatmentType = TreatmentType.CHEMICAL
    ) = TreatmentRecommendation(
        title = title,
        description = description,
        priority = priority,
        type = type
    )

    fun createUserProfile(
        totalDetections: Int = 10,
        healthyCount: Int = 6,
        diseasedCount: Int = 4,
        diseaseDistribution: Map<Disease, Int> = mapOf(
            Disease.BLACK_ROT to 2,
            Disease.DOWNEY_MILDEW to 1,
            Disease.ESCA to 1
        )
    ) = UserProfile(
        totalDetections = totalDetections,
        healthyCount = healthyCount,
        diseasedCount = diseasedCount,
        diseaseDistribution = diseaseDistribution
    )

    fun createStatisticsData(
        totalDetections: Int = 20,
        healthyCount: Int = 12,
        diseasedCount: Int = 8,
        diseaseDistribution: Map<Disease, Int> = mapOf(
            Disease.BLACK_ROT to 3,
            Disease.DOWNEY_MILDEW to 2,
            Disease.ESCA to 2,
            Disease.LEAF_BLIGHT to 1
        ),
        detectionHistory: List<DailyStats> = listOf(
            DailyStats("2026-06-01", 5, 3, 2),
            DailyStats("2026-06-02", 8, 5, 3),
            DailyStats("2026-06-03", 7, 4, 3)
        )
    ) = StatisticsData(
        totalDetections = totalDetections,
        healthyCount = healthyCount,
        diseasedCount = diseasedCount,
        diseaseDistribution = diseaseDistribution,
        detectionHistory = detectionHistory
    )

    fun createVideoAnalysis(
        stats: Map<String, Int> = mapOf("Healthy" to 5, "Black_rot" to 3, "Downey_mildew" to 2)
    ) = VideoAnalysis(
        fps = 30f,
        totalFrames = 300,
        width = 1920,
        height = 1080,
        duration = 10f,
        stats = stats,
        totalProcessed = 10
    )

    fun createBoundingBox(
        x1: Float = 10f,
        y1: Float = 20f,
        x2: Float = 100f,
        y2: Float = 150f
    ) = BoundingBox(x1 = x1, y1 = y1, x2 = x2, y2 = y2)
}
