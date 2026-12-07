package com.steadygym

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.steadygym.data.RestTimer
import org.junit.*
import org.junit.runner.RunWith

/** Host orchestration kills the background process after this fixture is installed. */
@RunWith(AndroidJUnit4::class)
class ProcessRecoveryTest {
    @Test fun seedActiveSessionForProcessRecovery() {
        Assume.assumeTrue(InstrumentationRegistry.getArguments().getString("recoverySeed") == "true")
        val app = ApplicationProvider.getApplicationContext<GymApplication>()
        val repo = app.repository
        repo.read().active?.let { repo.finish(it.id) }
        val id = repo.start("monday")
        val set = repo.saveSet(id, "machine_chest_press", "Machine chest press", "machine_chest_press", null, 22.5, 10)
        RestTimer(app).start(id, set, "Process recovery check", 25, true)
    }
}
