package com.detectstack.llm.core.data.model

import com.detectstack.llm.core.util.MockData
import org.junit.Assert.*
import org.junit.Test

class StatisticsDataTest {

    @Test
    fun `default StatisticsData should have zero values`() {
        val stats = StatisticsData()
        assertEquals(0, stats.totalDetections)
        assertEquals(0f, stats.diseaseRate)
        assertEquals(0f, stats.healthRate)
        assertEquals(0, stats.warningCount)
    }

    @Test
    fun `diseaseRate should calculate percentage correctly`() {
        val stats = MockData.createStatisticsData(
            totalDetections = 20,
            diseasedCount = 8
        )
        assertEquals(40f, stats.diseaseRate, 0.01f)
    }

    @Test
    fun `healthRate should calculate percentage correctly`() {
        val stats = MockData.createStatisticsData(
            totalDetections = 20,
            healthyCount = 12
        )
        assertEquals(60f, stats.healthRate, 0.01f)
    }

    @Test
    fun `warningCount should sum high-risk diseases (BLACK_ROT and DOWNEY_MILDEW)`() {
        val stats = MockData.createStatisticsData(
            diseaseDistribution = mapOf(
                Disease.BLACK_ROT to 3,
                Disease.DOWNEY_MILDEW to 2,
                Disease.ESCA to 5,
                Disease.LEAF_BLIGHT to 1
            )
        )
        assertEquals(5, stats.warningCount)
    }

    @Test
    fun `warningCount should be 0 when no high-risk diseases`() {
        val stats = MockData.createStatisticsData(
            diseaseDistribution = mapOf(
                Disease.ESCA to 3,
                Disease.LEAF_BLIGHT to 2
            )
        )
        assertEquals(0, stats.warningCount)
    }

    @Test
    fun `getTopDiseases should return top N diseases by count`() {
        val stats = MockData.createStatisticsData(
            diseaseDistribution = mapOf(
                Disease.BLACK_ROT to 5,
                Disease.ESCA to 3,
                Disease.DOWNEY_MILDEW to 4,
                Disease.LEAF_BLIGHT to 1
            )
        )
        val top2 = stats.getTopDiseases(limit = 2)
        assertEquals(2, top2.size)
        assertEquals(Disease.BLACK_ROT, top2[0].first)
        assertEquals(Disease.DOWNEY_MILDEW, top2[1].first)
    }

    @Test
    fun `getTopDiseases with limit larger than distribution should return all`() {
        val stats = MockData.createStatisticsData(
            diseaseDistribution = mapOf(Disease.ESCA to 1)
        )
        val top = stats.getTopDiseases(limit = 10)
        assertEquals(1, top.size)
    }

    @Test
    fun `getDiseasePercentage should calculate correctly`() {
        val stats = MockData.createStatisticsData(
            totalDetections = 20,
            diseaseDistribution = mapOf(Disease.BLACK_ROT to 3)
        )
        assertEquals(15f, stats.getDiseasePercentage(Disease.BLACK_ROT), 0.01f)
    }

    @Test
    fun `getDiseasePercentage should return 0 for disease not in distribution`() {
        val stats = MockData.createStatisticsData()
        assertEquals(0f, stats.getDiseasePercentage(Disease.HEALTHY))
    }

    @Test
    fun `getDiseasePercentage should return 0 when totalDetections is 0`() {
        val stats = StatisticsData(
            totalDetections = 0,
            diseaseDistribution = mapOf(Disease.BLACK_ROT to 5)
        )
        assertEquals(0f, stats.getDiseasePercentage(Disease.BLACK_ROT))
    }

    @Test
    fun `detectionHistory should be stored correctly`() {
        val stats = MockData.createStatisticsData()
        assertEquals(3, stats.detectionHistory.size)
        assertEquals("2026-06-01", stats.detectionHistory[0].date)
    }
}

class DailyStatsTest {

    @Test
    fun `diseaseRate should calculate correctly`() {
        val daily = DailyStats(
            date = "2026-06-01",
            detectionCount = 10,
            healthyCount = 6,
            diseasedCount = 4
        )
        assertEquals(40f, daily.diseaseRate, 0.01f)
    }

    @Test
    fun `diseaseRate should be 0 when detectionCount is 0`() {
        val daily = DailyStats(
            date = "2026-06-01",
            detectionCount = 0,
            healthyCount = 0,
            diseasedCount = 0
        )
        assertEquals(0f, daily.diseaseRate)
    }
}
