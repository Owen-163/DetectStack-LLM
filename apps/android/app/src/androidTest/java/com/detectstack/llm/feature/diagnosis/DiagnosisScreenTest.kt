package com.detectstack.llm.feature.diagnosis

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.detectstack.llm.core.util.TestComposeUtils.setContentWithTheme
import org.junit.Rule
import org.junit.Test

class DiagnosisScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun diagnosisScreen_should_displayTitle() {
        composeRule.setContentWithTheme {
            DiagnosisScreen()
        }
        composeRule.onNodeWithText("AI 诊断").assertIsDisplayed()
    }

    @Test
    fun diagnosisScreen_should_displaySubtitle() {
        composeRule.setContentWithTheme {
            DiagnosisScreen()
        }
        composeRule.onNodeWithText("智能分析病害，生成防治建议").assertIsDisplayed()
    }

    @Test
    fun diagnosisScreen_should_displayDiseaseIdentificationCard() {
        composeRule.setContentWithTheme {
            DiagnosisScreen()
        }
        composeRule.onNodeWithText("病害识别").assertIsDisplayed()
    }

    @Test
    fun diagnosisScreen_should_displayCauseCard() {
        composeRule.setContentWithTheme {
            DiagnosisScreen()
        }
        composeRule.onNodeWithText("发病原因").assertIsDisplayed()
    }

    @Test
    fun diagnosisScreen_should_displayTreatmentCard() {
        composeRule.setContentWithTheme {
            DiagnosisScreen()
        }
        composeRule.onNodeWithText("救治措施").assertIsDisplayed()
    }

    @Test
    fun diagnosisScreen_should_displayPreventionCard() {
        composeRule.setContentWithTheme {
            DiagnosisScreen()
        }
        composeRule.onNodeWithText("预防建议").assertIsDisplayed()
    }
}
