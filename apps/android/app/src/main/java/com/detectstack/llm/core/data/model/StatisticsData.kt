package com.detectstack.llm.core.data.model

data class StatisticsData(
    val totalDetections: Int = 0,
    val healthyCount: Int = 0,
    val diseasedCount: Int = 0,
    val diseaseDistribution: Map<Disease, Int> = emptyMap(),
    val detectionHistory: List<DailyStats> = emptyList()
) {
    val diseaseRate: Float
        get() = if (totalDetections == 0) 0f
        else diseasedCount.toFloat() / totalDetections * 100

    val healthRate: Float
        get() = if (totalDetections == 0) 0f
        else healthyCount.toFloat() / totalDetections * 100

    /** 高风险病害数量（黑腐病 + 霜霉病） */
    val warningCount: Int
        get() {
            val highRiskDiseases = setOf(Disease.BLACK_ROT, Disease.DOWNEY_MILDEW)
            return diseaseDistribution.filter { it.key in highRiskDiseases }.values.sum()
        }

    fun getTopDiseases(limit: Int = 3): List<Pair<Disease, Int>> {
        return diseaseDistribution.entries
            .sortedByDescending { it.value }
            .take(limit)
            .map { it.key to it.value }
    }

    fun getDiseasePercentage(category: Disease): Float {
        val count = diseaseDistribution[category] ?: 0
        return if (totalDetections == 0) 0f
        else count.toFloat() / totalDetections * 100
    }
}

data class DailyStats(
    val date: String,
    val detectionCount: Int,
    val healthyCount: Int,
    val diseasedCount: Int
) {
    val diseaseRate: Float
        get() = if (detectionCount == 0) 0f
        else diseasedCount.toFloat() / detectionCount * 100
}
