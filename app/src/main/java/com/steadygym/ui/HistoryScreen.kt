package com.steadygym.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.steadygym.GymViewModel
import com.steadygym.R
import com.steadygym.model.*

@Composable fun HistoryScreen(state: GymState, onSession: (String) -> Unit) {
    val finished = state.sessions.count { it.endedAt != null }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        item { PageTitle(stringResource(R.string.history_your_training_log), stringResource(R.string.history_small_steps_add_up), stringResource(R.string.history_totals, finished, if (finished == 1) stringResource(R.string.history_workout) else stringResource(R.string.history_workouts), state.sets.size)) }
        if (state.sessions.isEmpty()) item { InfoCard(stringResource(R.string.history_your_first_session_starts_here), stringResource(R.string.history_save_a_set_in_workout_every)) }
        items(state.sessions, key = { it.id }) { session ->
            val sets = state.sets.filter { it.sessionId == session.id }
            Card(onClick = { onSession(session.id) }, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(session.startedAt.dateLabel(), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    Text(session.label, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                    val count = sets.distinctBy { it.exerciseId }.size
                    Text(stringResource(R.string.history_session_summary, count, if (count == 1) stringResource(R.string.history_exercise) else stringResource(R.string.history_exercises), sets.size, if (session.endedAt == null) stringResource(R.string.history_in_progress) else stringResource(R.string.history_completed)), style = MaterialTheme.typography.bodyMedium)
                    Text(stringResource(R.string.history_view_sets_and_machines), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}

@Composable fun SessionScreen(session: Session, state: GymState, vm: GymViewModel, busy: Boolean, onReopened: () -> Unit = {}) {
    val sets = state.sets.filter { it.sessionId == session.id }
    var editing by remember { mutableStateOf<LoggedSet?>(null) }
    var deleting by remember { mutableStateOf<LoggedSet?>(null) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item { PageTitle(session.startedAt.dateLabel(), session.label, stringResource(R.string.history_routine_saved_sets, session.day.dayLabel(), sets.size)) }
        if (session.endedAt != null) item {
            OutlinedButton(enabled = !busy && state.active == null, onClick = { vm.reopenSession(session.id, onReopened) }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.history_reopen_this_workout)) }
            if (state.active != null) Text(stringResource(R.string.history_finish_your_current_workout_before_reopening), style = MaterialTheme.typography.bodySmall)
        }
        if (session.skipped.isNotEmpty()) item {
            val exercises = PlanParser.parse(session.currentPlanJson).workouts.first { it.day == session.day }.exercises
            InfoCard(stringResource(R.string.common_skipped_this_session), exercises.filter { it.id in session.skipped }.joinToString("\n") { it.name })
        }
        if (sets.isEmpty()) item { InfoCard(stringResource(R.string.history_no_sets_logged), if (session.endedAt == null) stringResource(R.string.history_resume_this_workout_from_the_workout) else stringResource(R.string.history_this_session_was_finished_without_any)) }
        sets.groupBy { it.exerciseId to it.machineId }.forEach { (_, rows) ->
            item {
                Spacer(Modifier.height(8.dp))
                SectionTitle(rows.first().exerciseName)
                Text(rows.first().machineName, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            items(rows, key = { it.id }) { set -> SetRow(rows.indexOf(set) + 1, set, !busy, { editing = set }, { deleting = set }) }
        }
    }
    editing?.let { EditSetDialog(it, state, vm, busy) { editing = null } }
    deleting?.let { DeleteSetDialog(it, vm, busy) { deleting = null } }
}
