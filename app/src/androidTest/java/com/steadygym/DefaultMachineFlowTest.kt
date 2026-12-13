package com.steadygym

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.steadygym.data.RestTimer
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Which machine the exercise screen starts on: the one used last, not "Free weights" by accident. */
@RunWith(AndroidJUnit4::class)
class DefaultMachineFlowTest {
    @get:Rule val compose = createEmptyComposeRule()
    private fun app() = ApplicationProvider.getApplicationContext<GymApplication>()
    private val press = "machine_chest_press"
    private val free = "Free weights / no machine"

    private fun repo(history: com.steadygym.data.GymRepository.() -> Unit) {
        RestTimer(app()).cancel(); app().repository.close(); app().deleteDatabase("steady-gym.db")
        app().repository.history()
    }
    private fun com.steadygym.data.GymRepository.workout(machine: String?, weight: Double = 20.0, finish: Boolean = true) {
        val session = start("monday")
        saveSet(session, press, "Machine chest press", press, machine?.let { id -> read().machines.first { it.id == id } }, weight, 10)
        if (finish) finish(session)
    }
    /** Opens Monday's chest press (starting a workout unless one is already running) and runs [check]. */
    private fun openExercise(check: () -> Unit) {
        ActivityScenario.launch(MainActivity::class.java).use {
            compose.waitUntil(15000) { compose.onAllNodesWithText("Mon").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("Mon").performClick()
            if (app().repository.read().active == null) {
                compose.onNodeWithText("Start workout").performScrollTo().performClick()
                compose.waitUntil(10000) { compose.onAllNodesWithText("Finish workout").fetchSemanticsNodes().isNotEmpty() }
            }
            compose.onNodeWithTag("workoutList").performScrollToNode(hasText("Machine chest press"))
            compose.onNodeWithText("Machine chest press").performClick()
            check()
        }
    }
    /** The machine button shows the selected machine; the "Last time on ..." card names it too. */
    private fun assertSelected(name: String) {
        compose.onNodeWithTag("exerciseList").performScrollToNode(hasText("Your machine"))
        compose.onNode(hasText(name) and hasClickAction()).assertExists()
    }

    @Test fun theMachineUsedLastTimeIsPreselected() {
        repo { val a = saveMachine(press, "Chest A", "", null); workout(a) }
        openExercise { assertSelected("Chest A") }
    }

    @Test fun aForgottenSwitchToFreeWeightsDoesNotCarryOverToTheNextWorkout() {
        repo {
            val a = saveMachine(press, "Chest A", "", null)
            workout(a)
            workout(null, 15.0)          // the next time the machine was forgotten and the set went to free weights
        }
        openExercise { assertSelected("Chest A") }
    }

    @Test fun aMachineAddedButNeverLoggedOnIsPreselectedWhenItIsTheOnlyOne() {
        repo { saveMachine(press, "Chest A", "", null) }
        openExercise { assertSelected("Chest A") }
    }

    @Test fun severalMachinesWithoutAnyHistoryStartOnFreeWeights() {
        repo { saveMachine(press, "Chest A", "", null); saveMachine(press, "Chest B", "", null) }
        openExercise { assertSelected(free) }
    }

    @Test fun anExerciseNeverDoneStartsOnFreeWeights() {
        repo { }
        openExercise { assertSelected(free) }
    }

    @Test fun choosingFreeWeightsOnPurposeIsKeptForTheRestOfThatWorkout() {
        repo {
            val a = saveMachine(press, "Chest A", "", null)
            workout(a)
            workout(null, 15.0, finish = false)   // a workout in progress whose set was deliberately on free weights
        }
        openExercise { assertSelected(free) }
    }
}
