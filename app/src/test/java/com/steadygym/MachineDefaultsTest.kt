package com.steadygym

import com.steadygym.model.LoggedSet
import com.steadygym.model.Machine
import com.steadygym.model.MachineDefaults
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MachineDefaultsTest {
    private val a = Machine("a", "press", "A", "", null)
    private val b = Machine("b", "press", "B", "", null)
    private var clock = 0L
    private fun set(session: String, machine: String?, exercise: String = "press") =
        LoggedSet("s${clock}", session, exercise, "Press", exercise, machine, machine ?: "Free weights / no machine", 20.0, 10, ++clock)
    private fun pick(machines: List<Machine>, sets: List<LoggedSet>, active: String? = null, exercise: String = "press") =
        MachineDefaults.preselected(exercise, machines, sets, active)

    @Test fun theLastMachineUsedInAnEarlierWorkoutWins() {
        assertEquals("b", pick(listOf(a, b), listOf(set("w1", "a"), set("w2", "b"))))
    }

    @Test fun aForgottenSwitchToFreeWeightsIsSkippedInEarlierWorkouts() {
        assertEquals("a", pick(listOf(a, b), listOf(set("w1", "a"), set("w2", null))))
    }

    @Test fun inTheRunningWorkoutTheLastSetDecidesEvenWhenItWasFreeWeights() {
        val sets = listOf(set("w1", "a"), set("w2", null))
        assertNull(pick(listOf(a, b), sets, active = "w2"))
        assertEquals("a", pick(listOf(a, b), sets + set("w2", "a"), active = "w2"))
    }

    @Test fun theRunningWorkoutOnlyCountsWhenItHasSetsOfThisExercise() {
        val sets = listOf(set("w1", "a"), set("w2", "b", exercise = "row"))
        assertEquals("a", pick(listOf(a, b), sets, active = "w2"))
    }

    @Test fun aLoneMachineWithoutHistoryIsPreselected() {
        assertEquals("a", pick(listOf(a), emptyList()))
    }

    @Test fun severalMachinesWithoutHistoryMeanFreeWeights() {
        assertNull(pick(listOf(a, b), emptyList()))
    }

    @Test fun anExerciseWithoutMachinesMeansFreeWeights() {
        assertNull(pick(emptyList(), listOf(set("w1", null))))
    }

    @Test fun aRemovedMachineIsNeverReturned() {
        assertEquals("b", pick(listOf(b), listOf(set("w1", "a"), set("w2", "b"), set("w3", "a"))))
        assertNull(pick(listOf(a, b), listOf(set("w1", "gone")), active = "w1"))
    }

    @Test fun machinesAndSetsOfOtherExercisesAreIgnored() {
        val other = Machine("o", "row", "Row machine", "", null)
        assertNull(pick(listOf(a, b, other), listOf(set("w1", "o", exercise = "row"))))
        assertEquals("o", pick(listOf(a, b, other), listOf(set("w1", "o", exercise = "row")), exercise = "row"))
    }
}
