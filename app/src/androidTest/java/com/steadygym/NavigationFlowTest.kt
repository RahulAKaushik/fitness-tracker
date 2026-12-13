package com.steadygym

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.steadygym.data.RestTimer
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Pages opened above the tabs (an exercise, a library entry, one of its saved entries, a past workout, the day
 * editor) form a back stack. These tests walk the routes where pages stack or where Back has to land on the right
 * page, and check that the bottom bar is only there when no page is open.
 */
@RunWith(AndroidJUnit4::class)
class NavigationFlowTest {
    @get:Rule val compose = createEmptyComposeRule()
    private fun app() = ApplicationProvider.getApplicationContext<GymApplication>()
    private fun launch(seed: (GymApplication) -> Unit = {}): ActivityScenario<MainActivity> {
        RestTimer(app()).cancel(); app().repository.close(); app().deleteDatabase("steady-gym.db")
        seed(app())
        return ActivityScenario.launch(MainActivity::class.java)
    }
    private fun ready() { compose.waitUntil(15000) { compose.onAllNodesWithText("Mon").fetchSemanticsNodes().isNotEmpty() } }
    private fun assertTabsShowing() = compose.onAllNodesWithText("History").assertCountEquals(1)
    private fun assertNoTabs() = compose.onAllNodesWithText("History").assertCountEquals(0)

    @Test fun closingTheEditorOpenedFromALibraryEntryReturnsToThatEntry() {
        launch().use {
            ready()
            compose.onNodeWithText("Exercises").performClick()
            compose.onNodeWithText("All exercises").performClick()
            compose.onNodeWithText("Search name or alias").performTextInput("Goblet")
            Espresso.closeSoftKeyboard()
            compose.onAllNodes(hasText("Goblet Squat") and hasAnyAncestor(hasTestTag("catalogList"))).onFirst().performClick()
            compose.onNodeWithText("Add to a workout day").performClick()
            compose.onNodeWithText("Sunday", substring = false).performClick()
            assertNoTabs()
            compose.onNodeWithText("Cancel").performClick()               // the targets dialog the library offers first
            compose.onNodeWithContentDescription("Close day editor").performClick()
            // The editor sat on top of the entry, so the entry is what shows again, not the library list.
            compose.onNodeWithText("Add to a workout day").assertExists()
            assertNoTabs()
            compose.onNodeWithContentDescription("Back").performClick()
            compose.onNodeWithText("Search name or alias").assertExists()
            assertTabsShowing()
        }
    }

    @Test fun aSavedEntryBacksOutOneStepAtATime() {
        launch().use {
            ready()
            compose.onNodeWithText("Exercises").performClick()
            compose.onNodeWithText("Search name or alias").performTextInput("Machine chest press")
            Espresso.closeSoftKeyboard()
            compose.onAllNodes(hasText("Machine chest press", substring = true) and hasAnyAncestor(hasTestTag("catalogList"))).onFirst().performClick()
            compose.onNodeWithText("Your saved entries").assertExists()
            compose.onNodeWithText("Machine chest press · 0 sets").performClick()
            compose.onNodeWithText("My machines").assertExists()          // the exercise page, opened from the library
            assertNoTabs()
            compose.onNodeWithContentDescription("Back").performClick()
            compose.onNodeWithText("Your saved entries").assertExists()   // one step back: the library entry
            compose.onAllNodesWithText("My machines").assertCountEquals(0)
            assertNoTabs()
            compose.onNodeWithContentDescription("Back").performClick()
            compose.onNodeWithText("Search name or alias").assertExists() // and then the list with its tabs
            assertTabsShowing()
        }
    }

    @Test fun aPastWorkoutPageSurvivesRecreationAndBackShowsHistoryAgain() {
        launch { app ->
            val repository = app.repository
            val session = repository.start("monday")
            repository.saveSet(session, "machine_chest_press", "Machine chest press", "machine_chest_press", null, 20.0, 10)
            repository.finish(session)
        }.use { scenario ->
            ready()
            compose.onNodeWithText("History").performClick()
            compose.onNodeWithText("Chest + Triceps A").performClick()
            compose.onNodeWithText("Workout details").assertExists()
            assertNoTabs()
            scenario.recreate()
            compose.waitUntil(15000) { compose.onAllNodesWithText("Workout details").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("Machine chest press").assertExists()
            compose.onNodeWithContentDescription("Back").performClick()
            compose.onNodeWithText("YOUR TRAINING LOG").assertExists()   // page eyebrows are shown in capitals
            assertTabsShowing()
        }
    }
}
