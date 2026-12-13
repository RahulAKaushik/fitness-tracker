package com.steadygym.model

import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

data class CatalogExercise(val id: String, val name: String, val aliases: List<String>, val equipment: String,
    val muscles: List<String>, val category: String, val instructions: String, val videoUrl: String?, val source: String) {
    fun exercise() = Exercise(id, name, Prescription(2, "10–12", 90, false), instructions, emptyList(), videoUrl)
    fun json() = JSONObject().put("id", id).put("name", name).put("aliases", JSONArray(aliases))
        .put("equipment", equipment).put("muscles", JSONArray(muscles)).put("category", category)
        .put("instructions", instructions).put("video_url", videoUrl ?: "").put("source", source)
    companion object {
        fun parse(o: JSONObject): CatalogExercise {
            val id = o.requiredText("id")
            require(id.matches(Regex("[a-zA-Z0-9_-]{1,100}"))) { "Invalid catalogue ID." }
            return CatalogExercise(id, o.requiredText("name"), o.optJSONArray("aliases").strings(),
                o.optString("equipment", "Unspecified"), o.optJSONArray("muscles").strings(), o.optString("category", "strength"),
                o.optString("instructions"), o.optString("video_url").takeIf { it.startsWith("https://") }, o.optString("source", "Custom"))
        }
    }
}

data class CatalogItem(val definition: CatalogExercise, val records: List<Exercise>, val scheduledDays: List<String>,
    val performed: Boolean, val custom: Boolean, val relatedIds: Set<String>) {
    val exercise: Exercise get() = records.firstOrNull() ?: definition.exercise()
    val personal: Boolean get() = scheduledDays.isNotEmpty() || performed || custom
    val searchText: String = normalizeExerciseName((listOf(definition.name, definition.equipment, definition.category) + definition.aliases + definition.muscles + records.map { it.name }).joinToString(" "))
}

// Compiled once: the catalogue is rebuilt after every action and each rebuild normalises hundreds of names.
private val DB_WORD = Regex("\\bdb\\b")
private val BB_WORD = Regex("\\bbb\\b")
private val NOT_ALPHANUMERIC = Regex("[^a-z0-9]+")
private val WHITESPACE = Regex("\\s+")

fun normalizeExerciseName(text: String): String = text.lowercase(Locale.ROOT)
    .replace(DB_WORD, "dumbbell").replace(BB_WORD, "barbell")
    .replace(NOT_ALPHANUMERIC, " ").trim().replace(WHITESPACE, " ")

/** Only exact normalized aliases link records. Similar names alone never merge loads or machine IDs. */
class ExerciseCatalog(val entries: List<CatalogExercise>) {
    private val byId = entries.associateBy { it.id }
    private val names = entries.flatMap { e -> (e.aliases + e.name).map { normalizeExerciseName(it) to e } }
        .groupBy({ it.first }, { it.second }).mapValues { (_, values) -> values.distinctBy { it.id } }
    fun match(id: String, name: String): CatalogExercise? = byId[id] ?: names[normalizeExerciseName(name)]?.singleOrNull()

    fun items(state: GymState): List<CatalogItem> {
        val definitions = (entries + state.customExercises).associateBy { it.id }.toMutableMap()
        val local = linkedMapOf<String, Exercise>()
        state.plan.workouts.forEach { w -> w.exercises.forEach { local.putIfAbsent(it.id, it) } }
        // Historical snapshots retain cues even after an exercise is removed from the current plan.
        val loggedIds = state.sets.map { it.exerciseId }.toSet()
        state.sessions.flatMap { listOfNotNull(it.workingJson, it.planJson) }.distinct().forEach { raw ->
            val plan = runCatching { PlanParser.parse(raw) }.getOrNull() ?: return@forEach
            plan.workouts.forEach { w -> w.exercises.forEach { e ->
                if (e.id in loggedIds) local.putIfAbsent(e.id, e)
                e.alternatives.filter { it.id in loggedIds }.forEach { a ->
                    local.putIfAbsent(a.id, Exercise(a.id, a.name, e.prescription, a.notes, emptyList(), a.videoUrl))
                }
            } }
        }
        state.sets.asReversed().forEach { s -> local.putIfAbsent(s.exerciseId, Exercise(s.exerciseId, s.exerciseName, Prescription(2, "10–12", 90, false), "", emptyList(), null)) }
        state.customExercises.forEach { local.putIfAbsent(it.id, it.exercise()) }
        val grouped = linkedMapOf<String, MutableList<Exercise>>()
        local.values.forEach { e ->
            val known = definitions[e.id] ?: match(e.id, e.name)
            val key = known?.id ?: e.id
            definitions.putIfAbsent(key, CatalogExercise(key, e.name, emptyList(), "Unspecified", emptyList(), "strength", e.cues, e.videoUrl, "Your plan"))
            grouped.getOrPut(key) { mutableListOf() }.add(e)
        }
        return definitions.values.map { d ->
            val records = grouped[d.id].orEmpty()
            val ids = records.map { it.id }.toSet() + d.id
            CatalogItem(d, records, state.plan.workouts.filter { w -> w.exercises.any { it.id in ids } }.map { it.day },
                ids.any { it in loggedIds }, state.customExercises.any { it.id == d.id }, ids)
        }.sortedWith(compareByDescending<CatalogItem> { it.personal }.thenBy { it.definition.name.lowercase(Locale.ROOT) })
    }

    companion object {
        fun parse(raw: String) = ExerciseCatalog(JSONArray(raw).objects().map(CatalogExercise::parse))
        fun search(items: List<CatalogItem>, query: String, scope: String, equipment: String, muscle: String): List<CatalogItem> {
            val normalizedQuery = normalizeExerciseName(query)
            val tokens = normalizedQuery.split(' ').filter(String::isNotBlank)
            return items.filter { item ->
                (when(scope) { "My exercises" -> item.personal; "Scheduled" -> item.scheduledDays.isNotEmpty(); "Previously done" -> item.performed; else -> true }) &&
                    (equipment == "All equipment" || item.definition.equipment == equipment) &&
                    (muscle == "All muscles" || muscle in item.definition.muscles) && tokens.all { it in item.searchText }
            }.sortedWith(compareByDescending<CatalogItem> { normalizeExerciseName(it.definition.name) == normalizedQuery }.thenByDescending { it.personal }.thenBy { it.definition.name })
        }
    }
}

private fun JSONArray?.strings(): List<String> = if (this == null) emptyList() else (0 until length()).map { getString(it) }
