package com.detectstack.llm.core.data.model

import com.detectstack.llm.core.util.MockData
import org.junit.Assert.*
import org.junit.Test

class DetectionTest {

    @Test
    fun `displayName should map known class names to Chinese`() {
        assertEquals("黑腐病", MockData.createBlackRotDetection().displayName)
        assertEquals("霜霉病", MockData.createDowneyMildewDetection().displayName)
        assertEquals("褐斑病", MockData.createEscaDetection().displayName)
        assertEquals("叶枯病", MockData.createLeafBlightDetection().displayName)
        assertEquals("健康", MockData.createHealthyDetection().displayName)
    }

    @Test
    fun `displayName should return className for unknown class`() {
        val detection = Detection(className = "UnknownDisease", confidence = 0.8f)
        assertEquals("UnknownDisease", detection.displayName)
    }

    @Test
    fun `isHealthy should be true only for Healthy class`() {
        assertTrue(MockData.createHealthyDetection().isHealthy)
        assertFalse(MockData.createBlackRotDetection().isHealthy)
        assertFalse(MockData.createDowneyMildewDetection().isHealthy)
        assertFalse(MockData.createEscaDetection().isHealthy)
        assertFalse(MockData.createLeafBlightDetection().isHealthy)
    }

    @Test
    fun `severity should return high for confidence at least 0_9`() {
        assertEquals("高", MockData.createBlackRotDetection(confidence = 0.95f).severity)
        assertEquals("高", MockData.createBlackRotDetection(confidence = 0.9f).severity)
    }

    @Test
    fun `severity should return medium for confidence 0_7 to 0_9`() {
        assertEquals("中", MockData.createBlackRotDetection(confidence = 0.85f).severity)
        assertEquals("中", MockData.createBlackRotDetection(confidence = 0.7f).severity)
    }

    @Test
    fun `severity should return low for confidence below 0_7`() {
        assertEquals("低", MockData.createBlackRotDetection(confidence = 0.5f).severity)
        assertEquals("低", MockData.createBlackRotDetection(confidence = 0.1f).severity)
    }

    @Test
    fun `severityColorHex should match risk level`() {
        assertEquals(0xFFEF4444L, MockData.createBlackRotDetection(confidence = 0.95f).severityColorHex)
        assertEquals(0xFFF59E0BL, MockData.createBlackRotDetection(confidence = 0.8f).severityColorHex)
        assertEquals(0xFF22C55EL, MockData.createBlackRotDetection(confidence = 0.5f).severityColorHex)
    }

    @Test
    fun `toBoundingBox should convert box list to BoundingBox`() {
        val detection = Detection(className = "Healthy", confidence = 0.9f, box = listOf(10f, 20f, 100f, 150f))
        val bbox = detection.toBoundingBox()
        assertNotNull(bbox)
        assertEquals(10f, bbox!!.x1)
        assertEquals(20f, bbox.y1)
        assertEquals(100f, bbox.x2)
        assertEquals(150f, bbox.y2)
    }

    @Test
    fun `toBoundingBox should return null when box is null`() {
        val detection = Detection(className = "Healthy", confidence = 0.9f, box = null)
        assertNull(detection.toBoundingBox())
    }

    @Test
    fun `toBoundingBox should return null when box has less than 4 elements`() {
        val detection = Detection(className = "Healthy", confidence = 0.9f, box = listOf(1f, 2f, 3f))
        assertNull(detection.toBoundingBox())
    }
}
