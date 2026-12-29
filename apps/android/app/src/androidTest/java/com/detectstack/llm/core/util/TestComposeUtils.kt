package com.detectstack.llm.core.util

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import com.detectstack.llm.core.ui.theme.DetectStackTheme

/**
 * Compose UI 测试工具
 */
object TestComposeUtils {

    /**
     * 使用应用主题设置 Compose 内容
     */
    fun ComposeContentTestRule.setContentWithTheme(
        content: @Composable () -> Unit
    ) {
        setContent {
            DetectStackTheme(darkTheme = false, dynamicColor = false) {
                content()
            }
        }
    }
}
