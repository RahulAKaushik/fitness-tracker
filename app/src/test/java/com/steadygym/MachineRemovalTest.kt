package com.steadygym

import com.steadygym.model.LoggedSet
import com.steadygym.model.Machine
import com.steadygym.model.MachineRemoval
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MachineRemovalTest {
    private fun machine(id: String, name: String, exercise: String = "press") = Machine(id, exercise, name, "", null)
    private fun set(machineId: String?, n: Int) = LoggedSet("s$machineId$n", "session", "press", "Press", "press", machineId, "x", 20.0, 10, n.toLong())

    @Test fun aMachineAddedTwiceIsSuggestedToMergeIntoItsTwin() {
        val a = machine("a", "Chest press"); val twin = machine("twin", "  chest   PRESS "); val busy = machine("busy", "Other")
        val sets = (1..9).map { set("busy", it) } + set("a", 1)
        assertEquals("twin", MachineRemoval.suggestedTarget(a, listOf(a, twin, busy), sets))
    }

    @Test fun withoutATwinTheMostUsedOtherMachineIsSuggested() {
        val a = machine("a", "A"); val b = machine("b", "B"); val c = machine("c", "C")
        val sets = listOf(set("b", 1), set("c", 1), set("c", 2), set("a", 1), set("a", 2), set("a", 3))
        assertEquals("c", MachineRemoval.suggestedTarget(a, listOf(a, b, c), sets))
    }

    @Test fun tiesGoToTheNameThatComesFirst() {
        val a = machine("a", "A"); val z = machine("z", "Zed"); val m = machine("m", "Mid")
        assertEquals("m", MachineRemoval.suggestedTarget(a, listOf(a, z, m), emptyList()))
    }

    @Test fun machinesOfOtherExercisesAreNeverSuggested() {
        val a = machine("a", "Same name"); val elsewhere = machine("e", "Same name", exercise = "row")
        assertNull(MachineRemoval.suggestedTarget(a, listOf(a, elsewhere), emptyList()))
    }

    @Test fun aLoneMachineSuggestsFreeWeights() {
        val a = machine("a", "A")
        assertNull(MachineRemoval.suggestedTarget(a, listOf(a), listOf(set("a", 1))))
    }
}
