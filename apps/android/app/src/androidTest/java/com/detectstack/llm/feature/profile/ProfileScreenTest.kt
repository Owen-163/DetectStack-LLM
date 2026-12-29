package com.detectstack.llm.feature.profile

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.detectstack.llm.core.util.TestComposeUtils.setContentWithTheme
import org.junit.Rule
import org.junit.Test

class ProfileScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun profileScreen_should_displayTitle() {
        composeRule.setContentWithTheme {
            ProfileScreen()
        }
        composeRule.onNodeWithText("我的").assertIsDisplayed()
    }

    @Test
    fun profileScreen_should_displaySubtitle() {
        composeRule.setContentWithTheme {
            ProfileScreen()
        }
        composeRule.onNodeWithText("设置、历史记录、导出报告").assertIsDisplayed()
    }

    @Test
    fun profileScreen_should_displayHistoryMenuItem() {
        composeRule.setContentWithTheme {
            ProfileScreen()
        }
        composeRule.onNodeWithText("诊断历史").assertIsDisplayed()
    }

    @Test
    fun profileScreen_should_displayExportMenuItem() {
        composeRule.setContentWithTheme {
            ProfileScreen()
        }
        composeRule.onNodeWithText("导出报告").assertIsDisplayed()
    }

    @Test
    fun profileScreen_should_displaySettingsMenuItem() {
        composeRule.setContentWithTheme {
            ProfileScreen()
        }
        composeRule.onNodeWithText("设置").assertIsDisplayed()
    }

    @Test
    fun profileScreen_should_displayAboutMenuItem() {
        composeRule.setContentWithTheme {
            ProfileScreen()
        }
        composeRule.onNodeWithText("关于").assertIsDisplayed()
    }
}
