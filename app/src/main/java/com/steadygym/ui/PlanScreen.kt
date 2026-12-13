package com.steadygym.ui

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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import com.steadygym.BuildConfig
import com.steadygym.GymViewModel
import com.steadygym.R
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
        item { PageTitle(stringResource(R.string.plan_make_it_yours), stringResource(R.string.plan_your_plan), stringResource(R.string.plan_a_simple_routine_your_own_pace)) }
        item { InfoCard(stringResource(R.string.plan_training_days, state.plan.workouts.size, state.plan.prescriptionLabel), state.plan.title) }
        item {
            Button(onClick = { importPlan.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Icon(Icons.Outlined.FileUpload, null); Spacer(Modifier.width(8.dp)); Text(stringResource(R.string.plan_import_updated_plan))
            }
            Spacer(Modifier.height(8.dp))
            Text(stringResource(R.string.plan_choose_a_json_export_review_it), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedButton(onClick = { exportPlan.launch("steady-gym-plan-${LocalDate.now()}.json") }, enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.plan_export_current_plan_json)) }
            Text(stringResource(R.string.plan_share_your_edited_routine_with_chatgpt), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (state.previousPlan != null) item {
            OutlinedButton(enabled = !busy, onClick = { rollback = true }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.plan_restore_previous_routine)) }
            Text(stringResource(R.string.plan_undo_the_last_routine_edit_or), style = MaterialTheme.typography.bodySmall)
        }
        item { TrainingSettings(state, vm, busy) }
        if (state.plan.effort.isNotBlank()) item { InfoCard(stringResource(R.string.plan_training_effort), state.plan.effort) }
        if (state.plan.progression.isNotEmpty()) {
            item { SectionTitle(stringResource(R.string.plan_progression_guidance)) }
            item { Text(stringResource(R.string.plan_these_are_your_plan_s_guidelines), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            state.plan.progression.forEach { (week, instruction) -> item { InfoCard(week, instruction) } }
        }
        if (state.plan.progressionRule.isNotBlank()) item { InfoCard(stringResource(R.string.plan_when_to_progress), state.plan.progressionRule) }
        item { HorizontalDivider() }
        item { SectionTitle(stringResource(R.string.plan_your_data_on_your_phone)) }
        item {
            InfoCard(stringResource(R.string.plan_last_successful_backup), if (state.preferences.lastBackupAt == 0L) stringResource(R.string.plan_no_successful_export_recorded_on_this) else state.preferences.lastBackupAt.dateLabel())
            Text(stringResource(R.string.plan_remind_me_to_back_up_after), style = MaterialTheme.typography.bodyMedium)
            CatalogFilter(if (state.preferences.reminderSessions == 0) "Off" else state.preferences.reminderSessions.toString(), listOf("Off", "1", "3", "5", "10", "20"), label = { if (it == "Off") stringResource(R.string.plan_reminder_off) else it }) { value -> vm.updatePreferences { it.copy(reminderSessions = value.toIntOrNull() ?: 0) } }
            Text(stringResource(R.string.plan_plan_json_is_just_your_routine), style = MaterialTheme.typography.bodySmall)
        }
        item { Text(stringResource(R.string.plan_workouts_and_photos_stay_inside_this), style = MaterialTheme.typography.bodyMedium) }
        item {
            OutlinedButton(onClick = { export.launch("steady-gym-backup-${LocalDate.now()}.zip") }, enabled = !busy, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Outlined.FileDownload, null); Spacer(Modifier.width(8.dp)); Text(stringResource(R.string.plan_export_backup_with_photos)) }
            OutlinedButton(onClick = { restore.launch(arrayOf("application/zip", "application/octet-stream", "application/x-zip-compressed")) }, enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.plan_restore_a_backup)) }
        }
        item { Text(stringResource(R.string.plan_about_footer, BuildConfig.VERSION_NAME), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
    if (rollback && state.previousPlan != null) AlertDialog(onDismissRequest = { rollback = false }, title = { Text(stringResource(R.string.plan_restore_previous_routine_title)) }, text = {
        LazyColumn(Modifier.heightIn(max = 400.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item { Text(stringResource(R.string.plan_sets_machines_photos_personal_guides_and)) }
            items(PlanComparison.describe(state.plan, com.steadygym.model.PlanParser.parse(state.previousPlan))) { Text("• $it") }
        }
    }, confirmButton = { TextButton(enabled = !busy, onClick = { vm.rollbackPlan(); rollback = false }) { Text(stringResource(R.string.plan_restore_routine)) } }, dismissButton = { TextButton(onClick = { rollback = false }) { Text(stringResource(R.string.action_cancel)) } })
    restoreUri?.let { uri -> AlertDialog(onDismissRequest = { restoreUri = null }, title = { Text(stringResource(R.string.plan_restore_this_backup)) },
        text = { Text(stringResource(R.string.plan_this_replaces_all_current_workouts_machines)) },
        confirmButton = { TextButton(enabled = !busy, onClick = { vm.restoreBackup(uri.toUri()); restoreUri = null }) { Text(stringResource(R.string.plan_replace_and_restore)) } },
        dismissButton = { TextButton(onClick = { restoreUri = null }) { Text(stringResource(R.string.action_cancel)) } }) }
}
