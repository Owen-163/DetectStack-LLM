package com.detectstack.llm.core.data.model

data class UserProfile(
    val id: String = "default_user",
    val name: String = "用户",
    val totalDetections: Int = 0,
    val healthyCount: Int = 0,
    val diseasedCount: Int = 0,
    val diseaseDistribution: Map<Disease, Int> = emptyMap(),
    val createdAt: Long = System.currentTimeMillis()
) {
    val detectionRate: Float
        get() = if (totalDetections == 0) 0f
        else diseasedCount.toFloat() / totalDetections

    val healthRate: Float
        get() = if (totalDetections == 0) 0f
        else healthyCount.toFloat() / totalDetections

    val mostFrequentDisease: Disease?
        get() = diseaseDistribution.maxByOrNull { it.value }?.key

    fun addDetection(isHealthy: Boolean, disease: Disease? = null): UserProfile {
        return copy(
            totalDetections = totalDetections + 1,
            healthyCount = if (isHealthy) healthyCount + 1 else healthyCount,
            diseasedCount = if (!isHealthy) diseasedCount + 1 else diseasedCount,
            diseaseDistribution = if (!isHealthy && disease != null) {
                diseaseDistribution + (disease to (diseaseDistribution[disease] ?: 0) + 1)
            } else {
                diseaseDistribution
            }
        )
    }

    fun removeDetection(isHealthy: Boolean, disease: Disease? = null): UserProfile {
        return copy(
            totalDetections = (totalDetections - 1).coerceAtLeast(0),
            healthyCount = if (isHealthy) (healthyCount - 1).coerceAtLeast(0) else healthyCount,
            diseasedCount = if (!isHealthy) (diseasedCount - 1).coerceAtLeast(0) else diseasedCount,
            diseaseDistribution = if (!isHealthy && disease != null) {
                val current = diseaseDistribution[disease] ?: 0
                if (current <= 1) diseaseDistribution - disease
                else diseaseDistribution + (disease to (current - 1))
            } else {
                diseaseDistribution
            }
        )
    }

    fun reset(): UserProfile {
        return copy(
            totalDetections = 0,
            healthyCount = 0,
            diseasedCount = 0,
            diseaseDistribution = emptyMap()
        )
    }
}
