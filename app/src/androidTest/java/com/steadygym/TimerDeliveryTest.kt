package com.steadygym

import android.app.NotificationManager
import android.content.Context
import android.os.SystemClock
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.steadygym.data.RestTimer
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith

/** Opt-in device integration check: run with -e timerDelivery true and permissions configured. */
@RunWith(AndroidJUnit4::class)
class TimerDeliveryTest {
    @Test fun screenOffDeliveryRespectsPermissionAndCancellation() {
        val args = InstrumentationRegistry.getArguments()
        Assume.assumeTrue(args.getString("timerDelivery") == "true")
        val context = ApplicationProvider.getApplicationContext<Context>()
        val timer = RestTimer(context)
        val manager = context.getSystemService(NotificationManager::class.java)
        val expected = args.getString("expectNotifications") == "true"
        assertTrue("Enable precise alarms for this delivery test", timer.exactAllowed())
        assertEquals(expected, timer.notificationsAllowed())
        timer.cancel()
        fun shell(command: String) { InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand(command).use { java.io.FileInputStream(it.fileDescriptor).use { input -> input.readBytes() } } }
        try {
            timer.start("delivery-test", "set", "Screen-off timer check", 2, true)
            shell("input keyevent 223")
            val end = SystemClock.elapsedRealtime() + 12000
            while (timer.read()?.delivered != true && SystemClock.elapsedRealtime() < end) SystemClock.sleep(200)
            assertTrue("Alarm receiver must complete the timer", timer.read()!!.delivered)
            assertEquals(expected, manager.activeNotifications.any { it.id == 21 })
            timer.cancel()
            timer.start("delivery-test", "set", "Cancelled timer", 1, true)
            timer.cancel(); SystemClock.sleep(1200)
            assertNull(timer.read())
            assertTrue(manager.activeNotifications.none { it.id == 21 })
        } finally { timer.cancel(); shell("input keyevent 224"); shell("wm dismiss-keyguard") }
    }
}
