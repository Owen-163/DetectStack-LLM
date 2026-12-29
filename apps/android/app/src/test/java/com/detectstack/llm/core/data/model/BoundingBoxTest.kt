package com.detectstack.llm.core.data.model

import com.detectstack.llm.core.util.MockData
import org.junit.Assert.*
import org.junit.Test

class BoundingBoxTest {

    @Test
    fun `width should be x2 minus x1`() {
        val bbox = MockData.createBoundingBox(x1 = 10f, x2 = 110f)
        assertEquals(100f, bbox.width)
    }

    @Test
    fun `height should be y2 minus y1`() {
        val bbox = MockData.createBoundingBox(y1 = 20f, y2 = 170f)
        assertEquals(150f, bbox.height)
    }

    @Test
    fun `centerX should be average of x1 and x2`() {
        val bbox = MockData.createBoundingBox(x1 = 10f, x2 = 110f)
        assertEquals(60f, bbox.centerX)
    }

    @Test
    fun `centerY should be average of y1 and y2`() {
        val bbox = MockData.createBoundingBox(y1 = 20f, y2 = 120f)
        assertEquals(70f, bbox.centerY)
    }

    @Test
    fun `BoundingBox should handle zero-size box`() {
        val bbox = MockData.createBoundingBox(x1 = 50f, y1 = 50f, x2 = 50f, y2 = 50f)
        assertEquals(0f, bbox.width)
        assertEquals(0f, bbox.height)
        assertEquals(50f, bbox.centerX)
        assertEquals(50f, bbox.centerY)
    }

    @Test
    fun `BoundingBox should handle negative coordinates`() {
        val bbox = MockData.createBoundingBox(x1 = -10f, y1 = -20f, x2 = 10f, y2 = 20f)
        assertEquals(20f, bbox.width)
        assertEquals(40f, bbox.height)
        assertEquals(0f, bbox.centerX)
        assertEquals(0f, bbox.centerY)
    }
}
