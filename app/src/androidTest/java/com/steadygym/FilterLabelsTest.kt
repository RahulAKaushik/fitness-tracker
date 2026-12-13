package com.steadygym

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.steadygym.data.RestTimer
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The library scopes, the "All equipment" / "All muscles" entries and the backup reminder's "Off" are shown through
 * string resources but are still looked up by their English key. These tests check both halves: the label is what
 * the person sees, and choosing it still does what the key says.
 */
@RunWith(AndroidJUnit4::class)
class FilterLabelsTest {
    @get:Rule val compose = createEmptyComposeRule()
    private fun app() = ApplicationProvider.getApplicationContext<GymApplication>()
    private fun launch(): ActivityScenario<MainActivity> {
        RestTimer(app()).cancel(); app().repository.close(); app().deleteDatabase("steady-gym.db")
        return ActivityScenario.launch(MainActivity::class.java)
    }
    private fun ready() { compose.waitUntil(15000) { compose.onAllNodesWithText("Mon").fetchSemanticsNodes().isNotEmpty() } }

    @Test fun libraryScopesAndFiltersShowTheirLabelsAndStillSwitchTheResultLine() {
        launch().use {
            ready()
            compose.onNodeWithText("Exercises").performClick()
            listOf("My exercises", "All exercises", "Scheduled", "Previously done", "All equipment", "All muscles").forEach {
                compose.onNodeWithText(it).assertExists()
            }
            // "My exercises" is the starting scope, so the result line describes it.
            compose.onNodeWithText("scheduled, previously done or custom", substring = true).assertExists()
            compose.onNodeWithText("All exercises").performClick()
            compose.onNodeWithText("aliases included in search", substring = true).assertExists()
            compose.onAllNodesWithText("scheduled, previously done or custom", substring = true).assertCountEquals(0)
            // The filter button and its first menu entry both read "All equipment"; picking it keeps the default.
            compose.onNodeWithText("All equipment").performClick()
            compose.onAllNodesWithText("All equipment").assertCountEquals(2)
            compose.onAllNodesWithText("All equipment")[1].performClick()
            compose.onAllNodesWithText("All equipment").assertCountEquals(1)
        }
    }

    @Test fun backupReminderShowsOffAndStillStoresTheChosenNumber() {
        launch().use {
            ready()
            compose.onNodeWithText("Plan").performClick()
            compose.onNodeWithTag("planList").performScrollToNode(hasText("Remind me to back up after completed sessions"))
            // A fresh install reminds after 5 sessions, so the control starts on "5".
            assertEquals(5, app().repository.read().preferences.reminderSessions)
            compose.onNodeWithText("5").performScrollTo().performClick()
            compose.onNodeWithText("Off").performClick()          // the label of the key "Off", stored as 0
            compose.waitUntil(15000) { app().repository.read().preferences.reminderSessions == 0 }
            compose.onNodeWithText("Off").performScrollTo().assertExists()
            compose.onNodeWithText("Off").performClick()
            compose.onNodeWithText("10").performClick()
            compose.waitUntil(15000) { app().repository.read().preferences.reminderSessions == 10 }
            compose.onNodeWithText("10").assertExists()
            compose.onAllNodesWithText("Off").assertCountEquals(0)
        }
    }
}
