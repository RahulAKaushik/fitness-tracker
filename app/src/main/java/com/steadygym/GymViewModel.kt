package com.steadygym

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.steadygym.model.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

class GymViewModel(application: Application) : AndroidViewModel(application) {
    val repository = (application as GymApplication).repository
    private val _state = MutableStateFlow<GymState?>(null)
    val state = _state.asStateFlow()
    val busy = MutableStateFlow(false)
    val message = MutableStateFlow<String?>(null)
    val pendingPlan = MutableStateFlow<TrainingPlan?>(null)
    val timer = com.steadygym.data.RestTimer(application)
    val undoSetId = MutableStateFlow<String?>(null)
    private var lastSaveTap = 0L
    // These must stay above the init block: it calls run(), which uses them (properties initialise in order).
    private val actionGate = Mutex()
    private var actionsInFlight = 0 // main thread only
    init { timer.reschedule(); run { } }

    fun saveWorkingSet(day: String, exerciseId: String, name: String, slotId: String, machine: Machine?, weight: Double, reps: Int, rest: Int) {
        val now = android.os.SystemClock.elapsedRealtime()
        if (busy.value || now - lastSaveTap < 700) return
        lastSaveTap = now
        var saved = ""
        run(done = { undoSetId.value = saved }) {
            val session = repository.start(day)
            require(repository.activeDay() == day) { "Finish your current workout before logging another day." }
            saved = repository.saveSet(session, exerciseId, name, slotId, machine, weight, reps)
            timer.start(session, saved, name, rest, repository.preferences().restAlerts)
        }
    }
    fun undoSet(id: String) = run("Set removed.", queue = true) {
        repository.deleteSet(id)
        if (timer.read()?.setId == id) timer.cancel()
        undoSetId.value = null
    }
    /**
     * Applies [change] to the stored preferences. It is queued and applied to the values stored at that
     * moment, so a change made while another action runs is neither lost nor overwritten by a stale copy.
     */
    fun updatePreferences(change: (AppPreferences) -> AppPreferences) = run(queue = true) {
        val updated = change(repository.preferences())
        repository.savePreferences(updated)
        timer.setAlerts(updated.restAlerts)
    }
    fun dismissBackupReminder() = run { repository.dismissBackupReminder() }
    fun saveGuide(g: PersonalGuide, done: () -> Unit) = run("Personal guide saved.", done) { repository.saveGuide(g) }
    fun rollbackPlan() = run("Previous routine restored. Workout records are unchanged.") { repository.rollbackPlan() }
    fun editSession(id: String, expected: String, draft: String, skipped: Set<String>, done: () -> Unit) =
        run("This session updated. Your weekly routine is unchanged.", done) { repository.editSession(id, expected, draft, skipped) }
    /** See [com.steadygym.data.GymRepository.addAlternative]. */
    fun addAlternative(day: String, slotId: String, alternative: org.json.JSONObject, toRoutine: Boolean, sessionId: String?, done: () -> Unit) {
        val saved = when { toRoutine && sessionId != null -> "Alternative added to your routine and this workout."; toRoutine -> "Alternative added to your routine."; else -> "Alternative added for this workout only." }
        run(saved, done) { repository.addAlternative(day, slotId, alternative, toRoutine, sessionId) }
    }
    fun reopenSession(id: String, done: () -> Unit) = run("Workout reopened.", done) { repository.reopenSession(id) }


    /**
     * Runs [action] on the IO dispatcher, then refreshes [state]. Actions never overlap.
     *
     * By default a call that arrives while another action is running is dropped. That protects against
     * double taps, and the buttons that start actions are disabled while [busy] anyway. Pass `queue = true`
     * for a request that no disabled button can guard and that must not be lost, such as a system file
     * picker result, a snackbar action or a settings change: it waits its turn, in order, and then runs.
     * Never queue an action that would create a duplicate if it ran twice. Call from the main thread.
     */
    fun run(success: String? = null, done: () -> Unit = {}, queue: Boolean = false, action: () -> Unit) {
        if (busy.value && !queue) return
        actionsInFlight++
        busy.value = true
        viewModelScope.launch {
            try {
                actionGate.withLock {
                    try {
                        _state.value = withContext(Dispatchers.IO) {
                            action()
                            repository.read().also { current -> if (timer.read()?.sessionId?.let { it != current.active?.id } == true) timer.cancel() }
                        }
                        if (success != null) message.value = success
                        done()
                    } catch (e: Exception) { message.value = e.message ?: "Something went wrong. Please try again." }
                }
            } finally { if (--actionsInFlight == 0) busy.value = false }
        }
    }

    fun inspectPlan(uri: Uri) = run(queue = true) {
        val raw = getApplication<Application>().contentResolver.openInputStream(uri)?.use { input ->
            val output = java.io.ByteArrayOutputStream()
            val buffer = ByteArray(8192)
            while (true) {
                val count = input.read(buffer); if (count < 0) break
                require(output.size() + count <= PlanParser.MAX_BYTES) { "Plan is too large. Maximum size is 2 MB." }
                output.write(buffer, 0, count)
            }
            output.toString("UTF-8").removePrefix("\uFEFF")
        } ?: error("Could not read that file.")
        pendingPlan.value = PlanParser.parse(raw)
    }

    fun importPlan() = pendingPlan.value?.let { plan -> run("Plan updated. Workout history is preserved.") { repository.importPlan(plan.raw); pendingPlan.value = null } }
    fun start(day: String, done: () -> Unit = {}) = run(done = done) { repository.start(day) }
    fun finish(id: String) = run("Workout saved.") { repository.finish(id); timer.cancel() }
    fun deleteSet(id: String) = run("Set deleted.") { repository.deleteSet(id); if (timer.read()?.setId == id) timer.cancel() }
    fun editDay(expected: String, source: String, target: String, draft: String?, rest: Boolean, done: () -> Unit) =
        run("Routine updated. Saved workouts are unchanged.", done) { repository.editDay(expected, source, target, draft, rest) }

    fun saveCustom(name: String, equipment: String, muscle: String, notes: String, done: (String) -> Unit) {
        var id = ""
        run("Custom exercise saved.", done = { done(id) }) { id = repository.saveCustom(name, equipment, muscle, notes) }
    }

    fun saveMachine(exerciseId: String, name: String, notes: String, photoUri: Uri?, existing: Machine?, done: (String) -> Unit) {
        var id = ""
        run("Machine saved.", done = { done(id) }) {
            var newPhoto: String? = null
            try {
                newPhoto = photoUri?.let { copyPhoto(it) }
                id = repository.saveMachine(exerciseId, name, notes, newPhoto ?: existing?.photo, existing?.id ?: UUID.randomUUID().toString())
            } catch (e: Exception) {
                newPhoto?.let { File(repository.photoDir, it).delete() }
                throw e
            }
        }
    }

    /** Removes [id]; [then] says what happens to the sets logged on it (needed only when there are some). */
    fun removeMachine(id: String, then: SetsOfRemovedMachine?, done: () -> Unit) = run("Machine removed.", done) {
        val deleted = repository.removeMachine(id, then).toSet()
        if (deleted.isNotEmpty()) {
            if (timer.read()?.setId in deleted) timer.cancel()
            if (undoSetId.value in deleted) undoSetId.value = null
        }
    }

    private fun copyPhoto(uri: Uri): String {
        val resolver = getApplication<Application>().contentResolver
        val temp = File.createTempFile("machine-", ".image", getApplication<Application>().cacheDir)
        try {
            resolver.openInputStream(uri)?.use { input -> temp.outputStream().use { out ->
                val buffer = ByteArray(8192); var total = 0
                while (true) { val count = input.read(buffer); if (count < 0) break; total += count; require(total <= 30 * 1024 * 1024) { "Choose an image smaller than 30 MB." }; out.write(buffer, 0, count) }
            } } ?: error("Could not read that photo.")
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(temp.path, bounds)
            require(bounds.outWidth > 0 && bounds.outHeight > 0) { "Choose a supported image." }
            val options = BitmapFactory.Options().apply { inSampleSize = 1; while (bounds.outWidth / inSampleSize > 1600 || bounds.outHeight / inSampleSize > 1600) inSampleSize *= 2 }
            val bitmap = BitmapFactory.decodeFile(temp.path, options) ?: error("Could not open that image.")
            val exif = ExifInterface(temp)
            val matrix = Matrix().apply {
                if (exif.isFlipped) postScale(-1f, 1f)
                postRotate(exif.rotationDegrees.toFloat())
            }
            val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
            val name = "${UUID.randomUUID()}.jpg"
            File(repository.photoDir, name).outputStream().use { check(rotated.compress(Bitmap.CompressFormat.JPEG, 85, it)) }
            if (rotated !== bitmap) rotated.recycle()
            bitmap.recycle()
            return name
        } finally { temp.delete() }
    }

    fun exportBackup(uri: Uri) = run("Backup saved, including machine photos.", queue = true) {
        getApplication<Application>().contentResolver.openOutputStream(uri, "wt")?.use { repository.exportBackup(it) } ?: error("Could not write backup.")
        repository.markBackupSuccessful()
    }
    fun exportPlan(uri: Uri) = run("Current plan exported with your day edits.", queue = true) {
        val raw = org.json.JSONObject(repository.currentPlanRaw()).toString(2)
        getApplication<Application>().contentResolver.openOutputStream(uri, "wt")?.bufferedWriter()?.use { it.write(raw) }
            ?: error("Could not export the plan.")
    }
    fun restoreBackup(uri: Uri) = run("Backup restored.") {
        getApplication<Application>().contentResolver.openInputStream(uri)?.use { repository.restoreBackup(it) } ?: error("Could not open backup.")
        timer.cancel()
    }
}
