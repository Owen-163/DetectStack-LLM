package com.detectstack.llm.core.data.model

import com.detectstack.llm.core.util.MockData
import org.junit.Assert.*
import org.junit.Test

class DiagnosisResultTest {

    @Test
    fun `isAllHealthy should be false when detections list is empty`() {
        val result = DiagnosisResult(detections = emptyList())
        assertFalse(result.isAllHealthy)
    }

    @Test
    fun `isAllHealthy should be true when all detections are healthy`() {
        val result = MockData.createDiagnosisResult(
            detections = listOf(MockData.createHealthyDetection())
        )
        assertTrue(result.isAllHealthy)
    }

    @Test
    fun `isAllHealthy should be false when any detection is not healthy`() {
        val result = MockData.createDiagnosisResult(
            detections = listOf(
                MockData.createHealthyDetection(),
                MockData.createBlackRotDetection()
            )
        )
        assertFalse(result.isAllHealthy)
    }

    @Test
    fun `diseaseDetections should filter out healthy detections`() {
        val result = MockData.createDiagnosisResult(
            detections = listOf(
                MockData.createHealthyDetection(),
                MockData.createBlackRotDetection(),
                MockData.createDowneyMildewDetection()
            )
        )
        assertEquals(2, result.diseaseDetections.size)
        assertTrue(result.diseaseDetections.all { !it.isHealthy })
    }

    @Test
    fun `diseaseSummary should show healthy message when all healthy`() {
        val result = MockData.createDiagnosisResult(
            detections = listOf(MockData.createHealthyDetection())
        )
        assertEquals("叶片健康，无病害", result.diseaseSummary)
    }

    @Test
    fun `diseaseSummary should show no detection message when empty`() {
        val result = DiagnosisResult(detections = emptyList())
        assertEquals("未检测到目标，状态未知", result.diseaseSummary)
    }

    @Test
    fun `diseaseSummary should list diseases with confidence`() {
        val result = MockData.createDiagnosisResult(
            detections = listOf(
                MockData.createBlackRotDetection(confidence = 0.92f)
            )
        )
        val summary = result.diseaseSummary
        assertTrue(summary.contains("黑腐病"))
        assertTrue(summary.contains("92%"))
    }

    @Test
    fun `highRiskDiseases should filter by confidence at least 0_9 and non-healthy`() {
        val result = MockData.createDiagnosisResult(
            detections = listOf(
                MockData.createBlackRotDetection(confidence = 0.95f),
                MockData.createEscaDetection(confidence = 0.75f),
                MockData.createHealthyDetection(confidence = 0.99f)
            )
        )
        assertEquals(1, result.highRiskDiseases.size)
        assertEquals("Black_rot", result.highRiskDiseases[0].className)
    }

    @Test
    fun `hasHighRisk should be true when high risk diseases exist`() {
        val result = MockData.createDiagnosisResult(
            detections = listOf(MockData.createBlackRotDetection(confidence = 0.95f))
        )
        assertTrue(result.hasHighRisk)
    }

    @Test
    fun `hasHighRisk should be false when no high risk diseases`() {
        val result = MockData.createDiagnosisResult(
            detections = listOf(MockData.createEscaDetection(confidence = 0.75f))
        )
        assertFalse(result.hasHighRisk)
    }

    @Test
    fun `error field should be null by default`() {
        val result = MockData.createDiagnosisResult()
        assertNull(result.error)
    }

    @Test
    fun `error field should hold error message`() {
        val result = DiagnosisResult(error = "Network timeout")
        assertEquals("Network timeout", result.error)
    }
}
