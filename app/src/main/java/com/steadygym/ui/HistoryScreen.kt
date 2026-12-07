package com.steadygym.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.steadygym.GymViewModel
import com.steadygym.model.*

@Composable fun HistoryScreen(state: GymState, onSession: (String) -> Unit) {
    val finished = state.sessions.count { it.endedAt != null }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        item { PageTitle("Your training log", "Small steps add up.", "$finished completed ${if (finished == 1) "workout" else "workouts"} · ${state.sets.size} sets saved") }
        if (state.sessions.isEmpty()) item { InfoCard("Your first session starts here", "Save a set in Workout. Every session will appear here, with the exact equipment, weights and reps you used.") }
        items(state.sessions, key = { it.id }) { session ->
            val sets = state.sets.filter { it.sessionId == session.id }
            Card(onClick = { onSession(session.id) }, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(session.startedAt.dateLabel(), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    Text(session.label, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                    val count = sets.distinctBy { it.exerciseId }.size
                    Text("$count ${if (count == 1) "exercise" else "exercises"} · ${sets.size} sets · ${if (session.endedAt == null) "In progress" else "Completed"}", style = MaterialTheme.typography.bodyMedium)
                    Text("View sets and machines →", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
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
        item { PageTitle(session.startedAt.dateLabel(), session.label, "${session.day.dayLabel()} routine · ${sets.size} saved sets") }
        if (session.endedAt != null) item {
            OutlinedButton(enabled = !busy && state.active == null, onClick = { vm.reopenSession(session.id, onReopened) }, modifier = Modifier.fillMaxWidth()) { Text("Reopen this workout") }
            if (state.active != null) Text("Finish your current workout before reopening another.", style = MaterialTheme.typography.bodySmall)
        }
        if (session.skipped.isNotEmpty()) item {
            val exercises = PlanParser.parse(session.currentPlanJson).workouts.first { it.day == session.day }.exercises
            InfoCard("Skipped this session", exercises.filter { it.id in session.skipped }.joinToString("\n") { it.name })
        }
        if (sets.isEmpty()) item { InfoCard("No sets logged", if (session.endedAt == null) "Resume this workout from the Workout tab." else "This session was finished without any saved sets.") }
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
