package com.steadygym.model

import org.json.JSONObject
import java.net.URI

data class AppPreferences(val lastBackupAt: Long = 0, val reminderSessions: Int = 5, val dismissedAt: Long = 0,
    val kgStep: Double = 2.5, val repsStep: Int = 1, val restAlerts: Boolean = false) {
    fun json() = JSONObject().put("lastBackupAt", lastBackupAt).put("reminderSessions", reminderSessions)
        .put("dismissedAt", dismissedAt).put("kgStep", kgStep).put("repsStep", repsStep).put("restAlerts", restAlerts)
    fun backupDue(sessions: List<Session>) = reminderSessions > 0 && sessions.count { (it.endedAt ?: 0) > maxOf(lastBackupAt, dismissedAt) } >= reminderSessions
    companion object {
        fun parse(j: JSONObject): AppPreferences {
            val p = AppPreferences(j.optLong("lastBackupAt"), j.optInt("reminderSessions", 5), j.optLong("dismissedAt"),
                j.optDouble("kgStep", 2.5), j.optInt("repsStep", 1), j.optBoolean("restAlerts"))
            require(p.lastBackupAt >= 0 && p.dismissedAt >= 0 && p.reminderSessions in 0..100 && p.kgStep.isFinite() && p.kgStep in 0.1..100.0 && p.repsStep in 1..100) { "Invalid preferences." }
            return p
        }
    }
}

data class PersonalGuide(val exerciseId: String, val url: String, val cues: String) {
    fun json() = JSONObject().put("exerciseId", exerciseId).put("url", url).put("cues", cues)
    companion object {
        fun parse(j: JSONObject): PersonalGuide {
            val g = PersonalGuide(j.requiredText("exerciseId"), j.optString("url").trim(), j.optString("cues").trim())
            require(g.cues.length <= 10000 && g.url.length <= 2000) { "Guide is too long." }
            if (g.url.isNotBlank()) { val u = URI(g.url); require(u.scheme == "https" && !u.host.isNullOrBlank()) { "Use a complete HTTPS video link." } }
            return g
        }
    }
}

object PlanComparison {
    fun describe(old: TrainingPlan, next: TrainingPlan): List<String> = buildList {
        if (old.title != next.title) add("Plan name: ${old.title} → ${next.title}")
        if (old.prescriptionLabel != next.prescriptionLabel) add("Stage: ${old.prescriptionLabel} → ${next.prescriptionLabel}")
        val before = old.workouts.flatMap { w -> w.exercises.map { w.day to it } }
        val after = next.workouts.flatMap { w -> w.exercises.map { w.day to it } }
        val oldIds = before.map { it.second.id }.toSet(); val newIds = after.map { it.second.id }.toSet()
        if ((newIds - oldIds).isNotEmpty() && (oldIds - newIds).isNotEmpty()) add("Check replaced identities: some exercises have new IDs. If only their names changed, keep the original IDs in your export to retain continuity. No history will be merged automatically.")
        for (id in oldIds + newIds) {
            val a = before.filter { it.second.id == id }; val b = after.filter { it.second.id == id }
            val name = (b.firstOrNull() ?: a.first()).second.name
            if (a.isEmpty()) {
                add("Added: $name (${b.joinToString { it.first }})")
                val matches = before.filter { it.second.id !in newIds && normalizeExerciseName(it.second.name) == normalizeExerciseName(name) }
                if (matches.isNotEmpty()) add("Check identity: $name has a new ID ($id). Existing history will remain separate from ${matches.map { it.second.id }.distinct().joinToString()}.")
            } else if (b.isEmpty()) add("Removed: $name (${a.joinToString { it.first }})")
            else {
                if (a.map { it.first }.toSet() != b.map { it.first }.toSet()) add("Days changed: $name · ${a.joinToString { it.first }} → ${b.joinToString { it.first }}")
                if (a.first().second.name != b.first().second.name) add("Renamed: ${a.first().second.name} → $name (same ID)")
                for ((day, exercise) in b) {
                    val previous = a.firstOrNull { it.first == day }?.second ?: a.singleOrNull()?.second
                    if (previous != null && previous.prescription != exercise.prescription) add("Targets: $name ($day) · ${target(previous.prescription)} → ${target(exercise.prescription)}")
                    if (previous != null && (previous.cues != exercise.cues || previous.videoUrl != exercise.videoUrl || previous.alternatives != exercise.alternatives)) add("Guide or alternatives updated: $name ($day)")
                }
            }
        }
        for (day in PlanParser.days) {
            val a = old.workouts.find { it.day == day }; val b = next.workouts.find { it.day == day }
            if (a == null && b != null) add("$day: new workout (${b.label})")
            else if (a != null && b == null) add("$day: now a rest day")
            else if (a != null && b != null) {
                if (a.label != b.label || a.focus != b.focus || a.cardio != b.cardio) add("$day: workout name, focus or cardio changed")
                if (a.exercises.map { it.id }.toSet() == b.exercises.map { it.id }.toSet() && a.exercises.map { it.id } != b.exercises.map { it.id }) add("$day: exercise order changed")
            }
        }
        if (old.warmup != next.warmup || old.cooldown != next.cooldown || old.practice != next.practice || old.effort != next.effort || old.progression != next.progression || old.progressionRule != next.progressionRule) add("Warm-up, recovery or progression guidance changed")
        if (isEmpty()) add("No changes to the displayed routine. Other export metadata may differ.")
    }
    private fun target(p: Prescription) = "${p.sets} × ${p.reps}${if (p.perArm) " / arm" else ""}, ${p.restSeconds}s rest"
}
