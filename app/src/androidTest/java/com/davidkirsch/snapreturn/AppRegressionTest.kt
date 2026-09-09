package com.davidkirsch.snapreturn

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
class AppRegressionTest {

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    @Before
    fun init() {
        hiltRule.inject()
    }

    @Test
    fun appStartsAndNavigatesToStorePolicies() {
        // App starts in Splash or Onboarding
        // Use waitUntil to check if either Onboarding or Home is displayed
        composeTestRule.waitUntil(timeoutMillis = 8000) {
            composeTestRule.onAllNodes(hasText("Next").or(hasText("Stores")).or(hasText("Got it!"))).fetchSemanticsNodes().isNotEmpty()
        }
        
        // Handle Onboarding Flow
        // Screen 1: "Next"
        var nextNode = composeTestRule.onAllNodes(hasText("Next"))
        if (nextNode.fetchSemanticsNodes().isNotEmpty()) {
            nextNode.onFirst().performClick()
            composeTestRule.waitForIdle()
        }

        // Screen 2: "Next"
        nextNode = composeTestRule.onAllNodes(hasText("Next"))
        if (nextNode.fetchSemanticsNodes().isNotEmpty()) {
            nextNode.onFirst().performClick()
            composeTestRule.waitForIdle()
        }

        // Screen Gesture: "Next"
        nextNode = composeTestRule.onAllNodes(hasText("Next"))
        if (nextNode.fetchSemanticsNodes().isNotEmpty()) {
            nextNode.onFirst().performClick()
            composeTestRule.waitForIdle()
        }

        // Screen 3: "Got it!"
        val gotItNode = composeTestRule.onAllNodes(hasText("Got it!"))
        if (gotItNode.fetchSemanticsNodes().isNotEmpty()) {
            gotItNode.onFirst().performClick()
            composeTestRule.waitForIdle()
        }

        // Wait for bottom nav bar to appear (has "Stores" tab)
        composeTestRule.waitUntil(timeoutMillis = 5000) {
            composeTestRule.onAllNodes(hasText("Stores")).fetchSemanticsNodes().isNotEmpty()
        }

        // Click on the "Stores" tab
        composeTestRule.onNodeWithText("Stores").performClick()

        // Verify that the StorePoliciesScreen is displayed by checking for the header text
        composeTestRule.waitUntil(timeoutMillis = 5000) {
            composeTestRule.onAllNodes(hasText("Instant return windows & rules")).fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithText("Instant return windows & rules").assertExists()

        // Perform a search in StorePoliciesScreen
        composeTestRule.onNodeWithText("Search stores...").performTextInput("Best Buy")

        // Wait a bit to ensure UI updates
        composeTestRule.waitForIdle()

        // The exact UI update is dependent on mock or real database. So we just ensure it doesn't crash
        // and that the search box contains "Best Buy"
        composeTestRule.onNodeWithText("Best Buy").assertExists()
    }
}
