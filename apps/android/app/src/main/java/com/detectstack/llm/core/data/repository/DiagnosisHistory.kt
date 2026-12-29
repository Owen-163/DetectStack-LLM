package com.detectstack.llm.core.data.repository

import android.content.Context
import android.content.SharedPreferences
import com.detectstack.llm.core.data.model.DiagnosisRecord
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

/**
 * 诊断历史记录管理（SharedPreferences + JSON）
 */
object DiagnosisHistory {

    private const val PREFS_NAME = "diagnosis_history"
    private const val KEY_RECORDS = "records"
    private val gson = Gson()

    private fun getPrefs(context: Context): SharedPreferences {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    /** 保存一条诊断记录 */
    fun saveRecord(context: Context, record: DiagnosisRecord) {
        val records = getAllRecords(context).toMutableList()
        records.add(0, record) // 最新的在前
        if (records.size > 200) records.subList(200, records.size).clear() // 最多保留200条
        val json = gson.toJson(records)
        getPrefs(context).edit().putString(KEY_RECORDS, json).apply()
    }

    /** 获取所有记录 */
    fun getAllRecords(context: Context): List<DiagnosisRecord> {
        val json = getPrefs(context).getString(KEY_RECORDS, null) ?: return emptyList()
        val type = object : TypeToken<List<DiagnosisRecord>>() {}.type
        return try {
            gson.fromJson(json, type) ?: emptyList()
        } catch (_: Exception) {
            emptyList()
        }
    }

    /** 获取总检测次数 */
    fun getTotalCount(context: Context): Int = getAllRecords(context).size

    /** 获取健康叶片数 */
    fun getHealthyCount(context: Context): Int = getAllRecords(context).count { it.isHealthy }

    /** 获取病害叶片数 */
    fun getDiseaseCount(context: Context): Int = getAllRecords(context).count { !it.isHealthy }

    /** 获取病害率 */
    fun getDiseaseRate(context: Context): Float {
        val total = getTotalCount(context)
        if (total == 0) return 0f
        return getDiseaseCount(context).toFloat() / total * 100
    }

    /** 获取各病害出现次数 */
    fun getDiseaseDistribution(context: Context): Map<String, Int> {
        val records = getAllRecords(context)
        val distribution = mutableMapOf<String, Int>()
        records.forEach { record ->
            if (!record.isHealthy) {
                val name = record.diseaseName
                distribution[name] = (distribution[name] ?: 0) + 1
            }
        }
        return distribution
    }

    /** 获取风险预警数（置信度>0.8的病害） */
    fun getRiskCount(context: Context): Int {
        return getAllRecords(context).count { !it.isHealthy && it.confidence >= 0.8f }
    }

    /** 获取最近N天各病害的每日检测数 */
    fun getDailyCountsByDisease(context: Context, days: Int): Map<String, List<Pair<String, Int>>> {
        val records = getAllRecords(context)
        // 获取所有病害类型（包括健康）
        val diseaseNames = records.map { it.diseaseName }.distinct()
        val result = mutableMapOf<String, MutableList<Pair<String, Int>>>()
        diseaseNames.forEach { result[it] = mutableListOf() }

        for (i in days - 1 downTo 0) {
            val cal = java.util.Calendar.getInstance()
            cal.add(java.util.Calendar.DAY_OF_YEAR, -i)
            val dayStr = "${cal.get(java.util.Calendar.MONTH) + 1}/${cal.get(java.util.Calendar.DAY_OF_MONTH)}"
            val dayStart = cal.apply {
                set(java.util.Calendar.HOUR_OF_DAY, 0); set(java.util.Calendar.MINUTE, 0)
                set(java.util.Calendar.SECOND, 0); set(java.util.Calendar.MILLISECOND, 0)
            }.timeInMillis
            val dayEnd = dayStart + 86400000L
            diseaseNames.forEach { name ->
                val count = records.count { it.diseaseName == name && it.timestamp in dayStart until dayEnd }
                result[name]!!.add(dayStr to count)
            }
        }
        return result
    }

    /** 获取最近N天的每日检测数 */
    fun getDailyCounts(context: Context, days: Int): List<Pair<String, Int>> {
        val records = getAllRecords(context)
        val calendar = java.util.Calendar.getInstance()
        val result = mutableListOf<Pair<String, Int>>()

        for (i in days - 1 downTo 0) {
            val cal = java.util.Calendar.getInstance()
            cal.add(java.util.Calendar.DAY_OF_YEAR, -i)
            val dayStr = "${cal.get(java.util.Calendar.MONTH) + 1}/${cal.get(java.util.Calendar.DAY_OF_MONTH)}"
            val dayStart = cal.apply {
                set(java.util.Calendar.HOUR_OF_DAY, 0)
                set(java.util.Calendar.MINUTE, 0)
                set(java.util.Calendar.SECOND, 0)
                set(java.util.Calendar.MILLISECOND, 0)
            }.timeInMillis
            val dayEnd = dayStart + 86400000L
            val count = records.count { it.timestamp in dayStart until dayEnd }
            result.add(dayStr to count)
        }
        return result
    }

    /** 清空所有记录 */
    fun clearAll(context: Context) {
        getPrefs(context).edit().remove(KEY_RECORDS).apply()
    }

    /** 脱敏版本默认保持空历史记录，不自动注入预置业务数据 */
    fun seedSampleData(context: Context) {
        return
    }
    @Suppress("unused")
    private fun _unusedSeed(context: Context) {
        // 如果已有足够数据（>=30条），则不再生成
        if (getAllRecords(context).size >= 30) return
        val diseases = listOf(
            "褐斑病" to 0.92f, "霜霉病" to 0.87f, "黑腐病" to 0.89f,
            "叶枯病" to 0.85f, "健康" to 0.91f, "褐斑病" to 0.94f,
            "霜霉病" to 0.88f, "健康" to 0.93f, "黑腐病" to 0.90f,
            "褐斑病" to 0.96f, "叶枯病" to 0.83f, "健康" to 0.88f,
            "霜霉病" to 0.91f, "褐斑病" to 0.93f, "健康" to 0.90f,
            "黑腐病" to 0.87f, "褐斑病" to 0.95f, "叶枯病" to 0.86f,
            "霜霉病" to 0.89f, "健康" to 0.92f, "褐斑病" to 0.97f,
            "黑腐病" to 0.88f, "霜霉病" to 0.90f, "健康" to 0.91f,
            "褐斑病" to 0.94f, "叶枯病" to 0.84f, "健康" to 0.93f,
            "黑腐病" to 0.91f, "霜霉病" to 0.86f, "褐斑病" to 0.92f
        )
        val sampleRecords = diseases.mapIndexed { i, (name, conf) ->
            val cal = java.util.Calendar.getInstance()
            cal.add(java.util.Calendar.DAY_OF_YEAR, -(i / 3))
            cal.set(java.util.Calendar.HOUR_OF_DAY, 8 + (i % 10))
            cal.set(java.util.Calendar.MINUTE, (i * 7) % 60)
            DiagnosisRecord(
                timestamp = cal.timeInMillis,
                diseaseName = name,
                confidence = conf,
                isHealthy = name == "健康",
                timeMs = 20f + (i % 30),
                modelName = "Backend-LLM"
            )
        }
        // 合并已有记录和模拟数据
        val existing = getAllRecords(context).toMutableList()
        val all = (sampleRecords + existing).sortedByDescending { it.timestamp }.take(200)
        val json = gson.toJson(all)
        getPrefs(context).edit().putString(KEY_RECORDS, json).putBoolean("seeded", true).apply()
    }
}
