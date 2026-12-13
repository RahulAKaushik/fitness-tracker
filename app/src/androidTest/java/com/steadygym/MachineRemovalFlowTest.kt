package com.steadygym

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.steadygym.data.FREE_WEIGHTS
import com.steadygym.data.RestTimer
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Removing a machine from the exercise screen, including the choices for a machine that already has sets. */
@RunWith(AndroidJUnit4::class)
class MachineRemovalFlowTest {
    @get:Rule val compose = createEmptyComposeRule()
    private fun app() = ApplicationProvider.getApplicationContext<GymApplication>()
    private val press = "machine_chest_press"
    private class Ids(val used: String, val twin: String)

    /** A finished workout with two sets on "Chest A", and a second machine whose name matches it apart from case. */
    private fun launchWithMachines(logSets: Boolean = true, block: (Ids) -> Unit) {
        RestTimer(app()).cancel(); app().repository.close(); app().deleteDatabase("steady-gym.db")
        val repo = app().repository
        val used = repo.saveMachine(press, "Chest A", "", null)
        val twin = repo.saveMachine(press, "chest a", "", null)
        if (logSets) {
            val session = repo.start("monday")
            val machine = repo.read().machines.first { it.id == used }
            repo.saveSet(session, press, "Machine chest press", press, machine, 20.0, 10)
            repo.saveSet(session, press, "Machine chest press", press, machine, 22.5, 8)
            repo.finish(session)
        }
        ActivityScenario.launch(MainActivity::class.java).use {
            compose.waitUntil(15000) { compose.onAllNodesWithText("Mon").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("Mon").performClick()
            compose.onNodeWithText("Start workout").performScrollTo().performClick()
            compose.waitUntil(10000) { compose.onAllNodesWithText("Finish workout").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithTag("workoutList").performScrollToNode(hasText("Machine chest press"))
            compose.onNodeWithText("Machine chest press").performClick()
            block(Ids(used, twin))
        }
    }
    private fun openRemoveDialog() {
        compose.onNodeWithTag("exerciseList").performScrollToNode(hasText("Remove machine"))
        compose.onNodeWithText("Remove machine").performClick()
    }
    private fun confirm(label: String) { compose.onAllNodesWithText(label).onLast().performClick() }
    private fun waitFor(what: () -> Boolean) = compose.waitUntil(10000) { what() }

    @Test fun anUnusedMachineIsRemovedAfterAConfirmation() {
        launchWithMachines(logSets = false) { ids ->
            // Nothing was logged yet, so the exercise starts on free weights: pick the machine to remove.
            compose.onNodeWithText("Free weights / no machine").performClick()
            compose.onNodeWithText("Chest A").performClick()
            openRemoveDialog()
            compose.onNodeWithText("No workout used this machine. Its notes and photo are deleted with it.").assertExists()
            confirm("Remove machine")
            waitFor { app().repository.read().machines.none { it.id == ids.used } }
            assertEquals(listOf(ids.twin), app().repository.read().machines.map { it.id })
            compose.onNodeWithText("Free weights / no machine").assertExists()   // nothing selected any more
        }
    }

    @Test fun cancelLeavesTheMachineAndItsSetsAlone() {
        launchWithMachines { ids ->
            openRemoveDialog()
            compose.onNodeWithText("This machine has 2 logged sets in 1 workout.", substring = true).assertExists()
            compose.onNodeWithText("Cancel").performClick()
            compose.waitForIdle()
            val state = app().repository.read()
            assertEquals(2, state.machines.size)
            assertEquals(2, state.sets.count { it.machineId == ids.used })
        }
    }

    @Test fun theSuggestedTwinReceivesTheSetsByDefault() {
        launchWithMachines { ids ->
            openRemoveDialog()
            compose.onNodeWithText("Move them to “chest a” (suggested)").assertIsSelected()
            confirm("Remove machine")
            waitFor { app().repository.read().machines.none { it.id == ids.used } }
            val state = app().repository.read()
            assertEquals(listOf(20.0, 22.5), state.sets.map { it.weight })
            state.sets.forEach { assertEquals(ids.twin, it.machineId); assertEquals("chest a", it.machineName) }
            // The exercise screen switches to the machine that now holds the sets.
            waitFor { compose.onAllNodes(hasText("chest a") and hasClickAction()).fetchSemanticsNodes().isNotEmpty() }
        }
    }

    @Test fun theSetsCanBeMovedToFreeWeights() {
        launchWithMachines { ids ->
            openRemoveDialog()
            compose.onNodeWithText("Move them to free weights (no machine)").performClick()
            confirm("Remove machine")
            waitFor { app().repository.read().machines.none { it.id == ids.used } }
            app().repository.read().sets.forEach { assertNull(it.machineId); assertEquals(FREE_WEIGHTS, it.machineName) }
            assertEquals(2, app().repository.read().sets.size)
        }
    }

    @Test fun deletingTheSetsAsksTwiceAndOnlyThenDeletes() {
        launchWithMachines { ids ->
            openRemoveDialog()
            compose.onNodeWithText("Delete them permanently").performClick()
            confirm("Delete machine and sets")
            compose.onNodeWithText("Delete 2 sets for good?").assertExists()
            compose.waitForIdle()
            assertEquals("nothing is deleted before the second confirmation", 2, app().repository.read().sets.size)
            compose.onNodeWithText("Keep them").performClick()
            compose.onNodeWithText("Remove “Chest A”?").assertExists()           // back to the first dialog
            compose.onNodeWithText("Delete them permanently").assertIsSelected()
            confirm("Delete machine and sets")
            confirm("Delete machine and sets")
            waitFor { app().repository.read().machines.none { it.id == ids.used } }
            assertTrue(app().repository.read().sets.isEmpty())
            assertEquals(listOf(ids.twin), app().repository.read().machines.map { it.id })
        }
    }
}
