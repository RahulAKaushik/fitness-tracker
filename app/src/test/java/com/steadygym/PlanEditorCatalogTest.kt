package com.steadygym

import com.steadygym.model.*
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class PlanEditorCatalogTest {
    private fun raw() = File("src/main/assets/starter_plan.json").readText()
    private fun catalog() = ExerciseCatalog.parse(File("src/main/assets/exercise_catalog.json").readText())
    private fun state() = GymState(PlanParser.parse(raw()), emptyList(), emptyList(), emptyList())

    @Test fun moveToRestDayPreservesOtherDaysAndMetadata() {
        val source = raw(); val monday = PlanEditor.day(source, "monday")
        val updated = PlanEditor.save(source, "monday", "sunday", monday)
        val plan = PlanParser.parse(updated)
        assertFalse(plan.workouts.any { it.day == "monday" })
        assertEquals("Chest + Triceps A", plan.workouts.first { it.day == "sunday" }.label)
        assertEquals(PlanEditor.day(source, "tuesday").toString(), PlanEditor.day(updated, "tuesday").toString())
        assertEquals(JSONObject(source).getString("source"), JSONObject(updated).getString("source"))
        assertEquals("monday", JSONObject(updated).getJSONObject("schedule").getString("rest_day"))
    }
    @Test fun occupiedDaySwapsAndTargetsStayWithWorkout() {
        val source = raw(); val monday = PlanEditor.day(source, "monday")
        val updated = PlanParser.parse(PlanEditor.save(source, "monday", "tuesday", monday))
        assertEquals(6, updated.workouts.size)
        assertEquals("Back + Biceps A", updated.workouts.first { it.day == "monday" }.label)
        assertEquals("machine_chest_press", updated.workouts.first { it.day == "tuesday" }.exercises.first().id)
    }
    @Test fun reorderRemoveAndReplaceKeepRawDayMetadata() {
        val source = raw(); val day = PlanEditor.day(source, "monday")
        val before = day.getJSONObject("cardio").toString()
        val rows = day.getJSONArray("exercises").objects().reversed().dropLast(1).toMutableList()
        val squat = catalog().entries.first { it.name == "Goblet Squat" }.exercise().copy(prescription = Prescription(3, "8–10", 120, false))
        rows.add(PlanEditor.exercise(squat)); day.put("exercises", JSONArray(rows))
        val updated = PlanEditor.save(source, "monday", "monday", day)
        val workout = PlanParser.parse(updated).workouts.first()
        assertEquals("overhead_cable_triceps_extension", workout.exercises.first().id)
        assertEquals(3, workout.exercises.last().prescription.sets)
        assertEquals(before, PlanEditor.day(updated, "monday").getJSONObject("cardio").toString())
    }
    @Test fun cannotSaveEmptyWorkoutOrRemoveLastTrainingDay() {
        val source = raw(); val day = PlanEditor.day(source, "monday").put("exercises", JSONArray())
        assertThrows(IllegalArgumentException::class.java) { PlanEditor.save(source, "monday", "monday", day) }
        val oneDay = JSONObject(source).put("workouts", JSONArray().put(PlanEditor.day(source, "monday"))).toString()
        assertThrows(IllegalArgumentException::class.java) { PlanEditor.save(oneDay, "monday", "monday", null, rest = true) }
    }
    @Test fun newDayAndRestDayChangesUpdateSchedule() {
        val source = raw(); val day = PlanEditor.day(source, "sunday").put("exercises", JSONArray().put(PlanEditor.exercise(catalog().entries.first().exercise())))
        val updated = PlanEditor.save(source, "sunday", "sunday", day)
        assertEquals(7, PlanParser.parse(updated).workouts.size)
        assertFalse(JSONObject(updated).getJSONObject("schedule").has("rest_day"))
        val rest = PlanEditor.save(source, "monday", "monday", null, true)
        assertEquals(2, JSONObject(rest).getJSONObject("schedule").getJSONArray("rest_days").length())
    }
    @Test fun catalogueIsBroadAndKeepsActualVariantsDistinct() {
        val c = catalog()
        assertTrue(c.entries.size >= 880)
        assertEquals(c.entries.size, c.entries.map { it.id }.distinct().size)
        assertTrue(c.entries.map { it.equipment }.containsAll(listOf("Barbell", "Dumbbell", "Cable", "Bodyweight")))
        assertEquals("incline_dumbbell_press", c.match("imported_alias", "Incline DB bench press")?.id)
        assertNotEquals(c.match("", "Flat dumbbell bench press")?.id, c.match("", "Incline dumbbell press")?.id)
    }
    @Test fun scheduledAndPreviouslyDoneRemainDiscoverableAfterPlanRemoval() {
        val original = state()
        val chest = original.plan.workouts.first().exercises.first()
        val updatedRaw = PlanEditor.save(raw(), "monday", "monday", null, true)
        val s = original.copy(plan = PlanParser.parse(updatedRaw), sessions = listOf(Session("s", "monday", "Old", 1, 2, raw())),
            sets = listOf(LoggedSet("set", "s", chest.id, chest.name, chest.id, null, "Free weights", 20.0, 10, 1)))
        val items = catalog().items(s)
        val item = items.first { it.definition.id == chest.id }
        assertTrue(item.performed); assertTrue(item.scheduledDays.isEmpty())
        assertEquals(chest.id, item.exercise.id)
        assertTrue(ExerciseCatalog.search(items, "", "Previously done", "All equipment", "All muscles").any { it.definition.id == chest.id })
    }
    @Test fun aliasesReuseExistingIdentityAndDoNotMergeStoredSets() {
        val original = state(); val root = JSONObject(raw())
        val e = root.getJSONArray("workouts").getJSONObject(0).getJSONArray("exercises").getJSONObject(1)
        e.put("id", "my_old_incline").put("name", "Incline DB bench press")
        val s = original.copy(plan = PlanParser.parse(root.toString()))
        val items = catalog().items(s)
        val results = ExerciseCatalog.search(items, "incline db bench press", "My exercises", "All equipment", "All muscles")
        assertEquals(1, results.size)
        assertEquals("my_old_incline", results.single().exercise.id)
        assertTrue(results.single().relatedIds.contains("incline_dumbbell_press"))
    }
    @Test fun ambiguousNamesNeverChooseAnArbitraryIdentity() {
        val a = CatalogExercise("a", "First", listOf("Shared name"), "Cable", emptyList(), "strength", "", null, "test")
        val b = a.copy(id = "b", name = "Second")
        assertNull(ExerciseCatalog(listOf(a, b)).match("unknown", "shared name"))
    }
    @Test fun nameNormalisationIgnoresCaseAndPunctuationAndExpandsOnlyStandaloneAbbreviations() {
        assertEquals("incline dumbbell bench press", normalizeExerciseName("  Incline DB bench-press!  "))
        assertEquals("barbell back squat", normalizeExerciseName("BB back squat"))
        assertEquals("one arm dumbbell row", normalizeExerciseName("One-Arm DB Row"))
        assertEquals("dbl grip bbq", normalizeExerciseName("DBL grip BBQ"))
        assertEquals("a b c", normalizeExerciseName("a \t b\n\nc"))
        assertEquals("", normalizeExerciseName(" -- "))
    }
    @Test fun invalidTargetsAreRejected() {
        assertThrows(IllegalArgumentException::class.java) { PlanEditor.targets("0", "10", "90", false) }
        assertThrows(IllegalArgumentException::class.java) { PlanEditor.targets("2", "", "90", false) }
        assertThrows(IllegalArgumentException::class.java) { PlanEditor.targets("2", "10", "1.5", false) }
    }
}
