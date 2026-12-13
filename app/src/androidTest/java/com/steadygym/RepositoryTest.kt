package com.steadygym

import android.content.Context
import android.graphics.Bitmap
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.steadygym.data.GymRepository
import com.steadygym.model.Machine
import com.steadygym.model.PlanEditor
import org.json.JSONObject
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(AndroidJUnit4::class)
class RepositoryTest {
    private lateinit var context: Context
    private lateinit var repo: GymRepository
    @Before fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.deleteDatabase("steady-gym.db")
        repo = GymRepository(context)
        repo.read()
    }
    @After fun close() { repo.close() }

    @Test fun importedPlanPreservesSessionsSetsMachinesAndActiveSnapshot() {
        val old = repo.read().plan.raw
        val m = repo.saveMachine("machine_chest_press", "Machine A", "Seat 4", null)
        val session = repo.start("monday")
        repo.saveSet(session, "machine_chest_press", "Chest press", "machine_chest_press", Machine(m, "machine_chest_press", "Machine A", "Seat 4", null), 25.0, 12)
        val updated = JSONObject(old).put("title", "Updated plan")
        updated.getJSONArray("workouts").getJSONObject(0).getJSONArray("exercises").getJSONObject(0).getJSONObject("week_2").put("working_sets", 3)
        repo.importPlan(updated.toString())
        val state = repo.read()
        assertEquals("Updated plan", state.plan.title)
        assertEquals(old, state.active!!.planJson)
        assertEquals(session, repo.start("tuesday"))
        assertEquals(1, state.sets.size)
        assertEquals(m, state.sets[0].machineId)
        assertEquals(1, state.machines.size)
    }
    @Test fun machinesKeepDifferentWeightsAndSurviveReopeningDatabase() {
        val id = repo.start("monday")
        val a = repo.saveMachine("machine_chest_press", "Machine A", "", null)
        val b = repo.saveMachine("machine_chest_press", "Machine B", "", null)
        for ((machine, weight) in listOf(a to 20.0, b to 35.0)) repo.saveSet(id, "machine_chest_press", "Press", "machine_chest_press", repo.read().machines.first { it.id == machine }, weight, 10)
        repo.finish(id); repo.close(); repo = GymRepository(context)
        val state = repo.read()
        assertNull(state.active)
        assertEquals(20.0, state.sets.first { it.machineId == a }.weight, 0.0)
        assertEquals(35.0, state.sets.first { it.machineId == b }.weight, 0.0)
    }
    @Test fun backupRoundTripIncludesPhotoAndHistory() {
        val photo = File(repo.photoDir, "test-photo.jpg")
        val bitmap = Bitmap.createBitmap(10, 10, Bitmap.Config.ARGB_8888)
        photo.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 85, it) }; bitmap.recycle()
        repo.saveMachine("machine_chest_press", "Photo machine", "Seat 2", photo.name)
        val session = repo.start("monday")
        repo.saveSet(session, "machine_chest_press", "Press", "machine_chest_press", repo.read().machines.first(), 12.5, 12)
        val output = ByteArrayOutputStream(); repo.exportBackup(output)
        repo.deleteSet(repo.read().sets.first().id)
        repo.restoreBackup(ByteArrayInputStream(output.toByteArray()))
        val state = repo.read()
        assertEquals(1, state.sets.size)
        assertEquals(12.5, state.sets.first().weight, 0.0)
        assertTrue(File(repo.photoDir, state.machines.first().photo!!).exists())
        assertEquals("Seat 2", state.machines.first().notes)
    }
    @Test fun corruptBackupAndPathTraversalLeaveExistingDataIntact() {
        val session = repo.start("monday")
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { it.putNextEntry(ZipEntry("../outside.txt")); it.write("bad".toByteArray()); it.closeEntry() }
        assertThrows(Exception::class.java) { repo.restoreBackup(ByteArrayInputStream(out.toByteArray())) }
        assertEquals(session, repo.read().active!!.id)
        assertThrows(Exception::class.java) { repo.restoreBackup(ByteArrayInputStream("not a zip".toByteArray())) }
        assertEquals(session, repo.read().active!!.id)
    }
    @Test fun invalidImportDoesNotReplaceExistingPlan() {
        val original = repo.read().plan.raw
        assertThrows(IllegalArgumentException::class.java) { repo.importPlan("{}") }
        assertEquals(original, repo.read().plan.raw)
    }
    @Test fun dayEditsDoNotRewriteActiveSessionOrMachinesAndRejectStaleDrafts() {
        val old = repo.read().plan.raw
        val session = repo.start("monday")
        repo.saveMachine("machine_chest_press", "Keep machine", "Seat 5", null)
        repo.saveSet(session, "machine_chest_press", "Chest press", "machine_chest_press", repo.read().machines.single(), 20.0, 10)
        repo.editDay(old, "monday", "sunday", PlanEditor.day(old, "monday").toString(), false)
        val s = repo.read()
        assertEquals(old, s.active!!.planJson)
        assertEquals("monday", s.active!!.day)
        assertEquals(1, s.sets.size); assertEquals("Keep machine", s.machines.single().name)
        assertTrue(s.plan.workouts.any { it.day == "sunday" })
        assertThrows(IllegalArgumentException::class.java) { repo.editDay(old, "tuesday", "wednesday", PlanEditor.day(old, "tuesday").toString(), false) }
    }
    @Test fun customCatalogSurvivesImportBackupAndReopen() {
        val id = repo.saveCustom("My special press", "Machine", "chest", "Seat 4")
        val original = repo.read().plan.raw
        repo.importPlan(JSONObject(original).put("title", "Changed").toString())
        val backup = ByteArrayOutputStream(); repo.exportBackup(backup)
        repo.saveCustom("Another movement", "Cable", "biceps", "")
        repo.restoreBackup(ByteArrayInputStream(backup.toByteArray()))
        repo.close(); repo = GymRepository(context)
        assertEquals(id, repo.read().customExercises.single().id)
        assertTrue(repo.read().catalogItems.first { it.definition.id == id }.personal)
        assertThrows(IllegalArgumentException::class.java) { repo.saveCustom("Incline DB bench press", "Dumbbell", "chest", "") }
    }
    @Test fun versionOneDatabaseMigrationKeepsExistingRecords() {
        val session = repo.start("monday")
        repo.saveMachine("machine_chest_press", "Original machine", "", null)
        repo.saveSet(session, "machine_chest_press", "Press", "machine_chest_press", repo.read().machines.single(), 25.0, 12)
        repo.close()
        android.database.sqlite.SQLiteDatabase.openDatabase(context.getDatabasePath("steady-gym.db").path, null, 0).use { db ->
            db.execSQL("DROP TABLE custom_exercises")
            db.execSQL("DROP TABLE app_meta"); db.execSQL("DROP TABLE personal_guides")
            db.execSQL("ALTER TABLE sessions DROP COLUMN working_json"); db.execSQL("ALTER TABLE sessions DROP COLUMN skipped")
            db.version = 1
        }
        repo = GymRepository(context)
        val s = repo.read()
        assertEquals(session, s.active!!.id)
        assertEquals(25.0, s.sets.single().weight, 0.0)
        assertEquals("Original machine", s.machines.single().name)
        assertTrue(s.customExercises.isEmpty()); assertTrue(s.catalogItems.size >= 883)
    }
    @Test fun legacyBackupsRestoreWithoutNewFields() {
        val session = repo.start("monday")
        val customId = repo.saveCustom("Legacy custom movement", "Cable", "back", "Cue")
        val original = ByteArrayOutputStream(); repo.exportBackup(original)
        var data = ""
        java.util.zip.ZipInputStream(ByteArrayInputStream(original.toByteArray())).use { zip ->
            while (true) { val e = zip.nextEntry ?: break; if (e.name == "data.json") data = zip.readBytes().toString(Charsets.UTF_8) }
        }
        for (version in 1..2) {
            val legacy = JSONObject(data).put("backup_version", version)
            if (version == 1) legacy.remove("custom_exercises")
            listOf("preferences", "personal_guides", "previous_plan").forEach { legacy.remove(it) }
            val sessions = legacy.getJSONArray("sessions")
            for (i in 0 until sessions.length()) { sessions.getJSONObject(i).remove("working_plan"); sessions.getJSONObject(i).remove("skipped") }
            val out = ByteArrayOutputStream(); ZipOutputStream(out).use { zip -> zip.putNextEntry(ZipEntry("data.json")); zip.write(legacy.toString().toByteArray()); zip.closeEntry() }
            repo.restoreBackup(ByteArrayInputStream(out.toByteArray()))
            val state = repo.read()
            assertEquals(session, state.active!!.id)
            assertTrue(state.guides.isEmpty()); assertNull(state.active!!.workingJson); assertTrue(state.active!!.skipped.isEmpty())
            assertEquals(com.steadygym.model.AppPreferences(), state.preferences)
            if (version == 1) assertTrue(state.customExercises.isEmpty()) else assertEquals(customId, state.customExercises.single().id)
        }
    }
    @Test fun sessionEditsSkipAndReopenPreserveOriginalPlanAndSets() {
        val raw = repo.read().plan.raw; val id = repo.start("monday")
        repo.saveSet(id, "machine_chest_press", "Press", "machine_chest_press", null, 20.0, 10)
        val day = PlanEditor.day(raw, "monday")
        val rows = day.getJSONArray("exercises"); val keptId = rows.getJSONObject(1).getString("id")
        rows.remove(0)
        repo.editSession(id, raw, day.toString(), setOf(keptId))
        val state = repo.read()
        assertEquals(raw, state.plan.raw); assertEquals(raw, state.active!!.planJson)
        assertNotEquals(raw, state.active!!.currentPlanJson)
        assertEquals("machine_chest_press", state.sets.single().exerciseId)
        assertEquals(setOf(keptId), state.active!!.skipped)
        assertThrows(IllegalArgumentException::class.java) { repo.saveSet(id, keptId, "Skipped", keptId, null, 20.0, 10) }
        assertThrows(IllegalArgumentException::class.java) { repo.editSession(id, raw, day.toString(), emptySet()) }
        repo.finish(id); repo.reopenSession(id); assertEquals(id, repo.read().active!!.id)
        assertThrows(IllegalArgumentException::class.java) { repo.reopenSession(id) }
    }
    @Test fun newDataRoundTripsAndRollbackKeepsGuidesHistoryAndSessionEdits() {
        val raw = repo.read().plan.raw; val id = repo.start("monday")
        repo.saveGuide(com.steadygym.model.PersonalGuide("machine_chest_press", "https://example.com/demo", "Seat first\nBrace"))
        repo.savePreferences(com.steadygym.model.AppPreferences(kgStep = 1.25, repsStep = 2, reminderSessions = 3))
        repo.saveSet(id, "machine_chest_press", "Press", "machine_chest_press", null, 17.5, 12)
        val day = PlanEditor.day(raw, "monday").put("label", "Today only")
        repo.editSession(id, raw, day.toString(), setOf("machine_chest_press"))
        repo.importPlan(JSONObject(raw).put("title", "New routine").toString())
        val backup = ByteArrayOutputStream(); repo.exportBackup(backup)
        repo.saveGuide(com.steadygym.model.PersonalGuide("machine_chest_press", "", ""))
        repo.restoreBackup(ByteArrayInputStream(backup.toByteArray()))
        repo.close(); repo = GymRepository(context)
        assertEquals("Seat first\nBrace", repo.read().guides.single().cues)
        assertEquals(1.25, repo.read().preferences.kgStep, 0.0)
        assertEquals("Today only", repo.read().active!!.label)
        assertTrue("machine_chest_press" in repo.read().active!!.skipped)
        repo.rollbackPlan()
        assertEquals(com.steadygym.model.PlanParser.parse(raw).copy(raw = ""), repo.read().plan.copy(raw = ""))
        assertNull(repo.read().previousPlan)
        assertEquals(17.5, repo.read().sets.single().weight, 0.0)
        assertNotNull(repo.read().active!!.workingJson)
    }
    @Test fun failedBackupDoesNotUpdateStatusAndDismissalSurvivesRestart() {
        val id = repo.start("monday"); repo.finish(id)
        repo.savePreferences(com.steadygym.model.AppPreferences(reminderSessions = 1))
        assertTrue(repo.read().preferences.backupDue(repo.read().sessions))
        assertThrows(java.io.IOException::class.java) { repo.exportBackup(object : java.io.OutputStream() { override fun write(b: Int) { throw java.io.IOException("Full disk") } }) }
        assertEquals(0L, repo.read().preferences.lastBackupAt)
        repo.dismissBackupReminder(); repo.close(); repo = GymRepository(context)
        assertFalse(repo.read().preferences.backupDue(repo.read().sessions))
        val out = ByteArrayOutputStream(); repo.exportBackup(out); repo.markBackupSuccessful()
        assertTrue(repo.read().preferences.lastBackupAt > 0)
    }
    @Test fun schemaTwoUpgradePreservesExistingTables() {
        val id = repo.start("monday"); val custom = repo.saveCustom("My cable motion", "Cable", "back", "Cue")
        repo.close()
        android.database.sqlite.SQLiteDatabase.openDatabase(context.getDatabasePath("steady-gym.db").path, null, 0).use { db ->
            db.execSQL("DROP TABLE app_meta"); db.execSQL("DROP TABLE personal_guides")
            db.execSQL("ALTER TABLE sessions DROP COLUMN working_json"); db.execSQL("ALTER TABLE sessions DROP COLUMN skipped")
            db.version = 2
        }
        repo = GymRepository(context)
        assertEquals(id, repo.read().active!!.id); assertEquals(custom, repo.read().customExercises.single().id)
        assertEquals(com.steadygym.model.AppPreferences(), repo.read().preferences)
    }
    @Test fun startingOnAFreshDatabaseSeedsTheExamplePlanWithoutAPriorRead() {
        repo.close(); context.deleteDatabase("steady-gym.db")
        repo = GymRepository(context)
        val id = repo.start("monday") // no read() first: start has to find or seed the plan itself
        val state = repo.read()
        assertEquals(id, state.active!!.id); assertEquals("monday", state.active!!.day)
        assertEquals(state.plan.raw, state.active!!.planJson)
    }
    @Test fun startingADayWithoutAWorkoutIsRejectedAndCreatesNoSession() {
        assertThrows(NoSuchElementException::class.java) { repo.start("sunday") } // the example plan rests on Sunday
        assertNull(repo.read().active); assertTrue(repo.read().sessions.isEmpty())
    }
    @Test fun finishedWorkoutsRejectNewSetsAndMissingWorkoutsAreRejected() {
        val id = repo.start("monday")
        repo.saveSet(id, "machine_chest_press", "Press", "machine_chest_press", null, 20.0, 10)
        repo.finish(id)
        assertThrows(IllegalArgumentException::class.java) { repo.saveSet(id, "machine_chest_press", "Press", "machine_chest_press", null, 20.0, 10) }
        assertThrows(Exception::class.java) { repo.saveSet("no-such-workout", "machine_chest_press", "Press", "machine_chest_press", null, 20.0, 10) }
        assertEquals(1, repo.read().sets.size)
    }
    @Test fun activeDayAndCurrentPlanFollowTheStoredState() {
        assertNull(repo.activeDay())
        assertEquals(repo.read().plan.raw, repo.currentPlanRaw())
        val id = repo.start("tuesday")
        assertEquals("tuesday", repo.activeDay())
        repo.importPlan(JSONObject(repo.currentPlanRaw()).put("title", "Changed title").toString())
        assertEquals("Changed title", JSONObject(repo.currentPlanRaw()).getString("title"))
        assertEquals("tuesday", repo.activeDay()) // importing a plan does not touch the active workout
        repo.finish(id)
        assertNull(repo.activeDay())
    }
    @Test fun reopenIsRefusedWhileAnotherWorkoutIsActive() {
        val first = repo.start("monday"); repo.finish(first)
        val second = repo.start("tuesday")
        assertThrows(IllegalArgumentException::class.java) { repo.reopenSession(first) }
        assertEquals(second, repo.read().active!!.id)
    }
}
