package com.detectstack.llm.core.data.model

import com.google.gson.annotations.SerializedName

/**
 * 单个检测结果，对应原始项目中 perform_detection 返回的 dict
 *
 * 原始 Python 代码:
 *   { 'class': class_name, 'confidence': conf_val, 'box': xyxy.tolist() }
 */
data class Detection(
    @SerializedName("class") val className: String,
    @SerializedName("confidence") val confidence: Float,
    @SerializedName("box") val box: List<Float>? = null
) {
    /** 中文病害名 */
    val displayName: String
        get() = when (className) {
            "Black_rot" -> "黑腐病"
            "Downey_mildew" -> "霜霉病"
            "Esca" -> "褐斑病"
            "Leaf_blight" -> "叶枯病"
            "Healthy" -> "健康"
            else -> className
        }

    val isLeafLabel: Boolean get() = className in ModelMapping.CLASS_CN

    /** 是否为健康叶片 */
    val isHealthy: Boolean get() = className == "Healthy"

    /** 严重程度标签 */
    val severity: String
        get() = when {
            confidence >= 0.9f -> "高"
            confidence >= 0.7f -> "中"
            else -> "低"
        }

    /** 严重程度对应的颜色（用于 UI 展示） */
    val severityColorHex: Long
        get() = when {
            confidence >= 0.9f -> 0xFFEF4444  // 红色 - 高风险
            confidence >= 0.7f -> 0xFFF59E0B  // 橙色 - 中风险
            else -> 0xFF22C55E               // 绿色 - 低风险
        }

    /** 转换为 BoundingBox 对象（如果 box 字段存在） */
    fun toBoundingBox(): BoundingBox? {
        val b = box ?: return null
        if (b.size < 4) return null
        return BoundingBox(b[0], b[1], b[2], b[3])
    }
}
