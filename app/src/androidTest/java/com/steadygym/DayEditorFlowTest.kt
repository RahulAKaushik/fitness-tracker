package com.steadygym

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DayEditorFlowTest {
    @get:Rule val compose = createEmptyComposeRule()
    private fun app() = ApplicationProvider.getApplicationContext<GymApplication>()
    private fun launch(): ActivityScenario<MainActivity> {
        app().repository.close(); app().deleteDatabase("steady-gym.db")
        return ActivityScenario.launch(MainActivity::class.java)
    }
    /**
     * Wait until the workouts have loaded. The bottom navigation (including its "Exercises" tab) is
     * already visible on the loading screen, so waiting on a tab label is not enough: tapping it
     * early shows nothing to search yet. The day chips only exist once the state has loaded.
     */
    private fun ready() { compose.waitUntil(15000) { compose.onAllNodesWithText("Mon").fetchSemanticsNodes().isNotEmpty() } }
    @Test fun replaceFromCatalogReorderAndSwapDayWithDraftSurvivingRecreation() {
        launch().use { scenario ->
            ready()
            compose.onNodeWithText("Mon").performClick()
            compose.onNodeWithText("Edit workout / move day").performClick()
            compose.onNodeWithTag("dayEditorList").performScrollToNode(hasText("Replace"))
            compose.onAllNodesWithText("Replace").onFirst().performClick()
            compose.onNodeWithText("All exercises").performClick()
            compose.onNodeWithText("Search name or alias").performTextInput("Goblet Squat")
            Espresso.closeSoftKeyboard()
            compose.onNode(hasText("Goblet Squat") and hasAnyAncestor(hasTestTag("catalogList"))).performClick()
            compose.onNodeWithText("Working sets").performTextReplacement("3")
            compose.onNodeWithText("Use these targets").performClick()
            compose.onNodeWithTag("dayEditorList").performScrollToNode(hasContentDescription("Move Goblet Squat down"))
            compose.onNodeWithContentDescription("Move Goblet Squat down").performClick()
            scenario.recreate()
            compose.waitUntil(15000) { compose.onAllNodesWithTag("dayEditorList").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithTag("dayEditorList").performScrollToNode(hasText("2. Goblet Squat"))
            compose.onNodeWithText("2. Goblet Squat").assertExists()
            screenshot("day-editor")
            compose.onNodeWithTag("dayEditorList").performScrollToIndex(0)
            compose.onNodeWithText("Monday", substring = false).performClick()
            compose.onNodeWithText("Tuesday", substring = false).performClick()
            compose.onNodeWithText("Swap with Back + Biceps A. That workout moves to Monday.").assertExists()
            compose.onNodeWithText("Save day").performClick()
            compose.waitUntil(15000) { app().repository.read().plan.workouts.first { it.day == "monday" }.label == "Back + Biceps A" }
            val tue = app().repository.read().plan.workouts.first { it.day == "tuesday" }
            assertEquals("Goblet Squat", tue.exercises[1].name)
            assertEquals(3, tue.exercises[1].prescription.sets)
            compose.onNodeWithText("Exercises").performClick()
            compose.onNodeWithText("Search name or alias").performTextInput("Goblet")
            Espresso.closeSoftKeyboard()
            compose.onNodeWithText("Goblet Squat", substring = false).assertExists()
            screenshot("my-exercises")
        }
    }
    @Test fun aliasesSearchOutsideOriginalPlanAndCancelLeaveRoutineUntouched() {
        launch().use {
            ready()
            val raw = app().repository.read().plan.raw
            compose.onNodeWithText("Exercises").performClick()
            compose.onNodeWithText("Search name or alias").performTextInput("incline db bench press")
            Espresso.closeSoftKeyboard()
            compose.onNodeWithText("Incline dumbbell press", substring = false).assertExists()
            screenshot("catalog-alias")
            compose.onNodeWithText("All exercises").performClick()
            compose.onNodeWithText("Search name or alias").performTextReplacement("Goblet")
            Espresso.closeSoftKeyboard()
            compose.onNodeWithText("Goblet Squat", substring = false).performClick()
            compose.onNodeWithText("Add to a workout day").performClick()
            compose.onNodeWithText("Sunday", substring = false).performClick()
            compose.onNodeWithText("Use these targets").performClick()
            compose.onNodeWithContentDescription("Close day editor").performClick()
            compose.onNodeWithText("Discard changes").performClick()
            assertEquals(raw, app().repository.read().plan.raw)
        }
    }
    private fun screenshot(name: String) {
        compose.waitForIdle()
        val image = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
        java.io.File(app().filesDir, "$name.png").outputStream().use { image.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }; image.recycle()
    }
}
