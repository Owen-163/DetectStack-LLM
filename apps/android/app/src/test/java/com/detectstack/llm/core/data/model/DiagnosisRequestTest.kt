package com.detectstack.llm.core.data.model

import org.junit.Assert.*
import org.junit.Test

class DiagnosisRequestTest {

    @Test
    fun `two requests with same data should be equal`() {
        val bytes = byteArrayOf(1, 2, 3)
        val req1 = DiagnosisRequest(imageBytes = bytes, filename = "test.jpg", confidence = 0.9f, mode = DiagnosisMode.QUICK)
        val req2 = DiagnosisRequest(imageBytes = bytes, filename = "test.jpg", confidence = 0.9f, mode = DiagnosisMode.QUICK)
        assertEquals(req1, req2)
    }

    @Test
    fun `two requests with different filename should not be equal`() {
        val bytes = byteArrayOf(1, 2, 3)
        val req1 = DiagnosisRequest(imageBytes = bytes, filename = "a.jpg")
        val req2 = DiagnosisRequest(imageBytes = bytes, filename = "b.jpg")
        assertNotEquals(req1, req2)
    }

    @Test
    fun `two requests with different confidence should not be equal`() {
        val bytes = byteArrayOf(1, 2, 3)
        val req1 = DiagnosisRequest(imageBytes = bytes, filename = "test.jpg", confidence = 0.9f)
        val req2 = DiagnosisRequest(imageBytes = bytes, filename = "test.jpg", confidence = 0.5f)
        assertNotEquals(req1, req2)
    }

    @Test
    fun `two requests with different mode should not be equal`() {
        val bytes = byteArrayOf(1, 2, 3)
        val req1 = DiagnosisRequest(imageBytes = bytes, filename = "test.jpg", mode = DiagnosisMode.QUICK)
        val req2 = DiagnosisRequest(imageBytes = bytes, filename = "test.jpg", mode = DiagnosisMode.DETAILED)
        assertNotEquals(req1, req2)
    }

    @Test
    fun `hashCode should be consistent for equal objects`() {
        val bytes = byteArrayOf(1, 2, 3)
        val req1 = DiagnosisRequest(imageBytes = bytes, filename = "test.jpg")
        val req2 = DiagnosisRequest(imageBytes = bytes, filename = "test.jpg")
        assertEquals(req1.hashCode(), req2.hashCode())
    }

    @Test
    fun `default values should be correct`() {
        val bytes = byteArrayOf(1)
        val req = DiagnosisRequest(imageBytes = bytes, filename = "test.jpg")
        assertEquals(0.9f, req.confidence)
        assertEquals(DiagnosisMode.QUICK, req.mode)
    }
}
