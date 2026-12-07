package com.steadygym

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.steadygym.data.RestTimer
import com.steadygym.model.*
import org.json.JSONObject
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class NowFlowTest {
    @get:Rule val compose = createEmptyComposeRule()
    private fun app() = ApplicationProvider.getApplicationContext<GymApplication>()
    private fun launch(): ActivityScenario<MainActivity> {
        RestTimer(app()).cancel(); app().repository.close(); app().deleteDatabase("steady-gym.db")
        return ActivityScenario.launch(MainActivity::class.java)
    }
    private fun ready() { compose.waitUntil(15000) { compose.onAllNodesWithText("Mon").fetchSemanticsNodes().isNotEmpty() } }
    private fun scroll(text: String) { compose.onNodeWithTag("exerciseList").performScrollToNode(hasText(text)) }
    @Test fun repeatUndoGuideAndSessionOnlySkipSurviveRecreation() {
        launch().use { scenario ->
            ready(); val original = app().repository.read().plan.raw
            compose.onNodeWithText("Mon").performClick()
            compose.onNodeWithText("Start workout").performScrollTo().performClick()
            compose.waitUntil(15000) { app().repository.read().active != null }
            compose.onNodeWithTag("workoutList").performScrollToNode(hasText("Machine chest press"))
            compose.onNodeWithText("Machine chest press").performClick()
            scroll("Weight · kg"); compose.onNodeWithText("Weight · kg").performTextReplacement("20")
            scroll("Reps"); compose.onNodeWithText("Reps").performTextReplacement("10")
            Espresso.closeSoftKeyboard()
            scroll("Save set"); compose.onNodeWithText("Save set").performClick()
            compose.waitUntil(15000) { app().repository.read().sets.size == 1 }
            val firstId = app().repository.read().sets.single().id
            // A separate deliberate repeat is allowed after the accidental double-tap guard.
            android.os.SystemClock.sleep(800)
            scroll("Repeat last set · 20 kg × 10")
            compose.onNodeWithText("Repeat last set · 20 kg × 10").performClick()
            compose.waitUntil(15000) { app().repository.read().sets.size == 2 }
            compose.onNodeWithText("Undo").performClick()
            compose.waitUntil(15000) { app().repository.read().sets.size == 1 }
            assertEquals(firstId, app().repository.read().sets.single().id)
            compose.onNodeWithTag("exerciseList").performScrollToIndex(0)
            compose.onNodeWithText("Technique & video").performClick()
            scroll("Add my guide"); compose.onNodeWithText("Add my guide").performClick()
            compose.onNodeWithText("HTTPS demonstration link").performTextInput("https://example.com/press")
            compose.onNodeWithText("Checklist · one cue per line").performTextInput("Set seat\nBrace")
            Espresso.closeSoftKeyboard(); compose.onNodeWithText("Save guide").performClick()
            compose.waitUntil(15000) { app().repository.read().guides.size == 1 }
            compose.waitUntil(15000) { compose.onAllNodesWithText("Save guide").fetchSemanticsNodes().isEmpty() }
            scenario.recreate()
            compose.waitUntil(15000) { compose.onAllNodesWithTag("exerciseList").fetchSemanticsNodes().isNotEmpty() }
            scroll("Open my video"); screenshot("personal-guide")
            compose.onNodeWithContentDescription("Back").performClick()
            compose.onNodeWithTag("workoutList").performScrollToNode(hasText("Edit this session only"))
            compose.onNodeWithText("Edit this session only").performClick()
            compose.onNodeWithTag("dayEditorList").performScrollToNode(hasText("Skip this exercise"))
            compose.onAllNodesWithText("Skip this exercise").onFirst().performClick()
            screenshot("session-editor")
            compose.onNodeWithText("Save session").performClick()
            compose.waitUntil(15000) { app().repository.read().active?.skipped?.isNotEmpty() == true }
            assertEquals(original, app().repository.read().plan.raw)
            assertEquals(original, app().repository.read().active!!.planJson)
            compose.onNodeWithText("Finish workout").performScrollTo().performClick()
            compose.onAllNodesWithText("Finish workout").onLast().performClick()
            compose.waitUntil(15000) { app().repository.read().active == null }
            compose.onNodeWithText("History").performClick()
            compose.onNodeWithText("Chest + Triceps A").performClick()
            compose.onNodeWithText("Reopen this workout").performScrollTo().performClick()
            compose.waitUntil(15000) { app().repository.read().active != null }
            assertEquals(1, app().repository.read().sets.size)
        }
    }
    @Test fun importPreviewCancelApplyRollbackAndBackupStatus() {
        launch().use { scenario ->
            ready(); val raw = app().repository.read().plan.raw
            val next = PlanParser.parse(JSONObject(raw).put("title", "Revised routine").toString())
            scenario.onActivity { ViewModelProvider(it)[GymViewModel::class.java].pendingPlan.value = next }
            compose.onNodeWithText("Update your plan?").assertExists()
            screenshot("import-comparison")
            compose.onNodeWithText("Cancel").performClick()
            assertEquals(raw, app().repository.read().plan.raw)
            scenario.onActivity { ViewModelProvider(it)[GymViewModel::class.java].pendingPlan.value = next }
            compose.onNodeWithText("Import plan").performClick()
            compose.waitUntil(15000) { app().repository.read().plan.title == "Revised routine" }
            compose.onNodeWithText("Plan").performClick()
            compose.onNodeWithText("Restore previous routine").performScrollTo().performClick()
            compose.onNodeWithText("Restore routine").performClick()
            compose.waitUntil(15000) { app().repository.read().plan.raw == raw }
            val file = java.io.File(app().cacheDir, "test-backup.zip")
            scenario.onActivity { ViewModelProvider(it)[GymViewModel::class.java].exportBackup(android.net.Uri.fromFile(file)) }
            compose.waitUntil(15000) { app().repository.read().preferences.lastBackupAt > 0 }
            assertTrue(file.length() > 0)
            val before = app().repository.read().preferences.lastBackupAt
            scenario.onActivity { ViewModelProvider(it)[GymViewModel::class.java].exportBackup(android.net.Uri.parse("content://missing.provider/backup")) }
            compose.waitUntil(15000) { compose.onAllNodesWithText("Could not write backup.").fetchSemanticsNodes().isNotEmpty() || compose.onAllNodesWithText("No content provider", substring = true).fetchSemanticsNodes().isNotEmpty() }
            assertEquals(before, app().repository.read().preferences.lastBackupAt)
        }
    }
    @Test fun largeTextSetEntryAndGuideDialogRemainUsable() {
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        automation.executeShellCommand("settings put system font_scale 2.0").close()
        try {
            launch().use {
                ready(); compose.onNodeWithText("Mon").performClick()
                compose.onNodeWithText("Start workout").performScrollTo().performClick()
                compose.waitUntil(15000) { app().repository.read().active != null }
            compose.onNodeWithTag("workoutList").performScrollToNode(hasText("Machine chest press"))
            compose.onNodeWithText("Machine chest press").performClick()
                scroll("Weight · kg"); compose.onNodeWithText("Weight · kg").performTextReplacement("10")
                scroll("Reps"); compose.onNodeWithText("Reps").performTextReplacement("8")
                Espresso.closeSoftKeyboard(); scroll("Save set"); screenshot("large-text-logging")
                compose.onNodeWithText("Save set").performClick()
                compose.waitUntil(15000) { app().repository.read().sets.size == 1 }
                compose.onNodeWithContentDescription("Back").performClick()
                compose.onNodeWithTag("workoutList").performScrollToNode(hasText("Edit this session only"))
            compose.onNodeWithText("Edit this session only").performClick()
                compose.onNodeWithTag("dayEditorList").performScrollToNode(hasText("Targets"))
                compose.onAllNodesWithText("Targets").onFirst().performClick()
                compose.onNodeWithText("Rest seconds").performScrollTo().performTextReplacement("60")
                Espresso.closeSoftKeyboard(); screenshot("large-text-targets")
                compose.onNodeWithText("Use these targets").performClick()
                compose.onNodeWithText("Save session").performClick()
                compose.waitUntil(15000) { app().repository.read().active?.workingJson != null }
            }
        } finally { automation.executeShellCommand("settings put system font_scale 1.0").close() }
    }
    private fun screenshot(name: String) {
        compose.waitForIdle()
        android.os.SystemClock.sleep(500) // Let native window transitions settle before capturing.
        val bitmap = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
        java.io.File(app().filesDir, "$name.png").outputStream().use { bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }; bitmap.recycle()
    }
}
