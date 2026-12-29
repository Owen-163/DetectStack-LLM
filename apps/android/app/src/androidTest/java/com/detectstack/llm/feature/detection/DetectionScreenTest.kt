package com.detectstack.llm.feature.detection

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.detectstack.llm.core.util.TestComposeUtils.setContentWithTheme
import org.junit.Rule
import org.junit.Test

class DetectionScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun detectionScreen_should_displayTitle() {
        composeRule.setContentWithTheme {
            DetectionScreen()
        }
        composeRule.onNodeWithText("使用指南").assertIsDisplayed()
    }

    @Test
    fun detectionScreen_should_displaySubtitle() {
        composeRule.setContentWithTheme {
            DetectionScreen()
        }
        composeRule.onNodeWithText("选择 AI 模型和诊断模式").assertIsDisplayed()
    }

    @Test
    fun detectionScreen_should_displayCameraButton() {
        composeRule.setContentWithTheme {
            DetectionScreen()
        }
        composeRule.onNodeWithText("打开摄像头").assertIsDisplayed()
    }

    @Test
    fun detectionScreen_should_displayGalleryButton() {
        composeRule.setContentWithTheme {
            DetectionScreen()
        }
        composeRule.onNodeWithText("从相册选择").assertIsDisplayed()
    }

    @Test
    fun detectionScreen_should_displayPlaceholderText() {
        composeRule.setContentWithTheme {
            DetectionScreen()
        }
        composeRule.onNodeWithText("点击下方按钮从相册选择叶片图片").assertIsDisplayed()
    }
}
