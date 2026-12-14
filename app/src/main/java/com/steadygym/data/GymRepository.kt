package com.steadygym.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.steadygym.model.*
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

private class GymDatabase(context: Context) : SQLiteOpenHelper(context, "steady-gym.db", null, 3) {
    override fun onConfigure(db: SQLiteDatabase) { db.setForeignKeyConstraintsEnabled(true) }
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE plan (id INTEGER PRIMARY KEY CHECK(id=1), json TEXT NOT NULL)")
        db.execSQL("CREATE TABLE machines (id TEXT PRIMARY KEY, exercise_id TEXT NOT NULL, name TEXT NOT NULL, notes TEXT NOT NULL, photo TEXT)")
        db.execSQL("CREATE TABLE sessions (id TEXT PRIMARY KEY, day TEXT NOT NULL, label TEXT NOT NULL, started INTEGER NOT NULL, ended INTEGER, plan_json TEXT NOT NULL)")
        db.execSQL("CREATE UNIQUE INDEX single_active_session ON sessions ((1)) WHERE ended IS NULL")
        db.execSQL("CREATE TABLE sets (id TEXT PRIMARY KEY, session_id TEXT NOT NULL REFERENCES sessions(id), exercise_id TEXT NOT NULL, exercise_name TEXT NOT NULL, slot_id TEXT NOT NULL, machine_id TEXT REFERENCES machines(id), machine_name TEXT NOT NULL, weight REAL NOT NULL CHECK(weight>=0), reps INTEGER NOT NULL CHECK(reps>0), logged INTEGER NOT NULL)")
        db.execSQL("CREATE INDEX sets_exercise_machine ON sets(exercise_id, machine_id, logged)")
        db.execSQL("CREATE INDEX sets_session ON sets(session_id)")
        createCatalog(db)
        createExtras(db)
    }
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) createCatalog(db)
        if (oldVersion < 3) createExtras(db)
    }
    private fun createExtras(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE app_meta (key TEXT PRIMARY KEY, value TEXT NOT NULL)")
        db.execSQL("CREATE TABLE personal_guides (exercise_id TEXT PRIMARY KEY, json TEXT NOT NULL)")
        db.execSQL("ALTER TABLE sessions ADD COLUMN working_json TEXT")
        db.execSQL("ALTER TABLE sessions ADD COLUMN skipped TEXT NOT NULL DEFAULT '[]'")
    }
    private fun createCatalog(db: SQLiteDatabase) { db.execSQL("CREATE TABLE custom_exercises (id TEXT PRIMARY KEY, json TEXT NOT NULL)") }
}

/** Stored as the machine name of every set logged without a machine. */
const val FREE_WEIGHTS = "Free weights / no machine"

/** Plan imports never modify historical rows. Each session holds its own plan snapshot. */
class GymRepository(private val context: Context) {
    private val helper = GymDatabase(context)
    private val db get() = helper.writableDatabase
    private val catalog by lazy { ExerciseCatalog.parse(context.assets.open("exercise_catalog.json").bufferedReader().use { it.readText() }) }
    val photoDir get() = File(context.filesDir, "machines").apply { mkdirs() }

    fun read(): GymState {
        val raw = db.rawQuery("SELECT json FROM plan WHERE id=1", null).use { if (it.moveToFirst()) it.getString(0) else null }
            ?: context.assets.open("starter_plan.json").bufferedReader().use { it.readText() }.also { importPlan(it) }
        val state = GymState(PlanParser.parse(raw),
            db.rawQuery("SELECT * FROM machines ORDER BY name COLLATE NOCASE", null).collect { toMachine() },
            db.rawQuery("SELECT * FROM sessions ORDER BY started DESC", null).collect { toSession() },
            db.rawQuery("SELECT * FROM sets ORDER BY logged ASC, rowid ASC", null).collect { LoggedSet(s("id"), s("session_id"), s("exercise_id"), s("exercise_name"), s("slot_id"), nullable("machine_id"), s("machine_name"), getDouble(getColumnIndexOrThrow("weight")), getInt(getColumnIndexOrThrow("reps")), l("logged")) },
            db.rawQuery("SELECT json FROM custom_exercises ORDER BY id", null).collect { CatalogExercise.parse(JSONObject(getString(0))) })
        return state.copy(catalogItems = catalog.items(state), preferences = preferences(),
            guides = db.rawQuery("SELECT json FROM personal_guides", null).collect { PersonalGuide.parse(JSONObject(getString(0))) }, previousPlan = meta("previous_plan"))
    }

    fun editDay(expectedPlan: String, source: String, target: String, draft: String?, rest: Boolean) = transaction {
        val current = db.rawQuery("SELECT json FROM plan WHERE id=1", null).use { check(it.moveToFirst()); it.getString(0) }
        require(current == expectedPlan) { "Your plan changed while editing. Reopen the day to use the updated plan." }
        importPlan(PlanEditor.save(current, source, target, draft?.let(::JSONObject), rest))
    }

    fun saveCustom(name: String, equipment: String, muscle: String, notes: String): String {
        require(name.trim().length in 2..100) { "Use an exercise name between 2 and 100 characters." }
        require(notes.length <= 10000) { "Instructions are too long." }
        val normalized = normalizeExerciseName(name)
        require(read().catalogItems.none { item -> (item.definition.aliases + item.definition.name + item.records.map { it.name }).any { normalizeExerciseName(it) == normalized } }) { "This exercise already exists. Choose the existing entry from search." }
        val id = "custom_${UUID.randomUUID().toString().replace('-', '_')}"
        val e = CatalogExercise(id, name.trim(), emptyList(), equipment.ifBlank { "Unspecified" }, listOf(muscle).filter(String::isNotBlank), "strength", notes.trim(), null, "Custom")
        db.insertOrThrow("custom_exercises", null, values("id" to id, "json" to e.json().toString()))
        return id
    }

    fun importPlan(raw: String) = transaction {
        PlanParser.parse(raw)
        val previous = db.rawQuery("SELECT json FROM plan WHERE id=1", null).use { if (it.moveToFirst()) it.getString(0) else null }
        if (previous != null && previous != raw) putMeta("previous_plan", previous)
        db.insertWithOnConflict("plan", null, values("id" to 1, "json" to raw), SQLiteDatabase.CONFLICT_REPLACE)
    }

    // Targeted lookups. read() loads the whole history and rebuilds the catalogue, which is far too much work
    // for a question like "is a workout active?", so the logging paths use these instead.
    /** The stored routine JSON. On a brand-new database this seeds the example plan first, as read() does. */
    fun currentPlanRaw(): String = db.rawQuery("SELECT json FROM plan WHERE id=1", null).use { if (it.moveToFirst()) it.getString(0) else null } ?: read().plan.raw
    /** The weekday of the unfinished workout, or null when none is active. */
    fun activeDay(): String? = db.rawQuery("SELECT day FROM sessions WHERE ended IS NULL", null).use { if (it.moveToFirst()) it.getString(0) else null }
    private fun machineById(id: String): Machine? = db.rawQuery("SELECT * FROM machines WHERE id=?", arrayOf(id)).collect { toMachine() }.firstOrNull()
    private fun activeSessionId(): String? = db.rawQuery("SELECT id FROM sessions WHERE ended IS NULL", null).use { if (it.moveToFirst()) it.getString(0) else null }
    private fun sessionById(id: String): Session? = db.rawQuery("SELECT * FROM sessions WHERE id=?", arrayOf(id)).collect { toSession() }.firstOrNull()

    private fun meta(key: String): String? = db.rawQuery("SELECT value FROM app_meta WHERE key=?", arrayOf(key)).use { if (it.moveToFirst()) it.getString(0) else null }
    private fun putMeta(key: String, value: String) { db.insertWithOnConflict("app_meta", null, values("key" to key, "value" to value), SQLiteDatabase.CONFLICT_REPLACE) }
    fun preferences() = AppPreferences.parse(JSONObject(meta("preferences") ?: "{}"))
    fun savePreferences(p: AppPreferences) { putMeta("preferences", AppPreferences.parse(p.json()).json().toString()) }
    fun markBackupSuccessful() { savePreferences(preferences().copy(lastBackupAt = System.currentTimeMillis())) }
    fun dismissBackupReminder() { savePreferences(preferences().copy(dismissedAt = System.currentTimeMillis())) }
    fun rollbackPlan() = transaction {
        val previous = meta("previous_plan") ?: error("No previous routine to restore.")
        importPlan(previous)
        db.delete("app_meta", "key=?", arrayOf("previous_plan"))
    }
    fun saveGuide(guide: PersonalGuide) {
        val g = PersonalGuide.parse(guide.json())
        if (g.url.isBlank() && g.cues.isBlank()) db.delete("personal_guides", "exercise_id=?", arrayOf(g.exerciseId))
        else db.insertWithOnConflict("personal_guides", null, values("exercise_id" to g.exerciseId, "json" to g.json().toString()), SQLiteDatabase.CONFLICT_REPLACE)
    }
    fun editSession(id: String, expected: String, draft: String, skipped: Set<String>) = transaction {
        val session = sessionById(id) ?: throw IllegalArgumentException("The session changed. Reopen its editor.")
        require(session.endedAt == null && session.currentPlanJson == expected) { "The session changed. Reopen its editor." }
        val raw = PlanEditor.save(expected, session.day, session.day, JSONObject(draft))
        val workout = PlanParser.parse(raw).workouts.first { it.day == session.day }
        require(skipped.all { id -> workout.exercises.any { it.id == id } }) { "Invalid skipped exercise." }
        db.update("sessions", values("label" to workout.label, "working_json" to raw, "skipped" to JSONArray(skipped.toList()).toString()), "id=?", arrayOf(id))
    }
    /**
     * Offers [alternative] as a replacement for exercise [slotId] of [day]. [toRoutine] saves it in the weekly routine,
     * so it is there in future workouts; [sessionId] (an unfinished workout of that day) adds it to that workout's own
     * copy of the plan, which the routine does not reach. Both happen together or not at all. Existing sets, machines
     * and every other exercise are untouched.
     */
    fun addAlternative(day: String, slotId: String, alternative: JSONObject, toRoutine: Boolean, sessionId: String?) = transaction {
        require(toRoutine || sessionId != null) { "Choose where to save the alternative." }
        if (toRoutine) importPlan(PlanEditor.withAlternative(currentPlanRaw(), day, slotId, alternative))
        if (sessionId != null) {
            val session = sessionById(sessionId) ?: throw IllegalArgumentException("This workout no longer exists.")
            require(session.endedAt == null && session.day == day) { "This workout has ended." }
            db.update("sessions", values("working_json" to PlanEditor.withAlternative(session.currentPlanJson, day, slotId, alternative)), "id=?", arrayOf(sessionId))
        }
    }

    fun reopenSession(id: String) = transaction {
        require(activeSessionId() == null) { "Finish your current workout before reopening another." }
        require(db.update("sessions", values("ended" to null), "id=? AND ended IS NOT NULL", arrayOf(id)) == 1) { "Workout cannot be reopened." }
    }

    fun start(day: String): String = transaction {
        activeSessionId() ?: run {
            val raw = currentPlanRaw()
            val workout = PlanParser.parse(raw).workouts.first { it.day == day }
            val id = UUID.randomUUID().toString()
            db.insertOrThrow("sessions", null, values("id" to id, "day" to day, "label" to workout.label, "started" to System.currentTimeMillis(), "ended" to null, "plan_json" to raw))
            id
        }
    }

    fun finish(sessionId: String) {
        db.update("sessions", values("ended" to System.currentTimeMillis()), "id=? AND ended IS NULL", arrayOf(sessionId))
    }

    fun saveSet(sessionId: String, exerciseId: String, exerciseName: String, slotId: String, machine: Machine?, weight: Double, reps: Int, editing: LoggedSet? = null): String {
        SetValidation.parse(weight.toString(), reps.toString())
        require(machine == null || machine.exerciseId == exerciseId) { "This machine belongs to a different exercise." }
        val cv = values("id" to (editing?.id ?: UUID.randomUUID().toString()), "session_id" to sessionId,
            "exercise_id" to exerciseId, "exercise_name" to exerciseName, "slot_id" to slotId,
            "machine_id" to machine?.id, "machine_name" to (editing?.machineName ?: machine?.name ?: FREE_WEIGHTS),
            "weight" to weight, "reps" to reps, "logged" to (editing?.loggedAt ?: System.currentTimeMillis()))
        if (editing == null) {
            val session = sessionById(sessionId) ?: throw IllegalArgumentException("This workout no longer exists.")
            require(session.endedAt == null && slotId !in session.skipped) { "Reopen or unskip this exercise before logging." }
        }
        if (editing == null) db.insertOrThrow("sets", null, cv)
        else require(db.update("sets", cv, "id=? AND session_id=?", arrayOf(editing.id, sessionId)) == 1) { "Set no longer exists." }
        return cv.getAsString("id")
    }

    fun deleteSet(id: String) { db.delete("sets", "id=?", arrayOf(id)) }

    fun saveMachine(exerciseId: String, name: String, notes: String, photo: String?, id: String = UUID.randomUUID().toString()): String {
        require(name.isNotBlank() && name.length <= 100) { "Give the machine a name (up to 100 characters)." }
        require(notes.length <= 2000) { "Machine notes are too long." }
        val cv = values("id" to id, "exercise_id" to exerciseId, "name" to name.trim(), "notes" to notes.trim(), "photo" to photo)
        if (db.update("machines", cv, "id=?", arrayOf(id)) == 0) db.insertOrThrow("machines", null, cv)
        if (!db.inTransaction()) removeUnusedPhotos()
        return id
    }

    /**
     * Removes a machine, with its notes and photo. A machine that has logged sets cannot simply vanish (the sets
     * point at it), so [then] says where they go; it is required exactly when there are sets. All of it happens in
     * one transaction: either the machine is gone and its sets are dealt with, or nothing changed.
     * Returns the ids of the sets that were deleted, so the caller can drop anything that refers to them.
     */
    fun removeMachine(id: String, then: SetsOfRemovedMachine? = null): List<String> {
        val deleted = transaction {
            val machine = machineById(id) ?: throw IllegalArgumentException("This machine no longer exists.")
            val used = db.rawQuery("SELECT id FROM sets WHERE machine_id=?", arrayOf(id)).collect { getString(0) }
            var gone = emptyList<String>()
            if (used.isNotEmpty()) when (then) {
                null -> throw IllegalArgumentException("Choose what happens to the logged sets of this machine.")
                is SetsOfRemovedMachine.MoveToMachine -> {
                    val target = machineById(then.machineId)
                    require(target != null && target.id != id && target.exerciseId == machine.exerciseId) { "Choose another machine for the same exercise." }
                    db.update("sets", values("machine_id" to target.id, "machine_name" to target.name), "machine_id=?", arrayOf(id))
                }
                SetsOfRemovedMachine.FreeWeights -> db.update("sets", values("machine_id" to null, "machine_name" to FREE_WEIGHTS), "machine_id=?", arrayOf(id))
                SetsOfRemovedMachine.Delete -> { db.delete("sets", "machine_id=?", arrayOf(id)); gone = used }
            }
            check(db.delete("machines", "id=?", arrayOf(id)) == 1) { "The machine could not be removed." }
            gone
        }
        removeUnusedPhotos()
        return deleted
    }

    fun exportBackup(output: OutputStream) {
        val state = read()
        val root = JSONObject().put("backup_version", 3).put("plan", JSONObject(state.plan.raw))
        root.put("preferences", state.preferences.json()).put("personal_guides", JSONArray(state.guides.map { it.json() }))
        root.put("previous_plan", state.previousPlan?.let(::JSONObject) ?: JSONObject.NULL)
        root.put("custom_exercises", JSONArray(state.customExercises.map { it.json() }))
        root.put("machines", JSONArray(state.machines.map { JSONObject().put("id", it.id).put("exerciseId", it.exerciseId).put("name", it.name).put("notes", it.notes).put("photo", it.photo ?: JSONObject.NULL) }))
        root.put("sessions", JSONArray(state.sessions.map { JSONObject().put("id", it.id).put("day", it.day).put("label", it.label).put("started", it.startedAt).put("ended", it.endedAt ?: JSONObject.NULL).put("plan", JSONObject(it.planJson)).put("working_plan", it.workingJson?.let(::JSONObject) ?: JSONObject.NULL).put("skipped", JSONArray(it.skipped.toList())) }))
        root.put("sets", JSONArray(state.sets.map { JSONObject().put("id", it.id).put("sessionId", it.sessionId).put("exerciseId", it.exerciseId).put("exerciseName", it.exerciseName).put("slotId", it.slotId).put("machineId", it.machineId ?: JSONObject.NULL).put("machineName", it.machineName).put("weight", it.weight).put("reps", it.reps).put("logged", it.loggedAt) }))
        val data = root.toString().toByteArray()
        val photos = state.machines.mapNotNull { it.photo }.distinct().map { File(photoDir, it) }
        require(data.size <= 16 * 1024 * 1024 && photos.size <= 2000 && photos.sumOf { it.length() } + data.size <= 256L * 1024 * 1024) { "This backup exceeds the supported size. Your data is still safe on this device." }
        require(photos.all { it.isFile && it.length() <= 16 * 1024 * 1024 }) { "A machine photo is missing or too large. Update that machine before backing up." }
        ZipOutputStream(output).use { zip ->
            zip.putNextEntry(ZipEntry("data.json")); zip.write(data); zip.closeEntry()
            photos.forEach { file ->
                zip.putNextEntry(ZipEntry("photos/${file.name}")); file.inputStream().use { it.copyTo(zip) }; zip.closeEntry()
            }
        }
    }

    /** Validate and stage everything before the transaction; malformed backups leave live data intact. */
    fun restoreBackup(input: InputStream) {
        val staging = File(context.cacheDir, "restore-${UUID.randomUUID()}").apply { mkdirs() }
        val installed = mutableListOf<File>()
        var committed = false
        try {
            var total = 0L
            var entries = 0
            val names = mutableSetOf<String>()
            ZipInputStream(input).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    require(++entries <= 2001) { "Too many files in backup." }
                    val name = entry.name
                    require(name == "data.json" || name.matches(Regex("photos/[a-zA-Z0-9-]+\\.jpg"))) { "Unexpected backup entry." }
                    require(names.add(name)) { "Duplicate backup entry." }
                    val file = File(staging, name).apply { parentFile?.mkdirs() }
                    file.outputStream().use { out ->
                        val buf = ByteArray(8192)
                        var size = 0
                        while (true) {
                            val n = zip.read(buf); if (n < 0) break
                            size += n; total += n
                            require(size <= 16 * 1024 * 1024 && total <= 256L * 1024 * 1024) { "Backup exceeds supported size." }
                            out.write(buf, 0, n)
                        }
                    }
                }
            }
            val root = JSONObject(File(staging, "data.json").readText())
            require(root.getInt("backup_version") in 1..3) { "Unsupported backup version." }
            val plan = PlanParser.parse(root.getJSONObject("plan").toString())
            val preferences = AppPreferences.parse(root.optJSONObject("preferences") ?: JSONObject())
            val guides = root.optJSONArray("personal_guides").objects().map(PersonalGuide::parse)
            require(guides.map { it.exerciseId }.distinct().size == guides.size) { "Duplicate personal guides." }
            val previousPlan = root.optJSONObject("previous_plan")?.toString()?.also { PlanParser.parse(it) }
            val machines = root.getJSONArray("machines").objects()
            val sessions = root.getJSONArray("sessions").objects()
            val sets = root.getJSONArray("sets").objects()
            val custom = root.optJSONArray("custom_exercises").objects().map(CatalogExercise::parse)
            require(custom.map { it.id }.distinct().size == custom.size && custom.all { it.id.startsWith("custom_") }) { "Invalid custom exercise IDs." }
            for (rows in listOf(machines, sessions, sets)) require(rows.map { it.requiredText("id") }.distinct().size == rows.size) { "Duplicate record IDs." }
            val machineMap = machines.associateBy { it.getString("id") }
            val sessionIds = sessions.map { it.getString("id") }.toSet()
            require(sessions.count { it.isNull("ended") } <= 1) { "Backup contains multiple unfinished workouts." }
            sessions.forEach {
                val snapshot = PlanParser.parse(it.getJSONObject("plan").toString())
                require(snapshot.workouts.any { w -> w.day == it.getString("day") }) { "Invalid session day." }
                require(it.getLong("started") > 0 && (it.isNull("ended") || it.getLong("ended") >= it.getLong("started"))) { "Invalid workout dates." }
                val working = it.optJSONObject("working_plan")?.let { j -> PlanParser.parse(j.toString()) } ?: snapshot
                val workout = working.workouts.firstOrNull { w -> w.day == it.getString("day") } ?: error("Invalid session edit.")
                require(it.optJSONArray("skipped").strings().all { id -> workout.exercises.any { e -> e.id == id } }) { "Invalid skipped exercise." }
                it.requiredText("label")
            }
            sets.forEach {
                require(it.getString("sessionId") in sessionIds) { "Set refers to missing workout." }
                if (!it.isNull("machineId")) require(machineMap[it.getString("machineId")]?.getString("exerciseId") == it.getString("exerciseId")) { "Set refers to a missing or mismatched machine." }
                SetValidation.parse(it.getString("weight"), it.getString("reps"))
                it.requiredText("exerciseId"); it.requiredText("exerciseName"); it.requiredText("slotId"); it.requiredText("machineName")
                require(it.getLong("logged") > 0) { "Invalid set date." }
            }
            val photos = mutableMapOf<String, String>()
            machines.forEach {
                it.requiredText("exerciseId"); it.requiredText("name")
                if (!it.isNull("photo")) {
                    val name = it.getString("photo")
                    require(name.matches(Regex("[a-zA-Z0-9-]+\\.jpg"))) { "Invalid photo name." }
                    val source = File(staging, "photos/$name")
                    require(source.isFile) { "Missing machine photo." }
                    val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    android.graphics.BitmapFactory.decodeFile(source.path, bounds)
                    require(bounds.outWidth in 1..5000 && bounds.outHeight in 1..5000) { "Invalid machine image." }
                    if (name !in photos) {
                        val newName = "${UUID.randomUUID()}.jpg"
                        val dest = File(photoDir, newName)
                        installed.add(dest); source.copyTo(dest); photos[name] = newName
                    }
                }
            }
            transaction {
                db.delete("sets", null, null); db.delete("sessions", null, null); db.delete("machines", null, null)
                importPlan(plan.raw)
                db.delete("app_meta", null, null)
                savePreferences(preferences.copy(lastBackupAt = 0, dismissedAt = 0))
                previousPlan?.let { putMeta("previous_plan", it) }
                db.delete("personal_guides", null, null)
                guides.forEach(::saveGuide)
                db.delete("custom_exercises", null, null)
                custom.forEach { db.insertOrThrow("custom_exercises", null, values("id" to it.id, "json" to it.json().toString())) }
                machines.forEach { saveMachine(it.getString("exerciseId"), it.getString("name"), it.optString("notes"), if (it.isNull("photo")) null else photos[it.getString("photo")], it.getString("id")) }
                sessions.forEach { db.insertOrThrow("sessions", null, values("id" to it.getString("id"), "day" to it.getString("day"), "label" to it.getString("label"), "started" to it.getLong("started"), "ended" to if (it.isNull("ended")) null else it.getLong("ended"), "plan_json" to it.getJSONObject("plan").toString(), "working_json" to it.optJSONObject("working_plan")?.toString(), "skipped" to (it.optJSONArray("skipped") ?: JSONArray()).toString())) }
                sets.forEach { db.insertOrThrow("sets", null, values("id" to it.getString("id"), "session_id" to it.getString("sessionId"), "exercise_id" to it.getString("exerciseId"), "exercise_name" to it.getString("exerciseName"), "slot_id" to it.getString("slotId"), "machine_id" to if (it.isNull("machineId")) null else it.getString("machineId"), "machine_name" to it.getString("machineName"), "weight" to it.getDouble("weight"), "reps" to it.getInt("reps"), "logged" to it.getLong("logged"))) }
            }
            committed = true
            removeUnusedPhotos()
        } finally {
            staging.deleteRecursively()
            if (!committed) installed.forEach { it.delete() }
        }
    }

    fun close() = helper.close()
    private fun removeUnusedPhotos() {
        // Cleanup is best effort; a filesystem failure must not roll back a successful save.
        runCatching {
            val used = db.rawQuery("SELECT photo FROM machines WHERE photo IS NOT NULL", null).collect { getString(0) }.toSet()
            photoDir.listFiles()?.filter { it.extension == "jpg" && it.name !in used }?.forEach { it.delete() }
        }
    }
    private inline fun <T> transaction(block: () -> T): T {
        db.beginTransaction()
        try { val result = block(); db.setTransactionSuccessful(); return result } finally { db.endTransaction() }
    }
}

private fun Cursor.toMachine() = Machine(s("id"), s("exercise_id"), s("name"), s("notes"), nullable("photo"))
private fun Cursor.toSession() = Session(s("id"), s("day"), s("label"), l("started"), nullable("ended")?.toLong(), s("plan_json"), nullable("working_json"), JSONArray(s("skipped")).strings().toSet())
private fun Cursor.s(name: String) = getString(getColumnIndexOrThrow(name))
private fun Cursor.l(name: String) = getLong(getColumnIndexOrThrow(name))
private fun Cursor.nullable(name: String) = getColumnIndexOrThrow(name).let { if (isNull(it)) null else getString(it) }
private fun <T> Cursor.collect(map: Cursor.() -> T): List<T> = use { buildList { while (it.moveToNext()) add(it.map()) } }
private fun values(vararg entries: Pair<String, Any?>): ContentValues = ContentValues().apply {
    entries.forEach { (key, v) -> when (v) {
        null -> putNull(key)
        is String -> put(key, v)
        is Int -> put(key, v)
        is Long -> put(key, v)
        is Double -> put(key, v)
        else -> error("Unsupported database value")
    } }
}

private fun JSONArray?.strings(): List<String> = if (this == null) emptyList() else (0 until length()).map { getString(it) }
