package com.detectstack.llm.core.data.model

/**
 * 诊断模式枚举
 *
 * 对应原始 agent.py 中的 mode 参数:
 *   - quick: 快速诊断，每个模块 1~2 句话概括，max_tokens=4000
 *   - detailed: 仔细诊断，充分展开说明，max_tokens=8000
 */
enum class DiagnosisMode(val apiValue: String, val displayName: String, val description: String) {
    QUICK("quick", "快速诊断", "每个模块 1~2 句话概括，适合快速查看"),
    DETAILED("detailed", "仔细诊断", "充分展开说明，适合详细了解防治方案");

    /** 对应 AI 的 max_tokens */
    val maxTokens: Int
        get() = when (this) {
            QUICK -> 4000
            DETAILED -> 8000
        }
}
