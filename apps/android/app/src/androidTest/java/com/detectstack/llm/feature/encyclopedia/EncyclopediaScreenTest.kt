package com.detectstack.llm.feature.encyclopedia

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.detectstack.llm.core.util.TestComposeUtils.setContentWithTheme
import org.junit.Rule
import org.junit.Test

class EncyclopediaScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun encyclopediaScreen_should_displayTitle() {
        composeRule.setContentWithTheme {
            EncyclopediaScreen()
        }
        composeRule.onNodeWithText("病害图鉴").assertIsDisplayed()
    }

    @Test
    fun encyclopediaScreen_should_displaySubtitle() {
        composeRule.setContentWithTheme {
            EncyclopediaScreen()
        }
        composeRule.onNodeWithText("常见黄瓜病害百科知识").assertIsDisplayed()
    }

    @Test
    fun encyclopediaScreen_should_displayBlackSpot() {
        composeRule.setContentWithTheme {
            EncyclopediaScreen()
        }
        composeRule.onNodeWithText("褐斑病").assertIsDisplayed()
    }

    @Test
    fun encyclopediaScreen_should_displayDownyMildew() {
        composeRule.setContentWithTheme {
            EncyclopediaScreen()
        }
        composeRule.onNodeWithText("霜霉病").assertIsDisplayed()
    }

    @Test
    fun encyclopediaScreen_should_displayBlackRot() {
        composeRule.setContentWithTheme {
            EncyclopediaScreen()
        }
        composeRule.onNodeWithText("黑腐病").assertIsDisplayed()
    }

    @Test
    fun encyclopediaScreen_should_displayLeafBlight() {
        composeRule.setContentWithTheme {
            EncyclopediaScreen()
        }
        composeRule.onNodeWithText("叶枯病").assertIsDisplayed()
    }

    @Test
    fun encyclopediaScreen_should_displayPowderyMildew() {
        composeRule.setContentWithTheme {
            EncyclopediaScreen()
        }
        composeRule.onNodeWithText("白粉病").assertIsDisplayed()
    }

    @Test
    fun encyclopediaScreen_should_displayAngularLeafSpot() {
        composeRule.setContentWithTheme {
            EncyclopediaScreen()
        }
        composeRule.onNodeWithText("角斑病").assertIsDisplayed()
    }
}
