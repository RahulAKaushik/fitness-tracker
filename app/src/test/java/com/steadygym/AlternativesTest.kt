package com.steadygym

import com.steadygym.model.*
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class AlternativesTest {
    private fun raw() = File("src/main/assets/starter_plan.json").readText()
    private fun catalog() = ExerciseCatalog.parse(File("src/main/assets/exercise_catalog.json").readText())
    private fun exercise(plan: String, day: String, id: String) = PlanParser.parse(plan).workouts.first { it.day == day }.exercises.first { it.id == id }
    private fun goblet() = PlanEditor.alternative(catalog().entries.first { it.name == "Goblet Squat" }.exercise())

    @Test fun addingOffersTheNewAlternativeOnThatExerciseOnly() {
        val before = raw()
        val after = PlanEditor.withAlternative(before, "monday", "machine_chest_press", goblet())
        val added = exercise(after, "monday", "machine_chest_press").alternatives
        assertEquals(listOf("Goblet Squat"), added.map { it.name })
        // Every other exercise and day is exactly as it was.
        for (day in PlanParser.days) {
            val a = PlanEditor.day(before, day).getJSONArray("exercises").objects().filter { it.getString("id") != "machine_chest_press" }.map { it.toString() }
            val b = PlanEditor.day(after, day).getJSONArray("exercises").objects().filter { it.getString("id") != "machine_chest_press" }.map { it.toString() }
            assertEquals(day, a, b)
        }
        assertEquals(JSONObject(before).getString("title"), JSONObject(after).getString("title"))
    }

    @Test fun anAlternativeIsAppendedAfterTheOnesTheExerciseAlreadyHas() {
        val before = exercise(raw(), "tuesday", "straight_arm_cable_pulldown").alternatives
        assertEquals(3, before.size)
        val after = exercise(PlanEditor.withAlternative(raw(), "tuesday", "straight_arm_cable_pulldown", goblet()), "tuesday", "straight_arm_cable_pulldown").alternatives
        assertEquals(before.map { it.id }, after.dropLast(1).map { it.id })
        assertEquals("Goblet Squat", after.last().name)
    }

    @Test fun theCatalogueEntrysNotesAndVideoTravelWithTheAlternative() {
        val entry = catalog().entries.first { it.videoUrl != null && it.instructions.isNotBlank() }
        val after = PlanEditor.withAlternative(raw(), "monday", "machine_chest_press", PlanEditor.alternative(entry.exercise()))
        val a = exercise(after, "monday", "machine_chest_press").alternatives.single()
        assertEquals(entry.id, a.id); assertEquals(entry.name, a.name)
        assertEquals(entry.instructions, a.notes); assertEquals(entry.videoUrl, a.videoUrl)
    }

    @Test fun anAlternativeCannotBeAddedTwiceOrBeTheExerciseItself() {
        val once = PlanEditor.withAlternative(raw(), "monday", "machine_chest_press", goblet())
        assertThrows(IllegalArgumentException::class.java) { PlanEditor.withAlternative(once, "monday", "machine_chest_press", goblet()) }
        val self = JSONObject().put("id", "machine_chest_press").put("name", "Machine chest press")
        assertThrows(IllegalArgumentException::class.java) { PlanEditor.withAlternative(raw(), "monday", "machine_chest_press", self) }
    }

    @Test fun anAlternativeThatLeavesOutItsIdIsRecognisedByItsName() {
        // The example plan lists "Machine pullover" without an id; the parser makes one from the exercise id and the name.
        val duplicate = JSONObject().put("name", "Machine pullover")
        assertThrows(IllegalArgumentException::class.java) { PlanEditor.withAlternative(raw(), "tuesday", "straight_arm_cable_pulldown", duplicate) }
        val rawAlternatives = PlanEditor.day(raw(), "tuesday").getJSONArray("exercises").objects().first { it.getString("id") == "straight_arm_cable_pulldown" }.getJSONArray("alternatives").objects()
        val parsed = exercise(raw(), "tuesday", "straight_arm_cable_pulldown").alternatives
        assertEquals(parsed.map { it.id }, rawAlternatives.map { PlanParser.alternativeId("straight_arm_cable_pulldown", it) })
    }

    @Test fun anExerciseThatIsNotInThatWorkoutIsRefusedAndNothingChanges() {
        val before = raw()
        assertThrows(IllegalArgumentException::class.java) { PlanEditor.withAlternative(before, "monday", "lat_pulldown", goblet()) }
        assertThrows(IllegalArgumentException::class.java) { PlanEditor.withAlternative(before, "sunday", "machine_chest_press", goblet()) }
        assertEquals(before, raw())
    }

    @Test fun removingByPositionKeepsTheOthersInOrder() {
        val ex = PlanEditor.day(raw(), "tuesday").getJSONArray("exercises").objects().first { it.getString("id") == "straight_arm_cable_pulldown" }
        val names = ex.getJSONArray("alternatives").objects().map { it.getString("name") }
        val without = PlanEditor.removeAlternativeAt(ex, 1)
        assertEquals(listOf(names[0], names[2]), without.getJSONArray("alternatives").objects().map { it.getString("name") })
        assertEquals(names, ex.getJSONArray("alternatives").objects().map { it.getString("name") }) // the original is not modified
        assertThrows(IllegalArgumentException::class.java) { PlanEditor.removeAlternativeAt(ex, 3) }
        assertThrows(IllegalArgumentException::class.java) { PlanEditor.removeAlternativeAt(ex, -1) }
    }

    @Test fun anEditedDayWithAddedAndRemovedAlternativesSavesAsAValidPlan() {
        val day = PlanEditor.day(raw(), "tuesday")
        val rows = day.getJSONArray("exercises").objects().toMutableList()
        val i = rows.indexOfFirst { it.getString("id") == "straight_arm_cable_pulldown" }
        rows[i] = PlanEditor.addAlternative(PlanEditor.removeAlternativeAt(rows[i], 0), goblet())
        day.put("exercises", JSONArray(rows))
        val saved = PlanEditor.save(raw(), "tuesday", "tuesday", day)
        assertEquals(listOf("Dumbbell pullover", "Single-arm cable lat pulldown", "Goblet Squat"), exercise(saved, "tuesday", "straight_arm_cable_pulldown").alternatives.map { it.name })
    }
}
