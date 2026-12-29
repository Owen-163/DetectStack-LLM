package com.detectstack.llm.core.data.model

import org.junit.Assert.*
import org.junit.Test

class DiseaseTest {

    @Test
    fun `fromClassName with underscore format should match correctly`() {
        assertEquals(Disease.BLACK_ROT, Disease.fromClassName("Black_rot"))
        assertEquals(Disease.DOWNEY_MILDEW, Disease.fromClassName("Downey_mildew"))
        assertEquals(Disease.ESCA, Disease.fromClassName("Esca"))
        assertEquals(Disease.LEAF_BLIGHT, Disease.fromClassName("Leaf_blight"))
        assertEquals(Disease.HEALTHY, Disease.fromClassName("Healthy"))
    }

    @Test
    fun `fromClassName with hyphen format should convert to underscore`() {
        assertEquals(Disease.BLACK_ROT, Disease.fromClassName("Black-rot"))
        assertEquals(Disease.DOWNEY_MILDEW, Disease.fromClassName("Downey-mildew"))
        assertEquals(Disease.LEAF_BLIGHT, Disease.fromClassName("Leaf-blight"))
    }

    @Test
    fun `fromClassName should be case insensitive`() {
        assertEquals(Disease.BLACK_ROT, Disease.fromClassName("black_rot"))
        assertEquals(Disease.BLACK_ROT, Disease.fromClassName("BLACK_ROT"))
        assertEquals(Disease.HEALTHY, Disease.fromClassName("healthy"))
    }

    @Test
    fun `fromClassName with unknown class should return HEALTHY`() {
        assertEquals(Disease.HEALTHY, Disease.fromClassName("UnknownDisease"))
        assertEquals(Disease.HEALTHY, Disease.fromClassName(""))
    }

    @Test
    fun `displayName should be correct Chinese name`() {
        assertEquals("黑腐病", Disease.BLACK_ROT.displayName)
        assertEquals("霜霉病", Disease.DOWNEY_MILDEW.displayName)
        assertEquals("褐斑病", Disease.ESCA.displayName)
        assertEquals("叶枯病", Disease.LEAF_BLIGHT.displayName)
        assertEquals("健康", Disease.HEALTHY.displayName)
    }

    @Test
    fun `colorHex should be valid color values`() {
        assertEquals(0xFFFF0000L, Disease.BLACK_ROT.colorHex)
        assertEquals(0xFF0000FFL, Disease.DOWNEY_MILDEW.colorHex)
        assertEquals(0xFFFFA500L, Disease.ESCA.colorHex)
        assertEquals(0xFF008000L, Disease.LEAF_BLIGHT.colorHex)
        assertEquals(0xFF00FF00L, Disease.HEALTHY.colorHex)
    }

    @Test
    fun `all entries should have 5 values`() {
        assertEquals(5, Disease.entries.size)
    }
}
