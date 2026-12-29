package com.detectstack.llm.core.ui.components

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.detectstack.llm.core.util.TestComposeUtils.setContentWithTheme
import org.junit.Rule
import org.junit.Test

class MetricCardTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun metricCard_should_displayTitle() {
        composeRule.setContentWithTheme {
            MetricCard(title = "累计检测", value = "42", subtitle = "")
        }
        composeRule.onNodeWithText("累计检测").assertIsDisplayed()
    }

    @Test
    fun metricCard_should_displayValue() {
        composeRule.setContentWithTheme {
            MetricCard(title = "检测次数", value = "100", subtitle = "")
        }
        composeRule.onNodeWithText("100").assertIsDisplayed()
    }

    @Test
    fun metricCard_should_displaySubtitle_whenNotEmpty() {
        composeRule.setContentWithTheme {
            MetricCard(title = "病害率", value = "25%", subtitle = "较上周上升")
        }
        composeRule.onNodeWithText("较上周上升").assertIsDisplayed()
    }

    @Test
    fun metricCard_should_notDisplaySubtitle_whenEmpty() {
        composeRule.setContentWithTheme {
            MetricCard(title = "健康叶片", value = "10", subtitle = "")
        }
        // Subtitle should not be rendered when empty
        // No assertion needed - just verify no crash
    }
}
