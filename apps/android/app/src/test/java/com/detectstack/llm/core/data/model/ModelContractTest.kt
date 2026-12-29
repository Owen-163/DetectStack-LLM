package com.detectstack.llm.core.data.model

import com.detectstack.llm.core.detection.yoloChannelsFirst
import org.junit.Assert.*
import com.detectstack.llm.core.data.remote.SSEParser
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Test

class ModelContractTest {
    @Test fun streamedChineseTextSurvivesUtf8Decoding() = runTest {
        val payload = """data:{"type":"advice_chunk","content":"复核叶片背面"}""" +
            "\r\n\r\ndata: [DONE]"
        val events = SSEParser.parse(payload.toResponseBody()).toList()
        assertEquals("复核叶片背面", (events.first() as SSEEvent.AdviceChunk).content)
        assertEquals(SSEEvent.Done, events.last())
    }

    @Test fun retrofitDeliversBothHttpResponsesAsStreams() {
        val methods = com.detectstack.llm.core.data.remote.ApiService::class.java.declaredMethods
        for (name in listOf("diagnoseStream", "videoDetect")) {
            assertTrue(name, methods.single { it.name == name }
                .isAnnotationPresent(retrofit2.http.Streaming::class.java))
        }
    }

    @Test fun providerFailureKeepsDetectionWithoutSuccessfulCompletion() = runTest {
        val wire = """data: {"type":"detection","detections":[]}

data: {"type":"error","code":"PROVIDER_UNAVAILABLE","content":"分析中断"}

"""
        val events = SSEParser.parse(wire.toResponseBody()).toList()
        assertTrue(events.first() is SSEEvent.DetectionEvent)
        assertEquals("PROVIDER_UNAVAILABLE", (events.last() as SSEEvent.Error).code)
        assertFalse(events.contains(SSEEvent.Done))
    }

    @Test fun eofIsNotSuccessfulCompletion() = runTest {
        val events = SSEParser.parse("""data: {"type":"advice_chunk","content":"部分"}""".toResponseBody()).toList()
        assertTrue(events.first() is SSEEvent.AdviceChunk)
        assertTrue(events.last() is SSEEvent.Error)
        assertFalse(events.contains(SSEEvent.Done))
    }

    @Test fun combinedAdvicePreservesBothFields() = runTest {
        val events = SSEParser.parse(("""data: {"type":"ai_diagnosis","thinking":"分析","advice":"建议"}"""
            + "\n\ndata: [DONE]").toResponseBody()).toList()
        assertEquals(listOf(SSEEvent.Thinking("分析", true), SSEEvent.AdviceDone("建议"), SSEEvent.Done), events)
    }

    @Test fun unavailableVideoAdviceDoesNotInvalidateFrameStatistics() = runTest {
        val events = SSEParser.parse("""data: {"type":"frame","stats":{"person":2},"detections":[]}

data: {"type":"warning","code":"VIDEO_ADVICE_UNAVAILABLE","content":"无法生成"}

data: {"type":"done","analysis_status":"unavailable"}
""".toResponseBody()).toList()
        assertEquals(2, (events.first() as SSEEvent.VideoFrame).stats["person"])
        assertTrue(events.any { it is SSEEvent.Warning && it.code == "VIDEO_ADVICE_UNAVAILABLE" })
        assertFalse(events.any { it is SSEEvent.AdviceDone || it is SSEEvent.Error })
        assertEquals(SSEEvent.Done, events.last())
    }

    @Test fun serverAddressValidation() {
        val network = com.detectstack.llm.core.data.remote.NetworkModule
        assertEquals("", network.normalize(" "))
        assertEquals("http://localhost:7860/", network.normalize("localhost"))
        assertEquals("https://example.org/", network.normalize("https://example.org"))
        assertEquals("http://localhost:8000/", network.normalize("localhost:8000"))
        assertThrows(IllegalArgumentException::class.java) { network.normalize("localhost:invalid") }
        assertThrows(IllegalArgumentException::class.java) { network.normalize("https://example.org/path") }
    }

    @Test fun layoutsAndLabels() {
        assertTrue(yoloChannelsFirst(longArrayOf(1, 84, 8400), 80))
        assertFalse(yoloChannelsFirst(longArrayOf(1, 8400, 84), 0))
        assertThrows(IllegalArgumentException::class.java) {
            yoloChannelsFirst(longArrayOf(1, 84, 8400), 5)
        }
    }

    @Test fun genericObjectsAreNotLeafDiseases() {
        val result = DiagnosisResult(detections = listOf(Detection("person", 0.99f)))
        assertFalse(result.isAllHealthy)
        assertFalse(result.hasHighRisk)
        assertEquals("person", result.diseaseSummary)
    }
}
