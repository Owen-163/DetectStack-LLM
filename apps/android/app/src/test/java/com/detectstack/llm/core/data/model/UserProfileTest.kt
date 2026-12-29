package com.detectstack.llm.core.data.model

import com.detectstack.llm.core.util.MockData
import org.junit.Assert.*
import org.junit.Test

class UserProfileTest {

    @Test
    fun `default profile should have zero values`() {
        val profile = UserProfile()
        assertEquals("default_user", profile.id)
        assertEquals(0, profile.totalDetections)
        assertEquals(0, profile.healthyCount)
        assertEquals(0, profile.diseasedCount)
        assertTrue(profile.diseaseDistribution.isEmpty())
    }

    @Test
    fun `detectionRate should be 0 when no detections`() {
        val profile = UserProfile()
        assertEquals(0f, profile.detectionRate)
    }

    @Test
    fun `detectionRate should calculate correctly`() {
        val profile = MockData.createUserProfile(totalDetections = 10, diseasedCount = 4)
        assertEquals(0.4f, profile.detectionRate)
    }

    @Test
    fun `healthRate should be 0 when no detections`() {
        val profile = UserProfile()
        assertEquals(0f, profile.healthRate)
    }

    @Test
    fun `healthRate should calculate correctly`() {
        val profile = MockData.createUserProfile(totalDetections = 10, healthyCount = 6)
        assertEquals(0.6f, profile.healthRate)
    }

    @Test
    fun `mostFrequentDisease should return null when empty`() {
        assertNull(UserProfile().mostFrequentDisease)
    }

    @Test
    fun `mostFrequentDisease should return disease with highest count`() {
        val profile = MockData.createUserProfile(
            diseaseDistribution = mapOf(Disease.BLACK_ROT to 5, Disease.DOWNEY_MILDEW to 2, Disease.ESCA to 1)
        )
        assertEquals(Disease.BLACK_ROT, profile.mostFrequentDisease)
    }

    @Test
    fun `addDetection for healthy should increment healthyCount`() {
        val profile = MockData.createUserProfile()
        val updated = profile.addDetection(isHealthy = true)
        assertEquals(11, updated.totalDetections)
        assertEquals(7, updated.healthyCount)
    }

    @Test
    fun `addDetection for diseased should increment diseasedCount and distribution`() {
        val profile = MockData.createUserProfile()
        val updated = profile.addDetection(isHealthy = false, disease = Disease.ESCA)
        assertEquals(11, updated.totalDetections)
        assertEquals(5, updated.diseasedCount)
        assertEquals(2, updated.diseaseDistribution[Disease.ESCA])
    }

    @Test
    fun `removeDetection should decrement counts`() {
        val profile = MockData.createUserProfile(totalDetections = 10, healthyCount = 6, diseasedCount = 4)
        val updated = profile.removeDetection(isHealthy = true)
        assertEquals(9, updated.totalDetections)
        assertEquals(5, updated.healthyCount)
    }

    @Test
    fun `removeDetection should not go below 0`() {
        val profile = UserProfile(totalDetections = 0, healthyCount = 0)
        val updated = profile.removeDetection(isHealthy = true)
        assertEquals(0, updated.totalDetections)
        assertEquals(0, updated.healthyCount)
    }

    @Test
    fun `removeDetection should remove disease from distribution when count reaches 0`() {
        val profile = MockData.createUserProfile(diseaseDistribution = mapOf(Disease.ESCA to 1))
        val updated = profile.removeDetection(isHealthy = false, disease = Disease.ESCA)
        assertFalse(updated.diseaseDistribution.containsKey(Disease.ESCA))
    }

    @Test
    fun `reset should clear all counts`() {
        val profile = MockData.createUserProfile()
        val reset = profile.reset()
        assertEquals(0, reset.totalDetections)
        assertEquals(0, reset.healthyCount)
        assertTrue(reset.diseaseDistribution.isEmpty())
    }
}
