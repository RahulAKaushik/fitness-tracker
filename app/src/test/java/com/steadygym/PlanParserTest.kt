package com.steadygym

import com.steadygym.model.*
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class PlanParserTest {
    private fun source() = File("src/main/assets/starter_plan.json").readText()
    private fun root() = JSONObject(source())
    private fun exercise(root: JSONObject) = root.getJSONArray("workouts").getJSONObject(0).getJSONArray("exercises").getJSONObject(0)

    @Test fun originalExportPreservesOrderAndGuidance() {
        val plan = PlanParser.parse(source())
        assertEquals(6, plan.workouts.size)
        assertEquals(30, plan.workouts.sumOf { it.exercises.size })
        assertEquals("machine_chest_press", plan.workouts[0].exercises[0].id)
        assertEquals(3, plan.workouts[1].exercises[2].alternatives.size)
        assertEquals("Week 2 baseline", plan.prescriptionLabel)
        assertEquals(2, plan.workouts[0].exercises[0].prescription.sets)
        assertTrue(plan.workouts[4].exercises.last().prescription.perArm)
        assertEquals(5, plan.progression.size)
    }
    @Test fun updatedPrescriptionsTakePrecedence() {
        val root = root()
        root.put("prescription_label", "Week 3")
        exercise(root).put("prescription", JSONObject().put("working_sets", 3).put("reps", "8-10").put("rest_seconds", 120))
        val plan = PlanParser.parse(root.toString())
        assertEquals(3, plan.workouts[0].exercises[0].prescription.sets)
        assertEquals("Week 3", plan.prescriptionLabel)
    }
    @Test fun alternativesHaveStableSeparateIdentity() {
        val a = PlanParser.parse(source()).workouts[1].exercises[2]
        val b = PlanParser.parse(source()).workouts[1].exercises[2]
        assertEquals(a.alternatives.map { it.id }, b.alternatives.map { it.id })
        assertFalse(a.id in a.alternatives.map { it.id })
    }
    @Test fun rejectDuplicateDays() {
        val r = root(); r.getJSONArray("workouts").getJSONObject(1).put("day", "monday")
        assertThrows(IllegalArgumentException::class.java) { PlanParser.parse(r.toString()) }
    }
    @Test fun rejectDuplicateExerciseIdsWithinDay() {
        val r = root(); r.getJSONArray("workouts").getJSONObject(0).getJSONArray("exercises").getJSONObject(1).put("id", "machine_chest_press")
        assertThrows(IllegalArgumentException::class.java) { PlanParser.parse(r.toString()) }
    }
    @Test fun rejectUnsupportedVersionAndEmptyPlan() {
        assertThrows(IllegalArgumentException::class.java) { PlanParser.parse(root().put("schema_version", "2.0.0").toString()) }
        assertThrows(IllegalArgumentException::class.java) { PlanParser.parse(root().put("workouts", org.json.JSONArray()).toString()) }
    }
    @Test fun rejectInvalidSetCountAndVideoSchemes() {
        val r = root(); exercise(r).getJSONObject("week_2").put("working_sets", 1.5)
        assertThrows(IllegalArgumentException::class.java) { PlanParser.parse(r.toString()) }
        val badLink = root(); exercise(badLink).put("video_url", "javascript:alert(1)")
        assertThrows(IllegalArgumentException::class.java) { PlanParser.parse(badLink.toString()) }
    }
    @Test fun rejectOversizedPlan() {
        assertThrows(IllegalArgumentException::class.java) { PlanParser.parse(" ".repeat(PlanParser.MAX_BYTES + 1)) }
    }
    @Test fun validateKgAndReps() {
        assertEquals(12.5 to 10, SetValidation.parse("12,5", "10"))
        assertEquals(0.0 to 12, SetValidation.parse("0", "12"))
        listOf("-1", "NaN", "Infinity", "", "2001").forEach { bad -> assertThrows(IllegalArgumentException::class.java) { SetValidation.parse(bad, "10") } }
        listOf("0", "-1", "10.5", "", "1001").forEach { bad -> assertThrows(IllegalArgumentException::class.java) { SetValidation.parse("20", bad) } }
    }
}
