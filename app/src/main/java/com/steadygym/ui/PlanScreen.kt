package com.steadygym.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.steadygym.BuildConfig
import com.steadygym.GymViewModel
import com.steadygym.model.GymState
import com.steadygym.model.PlanComparison
import java.time.LocalDate

@Composable fun PlanScreen(state: GymState, vm: GymViewModel, busy: Boolean) {
    var rollback by rememberSaveable { mutableStateOf(false) }
    var restoreUri by rememberSaveable { mutableStateOf<String?>(null) }
    val importPlan = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let(vm::inspectPlan) }
    val exportPlan = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { it?.let(vm::exportPlan) }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { it?.let(vm::exportBackup) }
    val restore = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { restoreUri = it?.toString() }
    LazyColumn(Modifier.fillMaxSize().testTag("planList"), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
        item { PageTitle("Make it yours", "Your plan.", "A simple routine. Your own pace.") }
        item { InfoCard("${state.plan.workouts.size} training days · ${state.plan.prescriptionLabel}", state.plan.title) }
        item {
            Button(onClick = { importPlan.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Icon(Icons.Outlined.FileUpload, null); Spacer(Modifier.width(8.dp)); Text("Import updated plan")
            }
            Spacer(Modifier.height(8.dp))
            Text("Choose a JSON export. Review it before applying. Keep exercise IDs unchanged to retain machine and exercise history across updates.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedButton(onClick = { exportPlan.launch("steady-gym-plan-${LocalDate.now()}.json") }, enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text("Export current plan JSON") }
            Text("Share your edited routine with ChatGPT before requesting the next update.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (state.previousPlan != null) item {
            OutlinedButton(enabled = !busy, onClick = { rollback = true }, modifier = Modifier.fillMaxWidth()) { Text("Restore previous routine") }
            Text("Undo the last routine edit or import. Workout records stay unchanged.", style = MaterialTheme.typography.bodySmall)
        }
        item { TrainingSettings(state, vm, busy) }
        if (state.plan.effort.isNotBlank()) item { InfoCard("Training effort", state.plan.effort) }
        if (state.plan.progression.isNotEmpty()) {
            item { SectionTitle("Progression guidance") }
            item { Text("These are your plan’s guidelines. Set targets won’t increase automatically; log extra sets when appropriate or import an updated prescription.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            state.plan.progression.forEach { (week, instruction) -> item { InfoCard(week, instruction) } }
        }
        if (state.plan.progressionRule.isNotBlank()) item { InfoCard("When to progress", state.plan.progressionRule) }
        item { HorizontalDivider() }
        item { SectionTitle("Your data, on your phone") }
        item {
            InfoCard("Last successful backup", if (state.preferences.lastBackupAt == 0L) "No successful export recorded on this installation." else state.preferences.lastBackupAt.dateLabel())
            Text("Remind me to back up after completed sessions", style = MaterialTheme.typography.bodyMedium)
            CatalogFilter(if (state.preferences.reminderSessions == 0) "Off" else state.preferences.reminderSessions.toString(), listOf("Off", "1", "3", "5", "10", "20")) { value -> vm.savePreferences(state.preferences.copy(reminderSessions = value.toIntOrNull() ?: 0)) }
            Text("Plan JSON is just your routine. A full backup also includes your log, photos, personal guides and preferences. Copy the backup off this phone to protect against losing it.", style = MaterialTheme.typography.bodySmall)
        }
        item { Text("Workouts and photos stay inside this app. There is no account or cloud sync. Export a backup before changing phones or uninstalling.", style = MaterialTheme.typography.bodyMedium) }
        item {
            OutlinedButton(onClick = { export.launch("steady-gym-backup-${LocalDate.now()}.zip") }, enabled = !busy, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Outlined.FileDownload, null); Spacer(Modifier.width(8.dp)); Text("Export backup with photos") }
            OutlinedButton(onClick = { restore.launch(arrayOf("application/zip", "application/octet-stream", "application/x-zip-compressed")) }, enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text("Restore a backup") }
        }
        item { Text("Steady Gym · ${BuildConfig.VERSION_NAME}\nWeights in kg · One personal training log", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
    if (rollback && state.previousPlan != null) AlertDialog(onDismissRequest = { rollback = false }, title = { Text("Restore previous routine?") }, text = {
        LazyColumn(Modifier.heightIn(max = 400.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item { Text("Sets, machines, photos, personal guides and your active session are kept.") }
            items(PlanComparison.describe(state.plan, com.steadygym.model.PlanParser.parse(state.previousPlan))) { Text("• $it") }
        }
    }, confirmButton = { TextButton(enabled = !busy, onClick = { vm.rollbackPlan(); rollback = false }) { Text("Restore routine") } }, dismissButton = { TextButton(onClick = { rollback = false }) { Text("Cancel") } })
    restoreUri?.let { uri -> AlertDialog(onDismissRequest = { restoreUri = null }, title = { Text("Restore this backup?") },
        text = { Text("This replaces all current workouts, machines and the plan with the contents of the backup. Export your current data first if you want to keep it.") },
        confirmButton = { TextButton(enabled = !busy, onClick = { vm.restoreBackup(Uri.parse(uri)); restoreUri = null }) { Text("Replace and restore") } },
        dismissButton = { TextButton(onClick = { restoreUri = null }) { Text("Cancel") } }) }
}
