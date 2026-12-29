package com.detectstack.llm.core.data.model

import org.junit.Assert.*
import org.junit.Test

class DiagnosisModeTest {

    @Test
    fun `QUICK should have correct apiValue`() {
        assertEquals("quick", DiagnosisMode.QUICK.apiValue)
    }

    @Test
    fun `DETAILED should have correct apiValue`() {
        assertEquals("detailed", DiagnosisMode.DETAILED.apiValue)
    }

    @Test
    fun `QUICK should have correct displayName`() {
        assertEquals("快速诊断", DiagnosisMode.QUICK.displayName)
    }

    @Test
    fun `DETAILED should have correct displayName`() {
        assertEquals("仔细诊断", DiagnosisMode.DETAILED.displayName)
    }

    @Test
    fun `QUICK maxTokens should be 4000`() {
        assertEquals(4000, DiagnosisMode.QUICK.maxTokens)
    }

    @Test
    fun `DETAILED maxTokens should be 8000`() {
        assertEquals(8000, DiagnosisMode.DETAILED.maxTokens)
    }

    @Test
    fun `DETAILED should have higher maxTokens than QUICK`() {
        assertTrue(DiagnosisMode.DETAILED.maxTokens > DiagnosisMode.QUICK.maxTokens)
    }

    @Test
    fun `all entries should have 2 values`() {
        assertEquals(2, DiagnosisMode.entries.size)
    }
}
