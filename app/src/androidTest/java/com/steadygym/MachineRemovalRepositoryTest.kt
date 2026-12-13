package com.steadygym

import android.content.Context
import android.graphics.Bitmap
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.steadygym.data.FREE_WEIGHTS
import com.steadygym.data.GymRepository
import com.steadygym.model.SetsOfRemovedMachine
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File

@RunWith(AndroidJUnit4::class)
class MachineRemovalRepositoryTest {
    private lateinit var context: Context
    private lateinit var repo: GymRepository
    private val press = "machine_chest_press"
    @Before fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.deleteDatabase("steady-gym.db")
        repo = GymRepository(context)
        repo.read()
    }
    @After fun close() { repo.close() }

    /** Two machines for one exercise, `used` with two sets and `other` with one, all in one finished workout. */
    private class Seed(val used: String, val other: String)
    private fun seed(): Seed {
        val used = repo.saveMachine(press, "Chest A", "Seat 4", null)
        val other = repo.saveMachine(press, "Chest B", "", null)
        val session = repo.start("monday")
        fun machine(id: String) = repo.read().machines.first { it.id == id }
        repo.saveSet(session, press, "Machine chest press", press, machine(used), 20.0, 10)
        repo.saveSet(session, press, "Machine chest press", press, machine(used), 22.5, 8)
        repo.saveSet(session, press, "Machine chest press", press, machine(other), 40.0, 6)
        repo.finish(session)
        return Seed(used, other)
    }

    @Test fun aMachineNobodyLoggedOnIsRemovedWithItsPhoto() {
        val photo = File(repo.photoDir, "unused-photo.jpg")
        val bitmap = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888)
        photo.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 85, it) }; bitmap.recycle()
        val id = repo.saveMachine(press, "Spare", "", photo.name)
        assertTrue(photo.exists())
        assertEquals(emptyList<String>(), repo.removeMachine(id))
        assertTrue(repo.read().machines.none { it.id == id })
        assertFalse("the photo of a removed machine is cleaned up", photo.exists())
    }

    @Test fun aMachineWithSetsNeedsAChoiceAndAskingWithoutOneChangesNothing() {
        val s = seed()
        val before = repo.read()
        val failure = assertThrows(IllegalArgumentException::class.java) { repo.removeMachine(s.used) }
        assertTrue(failure.message!!.contains("Choose what happens"))
        val after = repo.read()
        assertEquals(before.machines, after.machines)
        assertEquals(before.sets, after.sets)
    }

    @Test fun movingTheSetsKeepsEverythingButTheirMachine() {
        val s = seed()
        val before = repo.read().sets
        assertEquals(emptyList<String>(), repo.removeMachine(s.used, SetsOfRemovedMachine.MoveToMachine(s.other)))
        val state = repo.read()
        assertEquals(listOf(s.other), state.machines.map { it.id })
        assertEquals(before.size, state.sets.size)
        state.sets.forEach { assertEquals(s.other, it.machineId); assertEquals("Chest B", it.machineName) }
        // Weights, reps, dates and the exercise are exactly as they were.
        assertEquals(before.map { listOf(it.id, it.sessionId, it.exerciseId, it.weight, it.reps, it.loggedAt) }, state.sets.map { listOf(it.id, it.sessionId, it.exerciseId, it.weight, it.reps, it.loggedAt) })
    }

    @Test fun freeWeightsStoresTheSetsLikeAnyOtherSetWithoutAMachine() {
        val s = seed()
        repo.removeMachine(s.used, SetsOfRemovedMachine.FreeWeights)
        val state = repo.read()
        val moved = state.sets.filter { it.weight == 20.0 || it.weight == 22.5 }
        assertEquals(2, moved.size)
        moved.forEach { assertNull(it.machineId); assertEquals(FREE_WEIGHTS, it.machineName) }
        assertEquals(s.other, state.sets.first { it.weight == 40.0 }.machineId)
    }

    @Test fun deletingReturnsTheDeletedSetIdsAndLeavesOtherMachinesAlone() {
        val s = seed()
        val doomed = repo.read().sets.filter { it.machineId == s.used }.map { it.id }.toSet()
        assertEquals(2, doomed.size)
        assertEquals(doomed, repo.removeMachine(s.used, SetsOfRemovedMachine.Delete).toSet())
        val state = repo.read()
        assertEquals(listOf(s.other), state.machines.map { it.id })
        assertEquals(listOf(40.0), state.sets.map { it.weight })
    }

    @Test fun anInvalidTargetFailsAsAWholeAndChangesNothing() {
        val s = seed()
        val elsewhere = repo.saveMachine("lat_pulldown", "Lat machine", "", null)
        val before = repo.read()
        for (target in listOf(s.used, "no-such-machine", elsewhere)) {
            assertThrows(IllegalArgumentException::class.java) { repo.removeMachine(s.used, SetsOfRemovedMachine.MoveToMachine(target)) }
        }
        assertThrows(IllegalArgumentException::class.java) { repo.removeMachine("no-such-machine") }
        val after = repo.read()
        assertEquals(before.machines, after.machines)
        assertEquals(before.sets, after.sets)
    }

    @Test fun aBackupTakenAfterRemovingMachinesRestoresCleanly() {
        val s = seed()
        val third = repo.saveMachine(press, "Chest C", "", null)
        val session = repo.start("tuesday")
        repo.saveSet(session, press, "Machine chest press", press, repo.read().machines.first { it.id == third }, 30.0, 9)
        repo.removeMachine(s.used, SetsOfRemovedMachine.FreeWeights)
        repo.removeMachine(third, SetsOfRemovedMachine.MoveToMachine(s.other))
        val expected = repo.read()
        val out = ByteArrayOutputStream(); repo.exportBackup(out)
        repo.restoreBackup(ByteArrayInputStream(out.toByteArray()))
        val restored = repo.read()
        assertEquals(expected.machines, restored.machines)
        assertEquals(expected.sets, restored.sets)
    }
}
