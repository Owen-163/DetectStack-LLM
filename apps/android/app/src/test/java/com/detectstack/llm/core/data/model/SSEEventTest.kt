package com.detectstack.llm.core.data.model

import org.junit.Assert.*
import org.junit.Test

class SSEEventTest {

    @Test
    fun `Detection event should store detection data`() {
        val detections = listOf(
            Detection(className = "Black_rot", confidence = 0.9f)
        )
        val event = SSEEvent.DetectionEvent(
            filename = "test.jpg",
            detections = detections,
            timeMs = 150f
        )
        assertEquals("test.jpg", event.filename)
        assertEquals(1, event.detections.size)
        assertEquals(150f, event.timeMs)
    }

    @Test
    fun `Thinking event should store content`() {
        val event = SSEEvent.Thinking(content = "正在分析...", done = false)
        assertEquals("正在分析...", event.content)
        assertFalse(event.done)
    }

    @Test
    fun `Thinking event done flag should default to false`() {
        val event = SSEEvent.Thinking(content = "text")
        assertFalse(event.done)
    }

    @Test
    fun `AdviceChunk event should store incremental content`() {
        val event = SSEEvent.AdviceChunk(content = "部分建议内容")
        assertEquals("部分建议内容", event.content)
    }

    @Test
    fun `AdviceDone event should store complete advice`() {
        val event = SSEEvent.AdviceDone(content = "完整建议内容")
        assertEquals("完整建议内容", event.content)
    }

    @Test
    fun `Done event should be a data object`() {
        val event1 = SSEEvent.Done
        val event2 = SSEEvent.Done
        assertEquals(event1, event2)
    }

    @Test
    fun `Error event should store error message`() {
        val event = SSEEvent.Error(message = "网络连接失败")
        assertEquals("网络连接失败", event.message)
    }

    @Test
    fun `Unknown event should store raw string`() {
        val event = SSEEvent.Unknown(raw = "{\"type\":\"info\"}")
        assertEquals("{\"type\":\"info\"}", event.raw)
    }

    @Test
    fun `all sealed class subtypes should be identifiable`() {
        val events: List<SSEEvent> = listOf(
            SSEEvent.DetectionEvent(),
            SSEEvent.Thinking(content = ""),
            SSEEvent.AdviceChunk(content = ""),
            SSEEvent.AdviceDone(content = ""),
            SSEEvent.Done,
            SSEEvent.Error(message = ""),
            SSEEvent.Unknown(raw = "")
        )
        assertEquals(7, events.size)
        assertTrue(events[0] is SSEEvent.DetectionEvent)
        assertTrue(events[1] is SSEEvent.Thinking)
        assertTrue(events[2] is SSEEvent.AdviceChunk)
        assertTrue(events[3] is SSEEvent.AdviceDone)
        assertTrue(events[4] is SSEEvent.Done)
        assertTrue(events[5] is SSEEvent.Error)
        assertTrue(events[6] is SSEEvent.Unknown)
    }
}
