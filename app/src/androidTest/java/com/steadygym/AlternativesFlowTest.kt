package com.steadygym

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.steadygym.data.RestTimer
import com.steadygym.model.PlanParser
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Alternative exercises: edited in the routine and in one session, and added on the spot from the exercise screen. */
@RunWith(AndroidJUnit4::class)
class AlternativesFlowTest {
    @get:Rule val compose = createEmptyComposeRule()
    private fun app() = ApplicationProvider.getApplicationContext<GymApplication>()
    private val press = "machine_chest_press"

    private fun launch(): ActivityScenario<MainActivity> {
        RestTimer(app()).cancel(); app().repository.close(); app().deleteDatabase("steady-gym.db")
        return ActivityScenario.launch(MainActivity::class.java)
    }
    private fun ready() { compose.waitUntil(15000) { compose.onAllNodesWithText("Mon").fetchSemanticsNodes().isNotEmpty() } }
    private fun startMonday() {
        ready()
        compose.onNodeWithText("Mon").performClick()
        compose.onNodeWithText("Start workout").performScrollTo().performClick()
        compose.waitUntil(10000) { compose.onAllNodesWithText("Finish workout").fetchSemanticsNodes().isNotEmpty() }
    }
    private fun openChestPress() {
        compose.onNodeWithTag("workoutList").performScrollToNode(hasText("Machine chest press"))
        compose.onNodeWithText("Machine chest press").performClick()
    }
    /** In the library picker: search and pick Goblet Squat. */
    private fun pickGoblet() {
        compose.onNodeWithText("All exercises").performClick()
        compose.onNodeWithText("Search name or alias").performTextInput("Goblet")
        Espresso.closeSoftKeyboard()
        compose.onNode(hasText("Goblet Squat") and hasAnyAncestor(hasTestTag("catalogList"))).performClick()
    }
    private fun screenshot(name: String) {
        compose.waitForIdle()
        val image = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
        java.io.File(app().filesDir, "$name.png").outputStream().use { image.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }; image.recycle()
    }
    private fun confirmAdd() { compose.onNode(hasText("Add alternative") and hasClickAction()).performClick() }
    private fun alternativesOf(raw: String, id: String = press) =
        PlanParser.parse(raw).workouts.first { it.day == "monday" }.exercises.first { it.id == id }.alternatives

    @Test fun theRoutineEditorAddsAndRemovesAlternativesPerExercise() {
        launch().use {
            ready()
            compose.onNodeWithText("Mon").performClick()
            compose.onNodeWithText("Edit workout / move day").performClick()
            compose.onNodeWithTag("dayEditorList").performScrollToNode(hasText("1. Machine chest press"))
            compose.onAllNodesWithText("Add alternative").onFirst().performClick()
            pickGoblet()
            compose.onNodeWithText("Alternatives (1)").assertExists()       // back in the editor, the draft shows it
            screenshot("alternatives-editor")
            compose.onNodeWithContentDescription("Remove alternative Goblet Squat").assertExists()
            // Take it out again and put it back, then save the day.
            compose.onNodeWithContentDescription("Remove alternative Goblet Squat").performClick()
            compose.onAllNodesWithText("Alternatives (1)").assertCountEquals(0)
            compose.onAllNodesWithText("Add alternative").onFirst().performClick()
            pickGoblet()
            compose.onNodeWithText("Save day").performClick()
            compose.waitUntil(15000) { alternativesOf(app().repository.read().plan.raw).isNotEmpty() }
            assertEquals(listOf("Goblet Squat"), alternativesOf(app().repository.read().plan.raw).map { it.name })
        }
    }

    @Test fun anExistingAlternativeCanBeRemovedFromTheRoutine() {
        launch().use {
            ready()
            val before = PlanParser.parse(app().repository.read().plan.raw).workouts.first { it.day == "tuesday" }.exercises.first { it.id == "straight_arm_cable_pulldown" }.alternatives
            assertEquals(3, before.size)
            compose.onNodeWithText("Tue").performClick()
            compose.onNodeWithText("Edit workout / move day").performClick()
            compose.onNodeWithTag("dayEditorList").performScrollToNode(hasText("Alternatives (3)"))
            compose.onNodeWithContentDescription("Remove alternative ${before[1].name}").performClick()
            compose.onNodeWithText("Alternatives (2)").assertExists()
            compose.onNodeWithText("Save day").performClick()
            compose.waitUntil(15000) {
                PlanParser.parse(app().repository.read().plan.raw).workouts.first { it.day == "tuesday" }.exercises.first { it.id == "straight_arm_cable_pulldown" }.alternatives.size == 2
            }
            val after = PlanParser.parse(app().repository.read().plan.raw).workouts.first { it.day == "tuesday" }.exercises.first { it.id == "straight_arm_cable_pulldown" }.alternatives
            assertEquals(listOf(before[0].name, before[2].name), after.map { it.name })
        }
    }

    @Test fun addingFromTheExerciseScreenSavesToTheRoutineAndTheWorkoutAndOpensOnTheNewAlternative() {
        launch().use { scenario ->
            startMonday(); openChestPress()
            compose.onNodeWithTag("exerciseList").performScrollToNode(hasText("Swap this exercise"))
            screenshot("alternatives-swap-card-empty")
            compose.onNodeWithText("Add alternative").performClick()
            compose.waitUntil(15000) { compose.onAllNodesWithText("Search name or alias").fetchSemanticsNodes().isNotEmpty() }   // the picker is on screen
            scenario.recreate()                                              // the picker survives a restart
            compose.waitUntil(15000) { compose.onAllNodesWithText("Search name or alias").fetchSemanticsNodes().isNotEmpty() }
            pickGoblet()
            compose.onNodeWithText("Add “Goblet Squat” as an alternative?").assertExists()
            compose.onNodeWithText("Also save it in my routine, so it is there in future workouts").assertIsOn()
            screenshot("alternatives-confirm")
            confirmAdd()
            compose.waitUntil(15000) { alternativesOf(app().repository.read().plan.raw).isNotEmpty() }
            val state = app().repository.read()
            val added = alternativesOf(state.plan.raw).single()
            assertEquals("Goblet Squat", added.name)
            assertEquals(listOf(added.id), alternativesOf(state.active!!.currentPlanJson).map { it.id })
            // Back on the exercise screen the new alternative is already the selected one.
            compose.waitUntil(15000) { compose.onAllNodesWithTag("exerciseList").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithTag("exerciseList").performScrollToNode(hasText("Swap this exercise"))
            compose.onNode(hasText("Goblet Squat") and isSelected()).assertExists()
            compose.onNode(hasText("Machine chest press") and isNotSelected()).assertExists()
            screenshot("alternatives-swap-card")
            // Sets logged now belong to the alternative but still count for the spot of the original exercise.
            compose.onNodeWithTag("exerciseList").performScrollToNode(hasText("Weight · kg"))
            compose.onNodeWithText("Weight · kg").performTextReplacement("12.5")
            compose.onNodeWithText("Reps").performTextReplacement("10")
            Espresso.closeSoftKeyboard()
            compose.onNodeWithText("Save set").performScrollTo().performClick()
            compose.waitUntil(10000) { app().repository.read().sets.isNotEmpty() }
            val set = app().repository.read().sets.single()
            assertEquals(added.id, set.exerciseId); assertEquals(press, set.slotId); assertEquals("Goblet Squat", set.exerciseName)
        }
    }

    @Test fun leavingTheRoutineBoxUncheckedKeepsTheAlternativeToThisWorkout() {
        launch().use {
            startMonday(); openChestPress()
            val routine = app().repository.read().plan.raw
            compose.onNodeWithTag("exerciseList").performScrollToNode(hasText("Swap this exercise"))
            compose.onNodeWithText("Add alternative").performClick()
            pickGoblet()
            compose.onNodeWithText("Also save it in my routine, so it is there in future workouts").performClick()
            compose.onNodeWithText("Also save it in my routine, so it is there in future workouts").assertIsOff()
            confirmAdd()
            compose.waitUntil(15000) { alternativesOf(app().repository.read().active!!.currentPlanJson).isNotEmpty() }
            assertEquals(routine, app().repository.read().plan.raw)
        }
    }

    @Test fun withoutARunningWorkoutTheAlternativeGoesToTheRoutine() {
        launch().use {
            ready()
            compose.onNodeWithText("Mon").performClick()
            openChestPress()
            compose.onNodeWithTag("exerciseList").performScrollToNode(hasText("Swap this exercise"))
            compose.onNodeWithText("Add alternative").performClick()
            pickGoblet()
            compose.onAllNodesWithText("Also save it in my routine, so it is there in future workouts").assertCountEquals(0)
            compose.onNodeWithText("It is saved in your routine, so it is there in future workouts.").assertExists()
            confirmAdd()
            compose.waitUntil(15000) { alternativesOf(app().repository.read().plan.raw).isNotEmpty() }
            assertNull(app().repository.read().active)
        }
    }

    @Test fun theSessionEditorAddsAnAlternativeForThisWorkoutOnly() {
        launch().use {
            startMonday()
            val routine = app().repository.read().plan.raw
            compose.onNodeWithText("Edit this session only").performScrollTo().performClick()
            compose.onNodeWithTag("dayEditorList").performScrollToNode(hasText("1. Machine chest press"))
            compose.onAllNodesWithText("Add alternative").onFirst().performClick()
            pickGoblet()
            compose.onNodeWithText("Save session").performClick()
            compose.waitUntil(15000) { alternativesOf(app().repository.read().active!!.currentPlanJson).isNotEmpty() }
            assertEquals(routine, app().repository.read().plan.raw)
        }
    }
}
