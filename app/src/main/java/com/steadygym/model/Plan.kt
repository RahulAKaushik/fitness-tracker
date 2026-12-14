package com.steadygym.model

import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.util.Locale

data class Prescription(val sets: Int, val reps: String, val restSeconds: Int, val perArm: Boolean)
data class Alternative(val id: String, val name: String, val notes: String, val videoUrl: String?)
data class Exercise(
    val id: String, val name: String, val prescription: Prescription, val cues: String,
    val alternatives: List<Alternative>, val videoUrl: String?
)
data class Workout(val day: String, val label: String, val focus: String, val exercises: List<Exercise>, val cardio: String)
data class TrainingPlan(
    val title: String, val workouts: List<Workout>, val warmup: String, val cooldown: String,
    val practice: String, val effort: String, val progression: List<Pair<String, String>>,
    val progressionRule: String, val prescriptionLabel: String, val raw: String
)

object PlanParser {
    val days = listOf("monday", "tuesday", "wednesday", "thursday", "friday", "saturday", "sunday")
    const val MAX_BYTES = 2 * 1024 * 1024

    fun parse(raw: String): TrainingPlan {
        require(raw.toByteArray().size <= MAX_BYTES) { "Plan is too large. Maximum size is 2 MB." }
        try {
            val root = JSONObject(raw)
            require(root.getString("schema_version").substringBefore('.') == "1") { "Unsupported schema_version. Use version 1.0.0." }
            val title = root.requiredText("title")
            var usesWeek2 = false
            val workouts = root.getJSONArray("workouts").objects().map { w ->
                val day = w.requiredText("day").lowercase(Locale.ROOT)
                require(day in days) { "Unknown day: $day. Use a weekday name." }
                val exercises = w.getJSONArray("exercises").objects().map { e ->
                    val id = e.requiredText("id")
                    require(id.matches(Regex("[a-zA-Z0-9_-]{1,100}"))) { "Exercise IDs must use letters, numbers, underscores or hyphens." }
                    val p = e.optJSONObject("prescription") ?: e.optJSONObject("week_2")
                        ?: error("${e.optString("name")}: missing prescription or week_2.")
                    if (!e.has("prescription") && e.has("week_2")) usesWeek2 = true
                    val sets = p.getInt("working_sets")
                    val rest = p.getInt("rest_seconds")
                    require(sets in 1..30 && rest in 0..1800) { "$id: sets must be 1–30 and rest 0–1800 seconds." }
                    require(p.getDouble("working_sets") == sets.toDouble() && p.getDouble("rest_seconds") == rest.toDouble()) { "$id: sets and rest must be whole numbers." }
                    val alternatives = e.optJSONArray("alternatives").objects().map { a ->
                        val name = a.requiredText("name")
                        val aid = alternativeId(id, a)
                        require(aid != id && aid.matches(Regex("[a-zA-Z0-9_-]{1,200}"))) { "Invalid alternative ID for $name." }
                        Alternative(aid, name, listOf(a.optString("reason"), a.optString("notes")).filter { it.isNotBlank() }.joinToString("\n"), video(a))
                    }
                    require(alternatives.map { it.id }.distinct().size == alternatives.size) { "$id has duplicate alternative IDs." }
                    Exercise(id, e.requiredText("name"), Prescription(sets, p.requiredText("reps"), rest, p.optBoolean("per_arm")), e.optString("technique_cues"), alternatives, video(e))
                }
                require(exercises.isNotEmpty() && exercises.size <= 60) { "$day needs between 1 and 60 exercises." }
                require(exercises.map { it.id }.distinct().size == exercises.size) { "$day has duplicate exercise IDs." }
                val cardio = w.optJSONObject("cardio")
                Workout(day, w.requiredText("label"), w.optString("focus"), exercises,
                    cardio?.let { listOf(it.optString("type"), it.optString("minutes").takeIf(String::isNotBlank)?.plus(" min") ?: "", it.optString("intensity")).filter(String::isNotBlank).joinToString(" · ") } ?: "")
            }
            require(workouts.isNotEmpty() && workouts.size <= 7) { "Include between 1 and 7 workout days." }
            require(workouts.map { it.day }.distinct().size == workouts.size) { "Each weekday can appear only once." }
            val template = root.optJSONObject("session_template") ?: JSONObject()
            val effort = root.optJSONObject("effort_week_2")
            return TrainingPlan(title, workouts,
                template.optString("warmup_minutes").ifBlank { "5–7" },
                template.optString("cooldown_minutes").ifBlank { "2–3" },
                template.optString("first_compound_practice_sets"),
                effort?.let { listOf(it.optString("repetitions_in_reserve").takeIf(String::isNotBlank)?.plus(" reps in reserve") ?: "", it.optString("notes")).filter(String::isNotBlank).joinToString(". ") } ?: "",
                root.optJSONArray("week_progression").objects().map { "Week ${it.optString("week").ifBlank { it.optString("weeks") }}" to it.requiredText("instruction") },
                root.optString("progression_rule"),
                root.optString("prescription_label").ifBlank { if (usesWeek2) "Week 2 baseline" else "Current plan" }, raw)
        } catch (e: Exception) {
            throw IllegalArgumentException(e.message ?: "Invalid plan JSON. Check the export format.", e)
        }
    }

    /** The id of an alternative: the one the plan gives it, or one made from the exercise id and the alternative's name. */
    fun alternativeId(exerciseId: String, alternative: JSONObject): String =
        alternative.optString("id").ifBlank { "${exerciseId}_alt_${alternative.optString("name").trim().lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]+"), "_").trim('_')}" }

    private fun video(obj: JSONObject): String? = obj.optString("video_url").takeIf { it.isNotBlank() }?.also {
        val uri = URI(it)
        require(uri.scheme == "https" && !uri.host.isNullOrBlank()) { "video_url must be a valid HTTPS link." }
    }
}

fun JSONArray?.objects(): List<JSONObject> = if (this == null) emptyList() else (0 until length()).map { getJSONObject(it) }
fun JSONObject.requiredText(key: String): String {
    require(has(key) && !isNull(key)) { "Missing $key." }
    return getString(key).trim().also { require(it.isNotEmpty() && it.length <= 10000) { "$key must contain text (up to 10,000 characters)." } }
}

data class Machine(val id: String, val exerciseId: String, val name: String, val notes: String, val photo: String?)

/** What happens to the sets logged on a machine that is being removed. */
sealed interface SetsOfRemovedMachine {
    /** The sets stay and now belong to another machine of the same exercise, under that machine's name. */
    data class MoveToMachine(val machineId: String) : SetsOfRemovedMachine
    /** The sets stay and are recorded as free weights, like any set logged without a machine. */
    data object FreeWeights : SetsOfRemovedMachine
    /** The sets are deleted for good. */
    data object Delete : SetsOfRemovedMachine
}

object MachineRemoval {
    private val spaces = Regex("\\s+")
    private fun key(m: Machine) = m.name.trim().lowercase(Locale.ROOT).replace(spaces, " ")

    /**
     * The machine to offer first when the sets of [machine] have to go somewhere: another machine of the same
     * exercise with the same name (the usual cause is adding one twice), otherwise the one with the most logged sets.
     * Null when there is no other machine, which means free weights.
     */
    fun suggestedTarget(machine: Machine, machines: List<Machine>, sets: List<LoggedSet>): String? {
        val others = machines.filter { it.exerciseId == machine.exerciseId && it.id != machine.id }
        others.firstOrNull { key(it) == key(machine) }?.let { return it.id }
        return others.maxWithOrNull(compareBy<Machine> { m -> sets.count { it.machineId == m.id } }.thenByDescending { it.name.lowercase(Locale.ROOT) })?.id
    }
}
data class Session(val id: String, val day: String, val label: String, val startedAt: Long, val endedAt: Long?, val planJson: String,
    val workingJson: String? = null, val skipped: Set<String> = emptySet()) {
    val currentPlanJson: String get() = workingJson ?: planJson
}
data class LoggedSet(val id: String, val sessionId: String, val exerciseId: String, val exerciseName: String,
    val slotId: String, val machineId: String?, val machineName: String, val weight: Double, val reps: Int, val loggedAt: Long)
data class GymState(val plan: TrainingPlan, val machines: List<Machine>, val sessions: List<Session>, val sets: List<LoggedSet>,
    val customExercises: List<CatalogExercise> = emptyList(), val catalogItems: List<CatalogItem> = emptyList(),
    val preferences: AppPreferences = AppPreferences(), val guides: List<PersonalGuide> = emptyList(), val previousPlan: String? = null) {
    val active: Session? get() = sessions.firstOrNull { it.endedAt == null }
}

object SetValidation {
    fun parse(weight: String, reps: String): Pair<Double, Int> {
        val w = weight.trim().replace(',', '.').toDoubleOrNull()
        val r = reps.trim().toIntOrNull()
        require(w != null && w.isFinite() && w in 0.0..2000.0) { "Enter a weight from 0 to 2,000 kg." }
        require(r != null && r in 1..1000) { "Enter whole-number reps from 1 to 1,000." }
        return w to r
    }
}
