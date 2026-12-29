package com.detectstack.llm.core.data.model

/**
 * 病害类型枚举，与原始项目 CLASS_CN 映射一致
 */
enum class Disease(val displayName: String, val colorHex: Long) {
    BLACK_ROT("黑腐病", 0xFFFF0000),
    DOWNEY_MILDEW("霜霉病", 0xFF0000FF),
    ESCA("褐斑病", 0xFFFFA500),
    LEAF_BLIGHT("叶枯病", 0xFF008000),
    HEALTHY("健康", 0xFF00FF00);

    companion object {
        private val nameMap = entries.associateBy { it.name }

        /**
         * 从英文 class 名（如 "Black_rot"）解析为枚举
         */
        fun fromClassName(className: String): Disease {
            return nameMap[className.replace("-", "_").uppercase()] ?: HEALTHY
        }
    }
}
