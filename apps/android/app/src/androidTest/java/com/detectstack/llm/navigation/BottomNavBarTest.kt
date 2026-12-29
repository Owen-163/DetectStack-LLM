package com.detectstack.llm.navigation

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.detectstack.llm.core.util.TestComposeUtils.setContentWithTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class BottomNavBarTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun bottomNavBar_should_displayAllTabLabels() {
        var selectedTab = NavTab.DETECTION
        composeRule.setContentWithTheme {
            BottomNavBar(
                currentTab = selectedTab,
                onTabSelected = { selectedTab = it }
            )
        }
        composeRule.onNodeWithText("检测").assertIsDisplayed()
        composeRule.onNodeWithText("统计").assertIsDisplayed()
        composeRule.onNodeWithText("首页").assertIsDisplayed()
        composeRule.onNodeWithText("我的").assertIsDisplayed()
    }

    @Test
    fun bottomNavBar_should_callOnTabSelected_whenClicked() {
        var selectedTab = NavTab.PROFILE
        composeRule.setContentWithTheme {
            BottomNavBar(
                currentTab = selectedTab,
                onTabSelected = { selectedTab = it }
            )
        }
        composeRule.onNodeWithText("检测").performClick()
        assertEquals(NavTab.DETECTION, selectedTab)
    }

    @Test
    fun bottomNavBar_should_switchToStatisticsTab() {
        var selectedTab = NavTab.DETECTION
        composeRule.setContentWithTheme {
            BottomNavBar(
                currentTab = selectedTab,
                onTabSelected = { selectedTab = it }
            )
        }
        composeRule.onNodeWithText("统计").performClick()
        assertEquals(NavTab.STATISTICS, selectedTab)
    }

    @Test
    fun bottomNavBar_should_switchToEncyclopediaTab() {
        var selectedTab = NavTab.DETECTION
        composeRule.setContentWithTheme {
            BottomNavBar(
                currentTab = selectedTab,
                onTabSelected = { selectedTab = it }
            )
        }
        composeRule.onNodeWithText("首页").performClick()
        assertEquals(NavTab.ENCYCLOPEDIA, selectedTab)
    }

    @Test
    fun bottomNavBar_should_switchToProfileTab() {
        var selectedTab = NavTab.DETECTION
        composeRule.setContentWithTheme {
            BottomNavBar(
                currentTab = selectedTab,
                onTabSelected = { selectedTab = it }
            )
        }
        composeRule.onNodeWithText("我的").performClick()
        assertEquals(NavTab.PROFILE, selectedTab)
    }

    @Test
    fun navTab_should_haveCorrectTitles() {
        assertEquals("检测", NavTab.DETECTION.title)
        assertEquals("统计", NavTab.STATISTICS.title)
        assertEquals("首页", NavTab.ENCYCLOPEDIA.title)
        assertEquals("我的", NavTab.PROFILE.title)
    }

    @Test
    fun navTab_should_have4Entries() {
        assertEquals(4, NavTab.entries.size)
    }
}
