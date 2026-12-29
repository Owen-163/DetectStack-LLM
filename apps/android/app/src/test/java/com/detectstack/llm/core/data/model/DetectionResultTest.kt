package com.detectstack.llm.core.data.model

import com.detectstack.llm.core.util.MockData
import org.junit.Assert.*
import org.junit.Test

class DetectionResultTest {

    @Test
    fun `hasDetections should be true when detections exist`() {
        val result = MockData.createDetectionResult(
            apiDetections = listOf(MockData.createHealthyDetection())
        )
        assertTrue(result.hasDetections)
    }

    @Test
    fun `hasDetections should be false when no detections`() {
        val result = DetectionResult(imagePath = "/test.jpg", apiDetections = emptyList())
        assertFalse(result.hasDetections)
    }

    @Test
    fun `isHealthy should be true when all detections are healthy`() {
        val result = MockData.createDetectionResult(
            apiDetections = listOf(
                MockData.createHealthyDetection(),
                MockData.createHealthyDetection()
            )
        )
        assertTrue(result.isHealthy)
    }

    @Test
    fun `isHealthy should be false when any detection is not healthy`() {
        val result = MockData.createDetectionResult(
            apiDetections = listOf(
                MockData.createHealthyDetection(),
                MockData.createBlackRotDetection()
            )
        )
        assertFalse(result.isHealthy)
    }

    @Test
    fun `isHealthy should be false when no detections`() {
        val result = DetectionResult(imagePath = "/test.jpg", apiDetections = emptyList())
        assertFalse(result.isHealthy)
    }

    @Test
    fun `primaryDetection should return highest confidence non-healthy detection`() {
        val result = MockData.createDetectionResult(
            apiDetections = listOf(
                MockData.createEscaDetection(confidence = 0.75f),
                MockData.createBlackRotDetection(confidence = 0.92f),
                MockData.createHealthyDetection(confidence = 0.97f)
            )
        )
        val primary = result.primaryDetection
        assertNotNull(primary)
        assertEquals("Black_rot", primary!!.className)
        assertEquals(0.92f, primary.confidence)
    }

    @Test
    fun `primaryDetection should return null when all healthy`() {
        val result = MockData.createDetectionResult(
            apiDetections = listOf(MockData.createHealthyDetection())
        )
        assertNull(result.primaryDetection)
    }

    @Test
    fun `primaryDetection should return null when no detections`() {
        val result = DetectionResult(imagePath = "/test.jpg", apiDetections = emptyList())
        assertNull(result.primaryDetection)
    }

    @Test
    fun `averageConfidence should calculate correctly`() {
        val result = MockData.createDetectionResult(
            apiDetections = listOf(
                MockData.createDetection(confidence = 0.8f),
                MockData.createDetection(confidence = 0.9f),
                MockData.createDetection(confidence = 1.0f)
            )
        )
        assertEquals(0.9f, result.averageConfidence, 0.001f)
    }

    @Test
    fun `averageConfidence should be 0 for empty detections`() {
        val result = DetectionResult(imagePath = "/test.jpg", apiDetections = emptyList())
        assertEquals(0f, result.averageConfidence)
    }

    @Test
    fun `getDetectionsByClassName should filter correctly`() {
        val result = MockData.createDetectionResult(
            apiDetections = listOf(
                MockData.createBlackRotDetection(),
                MockData.createDowneyMildewDetection(),
                MockData.createBlackRotDetection()
            )
        )
        val blackRotDetections = result.getDetectionsByClassName("Black_rot")
        assertEquals(2, blackRotDetections.size)
        assertTrue(blackRotDetections.all { it.className == "Black_rot" })
    }

    @Test
    fun `getDiseaseDistribution should group by className`() {
        val result = MockData.createDetectionResult(
            apiDetections = listOf(
                MockData.createBlackRotDetection(),
                MockData.createDowneyMildewDetection(),
                MockData.createBlackRotDetection(),
                MockData.createHealthyDetection()
            )
        )
        val distribution = result.getDiseaseDistribution()
        assertEquals(2, distribution["Black_rot"])
        assertEquals(1, distribution["Downey_mildew"])
        assertEquals(1, distribution["Healthy"])
    }

    @Test
    fun `id should be unique for different instances`() {
        val result1 = MockData.createDetectionResult()
        val result2 = MockData.createDetectionResult()
        assertNotEquals(result1.id, result2.id)
    }
}
