package com.steadygym

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.steadygym.data.GymRepository
import com.steadygym.model.Exercise
import com.steadygym.model.PlanEditor
import com.steadygym.model.PlanParser
import com.steadygym.model.Prescription
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

@RunWith(AndroidJUnit4::class)
class AlternativeRepositoryTest {
    private lateinit var context: Context
    private lateinit var repo: GymRepository
    private val press = "machine_chest_press"
    private val goblet = PlanEditor.alternative(Exercise("goblet_squat", "Goblet Squat", Prescription(2, "10", 90, false), "Hold one dumbbell at the chest.", emptyList(), null))
    @Before fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.deleteDatabase("steady-gym.db")
        repo = GymRepository(context)
        repo.read()
    }
    @After fun close() { repo.close() }

    private fun alternativesIn(raw: String) = PlanParser.parse(raw).workouts.first { it.day == "monday" }.exercises.first { it.id == press }.alternatives.map { it.id }

    @Test fun addedToTheRoutineAndTheRunningWorkoutTogether() {
        val session = repo.start("monday")
        val m = repo.saveMachine(press, "Machine A", "", null)
        repo.saveSet(session, press, "Machine chest press", press, repo.read().machines.first { it.id == m }, 20.0, 10)
        val snapshot = repo.read().active!!.planJson
        repo.addAlternative("monday", press, goblet, toRoutine = true, sessionId = session)
        val state = repo.read()
        assertEquals(listOf("goblet_squat"), alternativesIn(state.plan.raw))
        assertEquals(listOf("goblet_squat"), alternativesIn(state.active!!.currentPlanJson))
        assertEquals("the saved start-of-workout snapshot is not rewritten", snapshot, state.active!!.planJson)
        assertEquals("the routine can be rolled back like any other edit", true, state.previousPlan != null)
        assertEquals(1, state.sets.size); assertEquals(1, state.machines.size)
    }

    @Test fun addedForThisWorkoutOnlyLeavesTheRoutineAlone() {
        val session = repo.start("monday")
        val routine = repo.read().plan.raw
        repo.addAlternative("monday", press, goblet, toRoutine = false, sessionId = session)
        val state = repo.read()
        assertEquals(routine, state.plan.raw)
        assertNull(state.previousPlan)
        assertEquals(listOf("goblet_squat"), alternativesIn(state.active!!.currentPlanJson))
    }

    @Test fun addedToTheRoutineOnlyLeavesTheRunningWorkoutAlone() {
        val session = repo.start("monday")
        val before = repo.read().active!!.currentPlanJson
        repo.addAlternative("monday", press, goblet, toRoutine = true, sessionId = null)
        val state = repo.read()
        assertEquals(listOf("goblet_squat"), alternativesIn(state.plan.raw))
        assertEquals(before, state.active!!.currentPlanJson)
        assertEquals(session, state.active!!.id)
    }

    @Test fun ifOneHalfCannotBeSavedNeitherIs() {
        val session = repo.start("monday"); repo.finish(session)           // a finished workout cannot take the alternative
        val routine = repo.read().plan.raw
        assertThrows(IllegalArgumentException::class.java) { repo.addAlternative("monday", press, goblet, toRoutine = true, sessionId = session) }
        assertEquals("the routine half was rolled back", routine, repo.read().plan.raw)
        assertThrows(IllegalArgumentException::class.java) { repo.addAlternative("monday", "lat_pulldown", goblet, toRoutine = true, sessionId = null) }
        assertThrows(IllegalArgumentException::class.java) { repo.addAlternative("monday", press, goblet, toRoutine = false, sessionId = null) }
        assertEquals(routine, repo.read().plan.raw)
    }

    @Test fun aBackupKeepsAlternativesOfTheRoutineAndOfTheWorkoutAndSetsLoggedOnThem() {
        val session = repo.start("monday")
        repo.addAlternative("monday", press, goblet, toRoutine = true, sessionId = session)
        repo.saveSet(session, "goblet_squat", "Goblet Squat", press, null, 12.5, 10)
        repo.finish(session)
        val expected = repo.read()
        val out = ByteArrayOutputStream(); repo.exportBackup(out)
        repo.restoreBackup(ByteArrayInputStream(out.toByteArray()))
        val restored = repo.read()
        assertEquals(listOf("goblet_squat"), alternativesIn(restored.plan.raw))
        assertEquals(listOf("goblet_squat"), alternativesIn(restored.sessions.single().currentPlanJson))
        assertEquals(expected.sets, restored.sets)
        assertEquals(press, restored.sets.single().slotId)
    }
}
