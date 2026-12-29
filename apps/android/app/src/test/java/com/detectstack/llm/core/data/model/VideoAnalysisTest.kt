package com.detectstack.llm.core.data.model

import com.detectstack.llm.core.util.MockData
import org.junit.Assert.*
import org.junit.Test

class VideoAnalysisTest {

    @Test
    fun `healthRate should calculate percentage of healthy frames`() {
        val analysis = MockData.createVideoAnalysis(
            stats = mapOf("Healthy" to 5, "Black_rot" to 3, "Downey_mildew" to 2)
        )
        assertEquals(50f, requireNotNull(analysis.healthRate), 0.01f)
    }

    @Test
    fun `healthRate is unknown without leaf observations`() {
        assertNull(VideoAnalysis().healthRate)
        assertNull(VideoAnalysis(stats = mapOf("person" to 2)).healthRate)
    }

    @Test
    fun `healthRate should be 100 when all frames healthy`() {
        val analysis = MockData.createVideoAnalysis(stats = mapOf("Healthy" to 10))
        assertEquals(100f, requireNotNull(analysis.healthRate), 0.01f)
    }

    @Test
    fun `healthRate should be 0 when no healthy frames`() {
        val analysis = MockData.createVideoAnalysis(stats = mapOf("Black_rot" to 5, "Downey_mildew" to 5))
        assertEquals(0f, requireNotNull(analysis.healthRate), 0.01f)
    }

    @Test
    fun `diseaseStats should exclude Healthy entries`() {
        val analysis = MockData.createVideoAnalysis(
            stats = mapOf("Healthy" to 5, "Black_rot" to 3, "Downey_mildew" to 2)
        )
        assertEquals(2, analysis.diseaseStats.size)
        assertFalse(analysis.diseaseStats.containsKey("Healthy"))
    }

    @Test
    fun `diseaseStats should be empty when all frames healthy`() {
        val analysis = MockData.createVideoAnalysis(stats = mapOf("Healthy" to 10))
        assertTrue(analysis.diseaseStats.isEmpty())
    }

    @Test
    fun `error should be null by default`() {
        assertNull(MockData.createVideoAnalysis().error)
    }

    @Test
    fun `keyframes should be stored correctly`() {
        val keyframe = VideoAnalysis.KeyFrame(timestamp = 1.5f, confidence = 0.92f, imageBase64 = "data")
        val analysis = VideoAnalysis(keyframes = mapOf("Black_rot" to keyframe))
        assertEquals(1.5f, analysis.keyframes["Black_rot"]!!.timestamp)
    }
}
