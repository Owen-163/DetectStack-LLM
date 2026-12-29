package com.detectstack.llm.core.data.model

import org.junit.Assert.*
import org.junit.Test

class ModelMappingTest {

    @Test
    fun `CLASS_CN should contain all 5 disease mappings`() {
        assertEquals(5, ModelMapping.CLASS_CN.size)
    }

    @Test
    fun `CLASS_CN should map Black_rot to 黑腐病`() {
        assertEquals("黑腐病", ModelMapping.CLASS_CN["Black_rot"])
    }

    @Test
    fun `CLASS_CN should map Downey_mildew to 霜霉病`() {
        assertEquals("霜霉病", ModelMapping.CLASS_CN["Downey_mildew"])
    }

    @Test
    fun `CLASS_CN should map Esca to 褐斑病`() {
        assertEquals("褐斑病", ModelMapping.CLASS_CN["Esca"])
    }

    @Test
    fun `CLASS_CN should map Leaf_blight to 叶枯病`() {
        assertEquals("叶枯病", ModelMapping.CLASS_CN["Leaf_blight"])
    }

    @Test
    fun `CLASS_CN should map Healthy to 健康`() {
        assertEquals("健康", ModelMapping.CLASS_CN["Healthy"])
    }

    @Test
    fun `MODULE_NAMES should contain 7 module names`() {
        assertEquals(7, ModelMapping.MODULE_NAMES.size)
    }

    @Test
    fun `MODULE_NAMES first should be 病害描述`() {
        assertEquals("病害描述", ModelMapping.MODULE_NAMES[0])
    }

    @Test
    fun `HEALTHY_MODULE_NAMES should contain 7 module names`() {
        assertEquals(7, ModelMapping.HEALTHY_MODULE_NAMES.size)
    }

    @Test
    fun `DISEASE_INFO should have entries for all diseases except Healthy`() {
        assertEquals(4, ModelMapping.DISEASE_INFO.size)
        assertNotNull(ModelMapping.DISEASE_INFO["Black_rot"])
        assertNotNull(ModelMapping.DISEASE_INFO["Downey_mildew"])
        assertNotNull(ModelMapping.DISEASE_INFO["Esca"])
        assertNotNull(ModelMapping.DISEASE_INFO["Leaf_blight"])
    }

    @Test
    fun `DISEASE_DESCRIPTION should have entries for all diseases except Healthy`() {
        assertEquals(4, ModelMapping.DISEASE_DESCRIPTION.size)
    }

    @Test
    fun `MODEL_INPUT_SIZE should be 640`() {
        assertEquals(640, ModelMapping.MODEL_INPUT_SIZE)
    }

    @Test
    fun `DEFAULT_CONF should be 0_9`() {
        assertEquals(0.9f, ModelMapping.DEFAULT_CONF)
    }

    @Test
    fun `DEFAULT_IOU should be 0_45`() {
        assertEquals(0.45f, ModelMapping.DEFAULT_IOU)
    }
}
