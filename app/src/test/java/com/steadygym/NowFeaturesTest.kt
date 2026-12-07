package com.steadygym

import com.steadygym.model.*
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class NowFeaturesTest {
    private fun plan() = PlanParser.parse(File("src/main/assets/starter_plan.json").readText())
    @Test fun comparisonExplainsMovesTargetsRemovalsAndIdentityChanges() {
        val old = plan()
        val draft = PlanEditor.day(old.raw, "monday")
        draft.getJSONArray("exercises").getJSONObject(0).put("prescription", PlanEditor.prescription(Prescription(4, "6–8", 120, false)))
        val next = PlanParser.parse(PlanEditor.save(old.raw, "monday", "sunday", draft))
        val lines = PlanComparison.describe(old, next).joinToString("\n")
        assertTrue(lines.contains("Days changed: Machine chest press"))
        assertTrue(lines.contains("4 × 6–8, 120s rest"))
        assertTrue(lines.contains("monday: now a rest day"))
        val renamed = JSONObject(old.raw)
        renamed.getJSONArray("workouts").getJSONObject(0).getJSONArray("exercises").getJSONObject(0).put("id", "another_id")
        assertTrue(PlanComparison.describe(old, PlanParser.parse(renamed.toString())).any { it.startsWith("Check identity:") })
    }
    @Test fun personalGuideAllowsEmptyOverrideButRejectsUnsafeOrInvalidLinks() {
        assertEquals("", PersonalGuide.parse(PersonalGuide("press", "", "Cue").json()).url)
        assertEquals("https://example.com/guide", PersonalGuide.parse(PersonalGuide("press", " https://example.com/guide ", "Seat").json()).url)
        for (url in listOf("http://example.com", "javascript:alert(1)", "https:/missing-host")) assertThrows(Exception::class.java) { PersonalGuide.parse(PersonalGuide("press", url, "").json()) }
    }
    @Test fun reminderCountsCompletedSessionsSinceBackupOrDismissal() {
        val sessions = listOf(Session("1", "monday", "A", 1, 10, ""), Session("2", "monday", "A", 11, 20, ""), Session("3", "monday", "A", 21, null, ""))
        assertTrue(AppPreferences(reminderSessions = 2).backupDue(sessions))
        assertFalse(AppPreferences(reminderSessions = 2, dismissedAt = 10).backupDue(sessions))
        assertFalse(AppPreferences(reminderSessions = 0).backupDue(sessions))
        assertFalse(AppPreferences(reminderSessions = 1, lastBackupAt = 20).backupDue(sessions))
    }
    @Test fun preferenceBoundariesPreventInvalidStepsAndThresholds() {
        assertEquals(AppPreferences(), AppPreferences.parse(JSONObject()))
        for (p in listOf(AppPreferences(kgStep = 0.0), AppPreferences(repsStep = 0), AppPreferences(reminderSessions = -1), AppPreferences(kgStep = 101.0))) assertThrows(Exception::class.java) { AppPreferences.parse(p.json()) }
    }
    @Test fun comparisonDetectsOrderAndGuidanceWithoutInventingChanges() {
        val old = plan(); val root = JSONObject(old.raw)
        val ex = root.getJSONArray("workouts").getJSONObject(0).getJSONArray("exercises")
        val first = ex.getJSONObject(0); ex.put(0, ex.getJSONObject(1)); ex.put(1, first)
        first.put("technique_cues", "New cue")
        val lines = PlanComparison.describe(old, PlanParser.parse(root.toString()))
        assertTrue(lines.any { "exercise order changed" in it })
        assertTrue(lines.any { "Guide or alternatives updated" in it })
        assertEquals(1, PlanComparison.describe(old, old).size)
    }
}
