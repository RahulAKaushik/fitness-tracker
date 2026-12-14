package com.steadygym

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.espresso.Espresso
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WorkoutFlowTest {
    @get:Rule val compose = createEmptyComposeRule()

    @Test fun logTwoMachinesCorrectASetAndFinishWorkout() {
        val app = ApplicationProvider.getApplicationContext<GymApplication>()
        app.repository.close()
        app.deleteDatabase("steady-gym.db")
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            compose.waitUntil(10000) { compose.onAllNodesWithText("Mon").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("Mon").performClick()
            compose.onNodeWithText("Start workout").performScrollTo().performClick()
            compose.waitUntil(10000) { compose.onAllNodesWithText("Finish workout").fetchSemanticsNodes().isNotEmpty() }
            screenshot("workout")
            compose.onNodeWithTag("workoutList").performScrollToNode(hasText("Machine chest press"))
            compose.onNodeWithText("Machine chest press").performClick()
            addMachine("Machine A")
            logSet("20", "10")
            addMachine("Machine B")
            logSet("35", "12")
            // The "Set saved / Undo" snackbar appears a moment after the save and covers the bottom of the list
            // for a few seconds, so wait until it has shown up and gone again before tapping the set below it.
            compose.waitUntil(10000) { compose.onAllNodesWithText("Set saved").fetchSemanticsNodes().isNotEmpty() }
            compose.waitUntil(20000) { compose.onAllNodesWithText("Set saved").fetchSemanticsNodes().isEmpty() }
            compose.onNodeWithTag("exerciseList").performScrollToNode(hasContentDescription("Edit set 1"))
            compose.onNodeWithContentDescription("Edit set 1").performClick()
            compose.onAllNodesWithText("Weight · kg").onLast().performTextReplacement("37.5")
            compose.onNodeWithText("Save changes").performClick()
            compose.waitUntil(10000) { app.repository.read().sets.lastOrNull()?.weight == 37.5 }
            scenario.recreate()
            compose.waitUntil(10000) { compose.onAllNodesWithTag("exerciseList").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithTag("exerciseList").performScrollToIndex(0)
            screenshot("exercise")
            compose.onNodeWithTag("exerciseList").performScrollToNode(hasText("Log a working set"))
            screenshot("logging")
            compose.onNodeWithTag("exerciseList").performScrollToIndex(0)
            compose.onNodeWithText("Technique & video").performClick()
            screenshot("guide")
            val state = app.repository.read()
            assertEquals(2, state.sets.size)
            assertEquals(2, state.sets.map { it.machineId }.distinct().size)
            assertEquals(20.0, state.sets.first().weight, 0.0)
            assertEquals(37.5, state.sets.last().weight, 0.0)
            compose.onNodeWithContentDescription("Back").performClick()
            compose.onNodeWithText("Finish workout").performScrollTo().performClick()
            compose.onAllNodesWithText("Finish workout").onLast().performClick()
            compose.waitUntil(10000) { app.repository.read().active == null }
            compose.onNodeWithText("History").performClick()
            screenshot("history")
            compose.onNodeWithText("Chest + Triceps A").assertExists().performClick()
            compose.onNodeWithText("Machine A").assertExists()
            compose.onNodeWithText("Machine B").assertExists()
        }
    }

    private fun addMachine(name: String) {
        compose.onNodeWithTag("exerciseList").performScrollToNode(hasText("Add machine"))
        compose.onNodeWithText("Add machine").performClick()
        compose.onNodeWithText("Machine name").performTextInput(name)
        compose.onNodeWithText("Setup notes (optional)").performTextInput("Seat 4")
        compose.onNodeWithText("Save machine").performClick()
        compose.waitUntil(10000) { compose.onAllNodesWithText("Save machine").fetchSemanticsNodes().isEmpty() }
    }
    private fun logSet(weight: String, reps: String) {
        compose.onNodeWithTag("exerciseList").performScrollToNode(hasText("Weight · kg"))
        compose.onNodeWithText("Weight · kg").performTextReplacement(weight)
        compose.onNodeWithText("Reps").performTextReplacement(reps)
        Espresso.closeSoftKeyboard()
        compose.onNodeWithText("Save set").performScrollTo().performClick()
        val app = ApplicationProvider.getApplicationContext<GymApplication>()
        compose.waitUntil(10000) { app.repository.read().sets.lastOrNull()?.weight == weight.toDouble() }
        compose.waitUntil(10000) { compose.onAllNodes(hasText("Save set") and isEnabled()).fetchSemanticsNodes().isNotEmpty() }
    }
    private fun screenshot(name: String) {
        compose.waitUntil(10000) { compose.onAllNodes(hasText("Set updated.") or hasText("Workout saved.") or hasText("Machine saved.")).fetchSemanticsNodes().isEmpty() }
        compose.waitForIdle()
        val context = ApplicationProvider.getApplicationContext<GymApplication>()
        val bitmap = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
        java.io.File(context.filesDir, "$name.png").outputStream().use { bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        bitmap.recycle()
    }
}
