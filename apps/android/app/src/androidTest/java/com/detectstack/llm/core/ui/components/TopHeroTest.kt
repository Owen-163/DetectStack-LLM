package com.detectstack.llm.core.ui.components

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.detectstack.llm.core.util.TestComposeUtils.setContentWithTheme
import org.junit.Rule
import org.junit.Test

class TopHeroTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun topHero_should_displayTitle() {
        composeRule.setContentWithTheme {
            TopHero(title = "叶片检测", subtitle = "拍照或选择图片")
        }
        composeRule.onNodeWithText("叶片检测").assertIsDisplayed()
    }

    @Test
    fun topHero_should_displaySubtitle() {
        composeRule.setContentWithTheme {
            TopHero(title = "叶片检测", subtitle = "AI 智能识别病害")
        }
        composeRule.onNodeWithText("AI 智能识别病害").assertIsDisplayed()
    }

    @Test
    fun topHero_should_displayBothTitleAndSubtitle() {
        composeRule.setContentWithTheme {
            TopHero(title = "测试标题", subtitle = "测试副标题")
        }
        composeRule.onNodeWithText("测试标题").assertIsDisplayed()
        composeRule.onNodeWithText("测试副标题").assertIsDisplayed()
    }

    @Test
    fun topHero_should_handleEmptyStrings() {
        composeRule.setContentWithTheme {
            TopHero(title = "", subtitle = "")
        }
        // Should not crash with empty strings
    }
}
