package com.detectstack.llm.core.data.model

import org.junit.Assert.*
import org.junit.Test

class SeverityTest {

    @Test
    fun `fromLevel 1 should return MILD`() {
        assertEquals(Severity.MILD, Severity.fromLevel(1))
    }

    @Test
    fun `fromLevel 2 should return MODERATE`() {
        assertEquals(Severity.MODERATE, Severity.fromLevel(2))
    }

    @Test
    fun `fromLevel 3 should return SEVERE`() {
        assertEquals(Severity.SEVERE, Severity.fromLevel(3))
    }

    @Test
    fun `fromLevel 0 should return null`() {
        assertNull(Severity.fromLevel(0))
    }

    @Test
    fun `fromLevel 4 should return null`() {
        assertNull(Severity.fromLevel(4))
    }

    @Test
    fun `fromConfidence below 0_6 should return MILD`() {
        assertEquals(Severity.MILD, Severity.fromConfidence(0.3f))
        assertEquals(Severity.MILD, Severity.fromConfidence(0.0f))
    }

    @Test
    fun `fromConfidence 0_6 to 0_85 should return MODERATE`() {
        assertEquals(Severity.MODERATE, Severity.fromConfidence(0.6f))
        assertEquals(Severity.MODERATE, Severity.fromConfidence(0.7f))
        assertEquals(Severity.MODERATE, Severity.fromConfidence(0.84f))
    }

    @Test
    fun `fromConfidence at least 0_85 should return SEVERE`() {
        assertEquals(Severity.SEVERE, Severity.fromConfidence(0.85f))
        assertEquals(Severity.SEVERE, Severity.fromConfidence(0.95f))
        assertEquals(Severity.SEVERE, Severity.fromConfidence(1.0f))
    }

    @Test
    fun `displayName should be correct`() {
        assertEquals("轻度", Severity.MILD.displayName)
        assertEquals("中度", Severity.MODERATE.displayName)
        assertEquals("重度", Severity.SEVERE.displayName)
    }

    @Test
    fun `level values should be sequential`() {
        assertEquals(1, Severity.MILD.level)
        assertEquals(2, Severity.MODERATE.level)
        assertEquals(3, Severity.SEVERE.level)
    }
}
