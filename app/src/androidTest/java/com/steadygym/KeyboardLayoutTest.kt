package com.steadygym

import android.os.ParcelFileDescriptor
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.steadygym.data.RestTimer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * While typing, nothing may sit between the screen content and the keyboard (no empty strip), and a running
 * rest timer has to stay visible directly above the keyboard. These tests open the real on-screen keyboard.
 */
@RunWith(AndroidJUnit4::class)
class KeyboardLayoutTest {
    @get:Rule val compose = createEmptyComposeRule()
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private fun app() = ApplicationProvider.getApplicationContext<GymApplication>()
    private var oldSetting = ""

    private fun shell(command: String): String =
        ParcelFileDescriptor.AutoCloseInputStream(instrumentation.uiAutomation.executeShellCommand(command)).bufferedReader().use { it.readText() }

    @Before fun showTheKeyboardEvenThoughTheEmulatorHasAHardwareKeyboard() {
        oldSetting = shell("settings get secure show_ime_with_hard_keyboard").trim()
        shell("settings put secure show_ime_with_hard_keyboard 1")
        RestTimer(app()).cancel(); app().repository.close(); app().deleteDatabase("steady-gym.db")
    }
    @After fun putTheKeyboardSettingBack() {
        shell(if (oldSetting == "null" || oldSetting.isEmpty()) "settings delete secure show_ime_with_hard_keyboard" else "settings put secure show_ime_with_hard_keyboard $oldSetting")
        RestTimer(app()).cancel()
    }

    private fun ready() { compose.waitUntil(15000) { compose.onAllNodesWithText("Mon").fetchSemanticsNodes().isNotEmpty() } }
    /** Where the top edge of the keyboard is, in window pixels; null while it is hidden. */
    private fun keyboardTop(scenario: ActivityScenario<MainActivity>): Float? {
        var top: Float? = null
        scenario.onActivity { activity ->
            val view = activity.window.decorView
            val insets = ViewCompat.getRootWindowInsets(view)
            if (insets != null && insets.isVisible(WindowInsetsCompat.Type.ime())) top = (view.height - insets.getInsets(WindowInsetsCompat.Type.ime()).bottom).toFloat()
        }
        return top
    }
    /** Waits until the keyboard is up and has stopped sliding in, then returns its top edge. */
    private fun awaitKeyboard(scenario: ActivityScenario<MainActivity>): Float {
        compose.waitUntil(20000) { keyboardTop(scenario) != null }
        var last = -1f
        compose.waitUntil(20000) { val now = keyboardTop(scenario) ?: -2f; val steady = now == last; last = now; Thread.sleep(300); steady }
        compose.waitForIdle()
        return keyboardTop(scenario)!!
    }
    private fun bounds(matcher: SemanticsMatcher): Rect = compose.onNode(matcher).fetchSemanticsNode().boundsInWindow
    private fun screenshot(name: String) {
        compose.waitForIdle()
        val bitmap = instrumentation.uiAutomation.takeScreenshot()
        java.io.File(app().filesDir, "$name.png").outputStream().use { bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        bitmap.recycle()
    }
    private fun openChestPressAndTapWeight(scenario: ActivityScenario<MainActivity>): Float {
        ready()
        compose.onNodeWithText("Mon").performClick()
        compose.onNodeWithTag("workoutList").performScrollToNode(hasText("Machine chest press"))
        compose.onNodeWithText("Machine chest press").performClick()
        compose.onNodeWithTag("exerciseList").performScrollToNode(hasText("Weight · kg"))
        compose.onNodeWithText("Weight · kg").performClick()
        return awaitKeyboard(scenario)
    }

    @Test fun theRestTimerStaysVisibleDirectlyAboveTheKeyboard() {
        val session = app().repository.start("monday")
        RestTimer(app()).start(session, "set", "Machine chest press", 300, false)
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            val keyboard = openChestPressAndTapWeight(scenario)
            screenshot("keyboard-exercise-with-timer")
            val rest = bounds(hasTestTag("restBar"))
            val list = bounds(hasTestTag("exerciseList"))
            assertEquals("the rest timer should end where the keyboard starts", keyboard, rest.bottom, 3f)
            assertEquals("the exercise list should end where the rest timer starts", rest.top, list.bottom, 3f)
        }
    }

    @Test fun theExerciseScreenReachesTheKeyboardWhenNoTimerIsRunning() {
        app().repository.start("monday")
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            val keyboard = openChestPressAndTapWeight(scenario)
            screenshot("keyboard-exercise-no-timer")
            assertEquals("no empty strip between the exercise list and the keyboard", keyboard, bounds(hasTestTag("exerciseList")).bottom, 3f)
        }
    }

    @Test fun theDayEditorReachesTheKeyboard() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            ready()
            compose.onNodeWithText("Mon").performClick()
            compose.onNodeWithText("Edit workout / move day").performClick()
            compose.onNodeWithText("Workout name").performClick()
            val keyboard = awaitKeyboard(scenario)
            screenshot("keyboard-day-editor")
            assertEquals("no empty strip between the day editor and the keyboard", keyboard, bounds(hasTestTag("dayEditorList")).bottom, 3f)
        }
    }

    @Test fun theExerciseLibraryReachesTheKeyboardAndTheTabsComeBackAfterwards() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            ready()
            compose.onNodeWithText("Exercises").performClick()
            compose.onNodeWithText("Search name or alias").performClick()
            val keyboard = awaitKeyboard(scenario)
            screenshot("keyboard-library")
            assertEquals("no empty strip between the exercise library and the keyboard", keyboard, bounds(hasTestTag("catalogList")).bottom, 3f)
            Espresso.closeSoftKeyboard()
            compose.waitUntil(10000) { compose.onAllNodesWithText("History").fetchSemanticsNodes().isNotEmpty() }
        }
    }
}
