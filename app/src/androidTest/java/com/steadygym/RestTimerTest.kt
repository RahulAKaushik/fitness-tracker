package com.steadygym

import android.app.NotificationManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.steadygym.data.RestTimer
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RestTimerTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val timer = RestTimer(context)
    @Before fun reset() { timer.cancel() }
    @After fun cleanup() { timer.cancel() }
    @Test fun timerSurvivesRecreationAdjustsAndRejectsStaleCompletion() {
        timer.start("session", "set1", "Press", 60, false)
        val first = timer.read()!!
        assertEquals(first, RestTimer(context).read())
        timer.adjust(15)
        val adjusted = timer.read()!!
        assertNotEquals(first.token, adjusted.token)
        assertTrue(adjusted.until > first.until)
        timer.complete(first.token)
        assertFalse(timer.read()!!.delivered)
        timer.start("session", "set2", "Row", 30, false)
        assertEquals("set2", timer.read()!!.setId)
        timer.cancel(); timer.complete(adjusted.token)
        assertNull(timer.read())
    }
    @Test fun completionIsIdempotentAndDisabledAlertsStaySilent() {
        timer.start("session", "set1", "Press", 1, false)
        val token = timer.read()!!.token
        Thread.sleep(1100)
        timer.complete(token); val state = timer.read()!!
        assertTrue(state.delivered); assertEquals(0, state.seconds())
        timer.complete(token); assertEquals(state, timer.read())
        assertTrue(context.getSystemService(NotificationManager::class.java).activeNotifications.none { it.id == 21 })
    }
}
