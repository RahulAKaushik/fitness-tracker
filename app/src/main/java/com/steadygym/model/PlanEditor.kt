package com.steadygym.model

import org.json.JSONArray
import org.json.JSONObject

/** Edits only the selected day; raw metadata, cardio and unrelated prescriptions survive. */
object PlanEditor {
    fun day(raw: String, day: String): JSONObject = JSONObject(raw).getJSONArray("workouts").objects()
        .firstOrNull { it.getString("day") == day }
        ?: JSONObject().put("day", day).put("label", "My workout").put("focus", "").put("exercises", JSONArray())

    fun save(raw: String, source: String, target: String, draft: JSONObject?, rest: Boolean = false): String {
        require(source in PlanParser.days && target in PlanParser.days) { "Choose a valid weekday." }
        val root = JSONObject(raw)
        val days = root.getJSONArray("workouts").objects().associateBy { it.getString("day") }.toMutableMap()
        val original = days.remove(source)
        if (!rest) {
            require(draft != null) { "Missing workout." }
            if (target != source) {
                val displaced = days.remove(target)
                // Occupied days swap; a new workout on a rest day can also swap into an occupied day.
                if (displaced != null) days[source] = displaced.put("day", source)
            }
            days[target] = JSONObject(draft.toString()).put("day", target)
        } else require(original != null) { "This day is already a rest day." }
        root.put("workouts", JSONArray(PlanParser.days.mapNotNull { days[it] }))
        val schedule = root.optJSONObject("schedule") ?: JSONObject()
        schedule.put("training_days", JSONArray(PlanParser.days.filter { it in days }))
        val restDays = PlanParser.days.filter { it !in days }
        schedule.put("rest_days", JSONArray(restDays))
        if (restDays.size == 1) schedule.put("rest_day", restDays.single()) else schedule.remove("rest_day")
        root.put("schedule", schedule)
        return root.toString().also { PlanParser.parse(it) }
    }

    fun exercise(e: Exercise): JSONObject = JSONObject().put("id", e.id).put("name", e.name)
        .put("technique_cues", e.cues).put("video_url", e.videoUrl ?: "")
        .put("prescription", prescription(e.prescription))
        .put("alternatives", JSONArray(e.alternatives.map { a -> JSONObject().put("id", a.id).put("name", a.name).put("notes", a.notes).put("video_url", a.videoUrl ?: "") }))

    /** A library entry as stored in a routine, where it is offered as a replacement for another exercise. */
    fun alternative(e: Exercise): JSONObject = JSONObject().put("id", e.id).put("name", e.name)
        .put("notes", e.cues).put("video_url", e.videoUrl ?: "")

    /** Copy of the exercise JSON with [alternative] added. Alternatives never repeat, and none is the exercise itself. */
    fun addAlternative(exercise: JSONObject, alternative: JSONObject): JSONObject {
        val parent = exercise.getString("id")
        val id = PlanParser.alternativeId(parent, alternative)
        require(id != parent) { "That is already this exercise." }
        val existing = exercise.optJSONArray("alternatives").objects()
        require(existing.none { PlanParser.alternativeId(parent, it) == id }) { "That alternative is already added." }
        return JSONObject(exercise.toString()).put("alternatives", JSONArray(existing + alternative))
    }

    /** Copy of the exercise JSON without its alternative number [index]. Alternatives are found by position because plans may leave their ids out. */
    fun removeAlternativeAt(exercise: JSONObject, index: Int): JSONObject {
        val existing = exercise.optJSONArray("alternatives").objects()
        require(index in existing.indices) { "That alternative no longer exists." }
        return JSONObject(exercise.toString()).put("alternatives", JSONArray(existing.filterIndexed { i, _ -> i != index }))
    }

    /** The routine [raw] with [alternative] added to exercise [exerciseId] of [day]; everything else is left exactly as it was. */
    fun withAlternative(raw: String, day: String, exerciseId: String, alternative: JSONObject): String {
        val root = JSONObject(raw)
        val workout = root.getJSONArray("workouts").objects().firstOrNull { it.getString("day") == day }
        val exercises = workout?.getJSONArray("exercises").objects()
        val index = exercises.indexOfFirst { it.getString("id") == exerciseId }
        require(workout != null && index >= 0) { "That exercise is no longer in this workout." }
        workout.put("exercises", JSONArray(exercises.toMutableList().also { it[index] = addAlternative(it[index], alternative) }))
        return root.toString().also { PlanParser.parse(it) }
    }

    fun prescription(p: Prescription): JSONObject = JSONObject().put("working_sets", p.sets).put("reps", p.reps)
        .put("rest_seconds", p.restSeconds).put("per_arm", p.perArm)

    fun targets(sets: String, reps: String, rest: String, perArm: Boolean): Prescription {
        val s = sets.toIntOrNull(); val r = rest.toIntOrNull()
        require(s != null && s in 1..30) { "Sets must be a whole number from 1 to 30." }
        require(r != null && r in 0..1800) { "Rest must be a whole number from 0 to 1,800 seconds." }
        require(reps.isNotBlank() && reps.length <= 40) { "Enter a rep target, for example 8–12." }
        return Prescription(s, reps.trim(), r, perArm)
    }
}
