package com.detectstack.llm.feature.statistics

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.detectstack.llm.core.util.TestComposeUtils.setContentWithTheme
import org.junit.Rule
import org.junit.Test

class StatisticsScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun statisticsScreen_should_displayTitle() {
        composeRule.setContentWithTheme {
            StatisticsScreen()
        }
        composeRule.onNodeWithText("数据统计").assertIsDisplayed()
    }

    @Test
    fun statisticsScreen_should_displaySubtitle() {
        composeRule.setContentWithTheme {
            StatisticsScreen()
        }
        composeRule.onNodeWithText("病害分布趋势分析").assertIsDisplayed()
    }

    @Test
    fun statisticsScreen_should_displayTotalDetectionsCard() {
        composeRule.setContentWithTheme {
            StatisticsScreen()
        }
        composeRule.onNodeWithText("累计检测").assertIsDisplayed()
    }

    @Test
    fun statisticsScreen_should_displayDiseaseRateCard() {
        composeRule.setContentWithTheme {
            StatisticsScreen()
        }
        composeRule.onNodeWithText("病害率").assertIsDisplayed()
    }

    @Test
    fun statisticsScreen_should_displayHealthyLeavesCard() {
        composeRule.setContentWithTheme {
            StatisticsScreen()
        }
        composeRule.onNodeWithText("健康叶片").assertIsDisplayed()
    }

    @Test
    fun statisticsScreen_should_displayWarningCard() {
        composeRule.setContentWithTheme {
            StatisticsScreen()
        }
        composeRule.onNodeWithText("风险预警").assertIsDisplayed()
    }

    @Test
    fun statisticsScreen_should_displayChartPlaceholder() {
        composeRule.setContentWithTheme {
            StatisticsScreen()
        }
        composeRule.onNodeWithText("病害分布").assertIsDisplayed()
    }
}
