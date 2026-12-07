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
