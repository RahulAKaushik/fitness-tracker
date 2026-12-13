package com.steadygym

import android.net.Uri
import android.os.SystemClock
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.steadygym.data.RestTimer
import com.steadygym.model.AppPreferences
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** How [GymViewModel.run] treats a request that arrives while another action is still running. */
@RunWith(AndroidJUnit4::class)
class ViewModelQueueTest {
    private fun app() = ApplicationProvider.getApplicationContext<GymApplication>()

    /** Fresh database, app launched and its first state loaded. [block] gets the view model. */
    private fun withViewModel(block: (ActivityScenario<MainActivity>, GymViewModel) -> Unit) {
        RestTimer(app()).cancel(); app().repository.close(); app().deleteDatabase("steady-gym.db")
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            var vm: GymViewModel? = null
            scenario.onActivity { vm = ViewModelProvider(it)[GymViewModel::class.java] }
            waitUntil { vm!!.state.value != null && !vm!!.busy.value }
            block(scenario, vm!!)
        }
    }

    private fun waitUntil(timeoutMs: Long = 15000, condition: () -> Boolean) {
        val end = SystemClock.elapsedRealtime() + timeoutMs
        while (!condition()) {
            assertTrue("Condition still not satisfied after $timeoutMs ms", SystemClock.elapsedRealtime() < end)
            SystemClock.sleep(25)
        }
    }

    /** Starts a slow action, then runs [during] on the same main-thread turn, while the view model is busy. */
    private fun ActivityScenario<MainActivity>.whileBusy(vm: GymViewModel, during: () -> Unit) =
        onActivity { vm.run { Thread.sleep(400) }; during() }

    @Test fun plainRunStillDropsACallThatArrivesWhileBusy() = withViewModel { scenario, vm ->
        // Double-tap protection must stay as it was.
        scenario.whileBusy(vm) { vm.run { app().repository.savePreferences(AppPreferences(kgStep = 7.5)) } }
        waitUntil { !vm.busy.value }
        assertEquals(2.5, app().repository.preferences().kgStep, 0.0)
    }

    @Test fun queuedPreferenceChangeIsAppliedAfterTheRunningAction() = withViewModel { scenario, vm ->
        scenario.whileBusy(vm) { vm.updatePreferences { it.copy(kgStep = 5.0) } }
        waitUntil { app().repository.preferences().kgStep == 5.0 }
    }

    @Test fun queuedPreferenceChangesDoNotOverwriteEachOther() = withViewModel { scenario, vm ->
        scenario.whileBusy(vm) {
            vm.updatePreferences { it.copy(kgStep = 5.0) }
            vm.updatePreferences { it.copy(repsStep = 3) }
            vm.updatePreferences { it.copy(reminderSessions = 10) }
        }
        waitUntil { !vm.busy.value }
        val saved = app().repository.preferences()
        assertEquals(5.0, saved.kgStep, 0.0); assertEquals(3, saved.repsStep); assertEquals(10, saved.reminderSessions)
    }

    @Test fun queuedUndoRemovesTheSetEvenWhenTappedWhileBusy() = withViewModel { scenario, vm ->
        val repo = app().repository
        val session = repo.start("monday")
        val set = repo.saveSet(session, "machine_chest_press", "Machine chest press", "machine_chest_press", null, 20.0, 10)
        assertEquals(1, repo.read().sets.size)
        scenario.whileBusy(vm) { vm.undoSet(set) }
        waitUntil { repo.read().sets.isEmpty() }
    }

    @Test fun queuedBackupExportIsWrittenEvenWhenThePickerReturnsWhileBusy() = withViewModel { scenario, vm ->
        val file = File(app().cacheDir, "queue-test-backup.zip").also { it.delete() }
        scenario.whileBusy(vm) { vm.exportBackup(Uri.fromFile(file)) }
        waitUntil { app().repository.preferences().lastBackupAt > 0 }
        assertTrue(file.length() > 0)
        file.delete()
    }

    @Test fun busyStaysTrueUntilEveryQueuedActionHasFinished() = withViewModel { scenario, vm ->
        // A 400 ms action, then a queued 600 ms action. At 700 ms the first has finished and the second is
        // still running, so a view model that cleared busy when the first one ended would fail here.
        scenario.whileBusy(vm) { vm.run(queue = true) { Thread.sleep(600) }; vm.updatePreferences { it.copy(kgStep = 4.0) } }
        SystemClock.sleep(700)
        assertTrue(vm.busy.value)
        waitUntil { !vm.busy.value }
        assertEquals(4.0, app().repository.preferences().kgStep, 0.0)
    }
}
