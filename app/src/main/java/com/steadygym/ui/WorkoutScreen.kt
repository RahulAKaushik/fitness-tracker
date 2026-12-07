package com.steadygym.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.steadygym.model.*
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@Composable fun WorkoutScreen(state: GymState, activePlan: TrainingPlan?, selectedDay: String, selectDay: (String) -> Unit,
    busy: Boolean, onStart: (String) -> Unit, onFinish: () -> Unit, onEdit: (String) -> Unit, onEditSession: (Session) -> Unit, onBackup: () -> Unit, onDismissBackup: () -> Unit, onExercise: (String, String) -> Unit) {
    val active = state.active
    val plan = if (active?.day == selectedDay) activePlan ?: state.plan else state.plan
    val workout = plan.workouts.firstOrNull { it.day == selectedDay }
    val currentSets = state.sets.filter { it.sessionId == active?.id }
    LazyColumn(Modifier.fillMaxSize().testTag("workoutList"), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
        item { PageTitle("Steady Gym", "One set at a time.", LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE, d MMMM"))) }
        if (state.preferences.backupDue(state.sessions)) item {
            Card { Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionTitle("Time for a backup")
                Text("Save your workout records and machine photos. Plan JSON alone does not contain your log.")
                Button(onClick = onBackup) { Text("Open backup options") }
                TextButton(onClick = onDismissBackup, enabled = !busy) { Text("Remind me after more sessions") }
            } }
        }
        if (active != null && active.day != selectedDay) item {
            Card(onClick = { selectDay(active.day) }, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                Column(Modifier.fillMaxWidth().padding(18.dp)) { SectionTitle("Workout in progress"); Text("${active.label} · Tap to resume") }
            }
        }
        item {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PlanParser.days.forEach { day -> FilterChip(selectedDay == day, onClick = { selectDay(day) }, label = { Text(day.take(3).dayLabel()) }) }
            }
        }
        item {
            OutlinedButton(enabled = !busy, onClick = { onEdit(selectedDay) }, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Outlined.EditCalendar, null); Spacer(Modifier.width(8.dp))
                Text(if (state.plan.workouts.any { it.day == selectedDay }) "Edit workout / move day" else "Create workout for this day")
            }
        }
        if (workout == null) {
            item { Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                Column(Modifier.fillMaxWidth().padding(24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Icon(Icons.Outlined.SelfImprovement, null, Modifier.size(40.dp))
                    Text("Room to recover.", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                    Text("No workout is scheduled for ${selectedDay.dayLabel()}. Choose any training day above when you're ready.")
                }
            } }
            item { InfoCard("Your routine", "${state.plan.workouts.size} training days · ${state.plan.prescriptionLabel}\n${state.plan.title}") }
        } else {
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                    Column(Modifier.fillMaxWidth().padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("${selectedDay.dayLabel()} · ${plan.prescriptionLabel}", style = MaterialTheme.typography.labelLarge)
                        Text(workout.label, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                        Text(workout.focus, style = MaterialTheme.typography.bodyMedium)
                        Text("${workout.exercises.size} exercises  ·  ${workout.exercises.sumOf { it.prescription.sets }} planned sets", style = MaterialTheme.typography.labelLarge)
                        if (active?.day == selectedDay) {
                            val done = workout.exercises.sumOf { e -> minOf(e.prescription.sets, currentSets.count { it.slotId == e.id }) }
                            LinearProgressIndicator(progress = { done.toFloat() / workout.exercises.sumOf { it.prescription.sets } }, modifier = Modifier.fillMaxWidth())
                            Text("${currentSets.size} sets saved · In progress", style = MaterialTheme.typography.bodySmall)
                            OutlinedButton(onClick = { onEditSession(active) }, enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text("Edit this session only") }
                            Button(onClick = onFinish, enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text("Finish workout") }
                        } else Button(onClick = { onStart(selectedDay) }, enabled = !busy && active == null, modifier = Modifier.fillMaxWidth()) { Text(if (active == null) "Start workout" else "Finish your active workout first") }
                    }
                }
            }
            item { InfoCard("First, warm up · ${plan.warmup} min", plan.practice.ifBlank { "Follow your warm-up routine before your working sets." }) }
            item { SectionTitle("Today's exercises") }
            itemsIndexed(workout.exercises, key = { _, e -> e.id }) { index, e ->
                val count = if (active?.day == selectedDay) currentSets.count { it.slotId == e.id } else 0
                ExerciseCard(e, index + 1, count, skipped = active?.day == selectedDay && e.id in active.skipped) { onExercise(selectedDay, e.id) }
            }
            if (workout.cardio.isNotBlank()) item { InfoCard("Finish with cardio", workout.cardio) }
            item { InfoCard("Cool down · ${plan.cooldown} min", plan.effort.ifBlank { "Follow the recovery guidance in your plan." }) }
        }
    }
}

@Composable fun ExerciseCard(exercise: Exercise, index: Int?, completed: Int = 0, skipped: Boolean = false, onClick: () -> Unit) {
    Card(onClick = onClick, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        Row(Modifier.fillMaxWidth().padding(18.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Box(Modifier.size(40.dp).background(MaterialTheme.colorScheme.secondaryContainer, CircleShape), contentAlignment = Alignment.Center) {
                if (skipped) Icon(Icons.Outlined.SkipNext, "Skipped this session", Modifier.size(20.dp))
                else if (completed >= exercise.prescription.sets) Icon(Icons.Outlined.Check, "Planned sets logged", Modifier.size(20.dp))
                else if (index != null) Text(index.toString().padStart(2, '0'), style = MaterialTheme.typography.labelLarge)
                else Icon(Icons.Outlined.FitnessCenter, null, Modifier.size(20.dp))
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(exercise.name, fontWeight = FontWeight.SemiBold)
                Text("${exercise.prescription.sets} sets × ${exercise.prescription.reps} reps${if (exercise.prescription.perArm) " / arm" else ""}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (skipped) Text("Skipped this session", color = MaterialTheme.colorScheme.primary)
                if (completed > 0) Text("$completed sets saved", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
            }
            Icon(Icons.Outlined.ChevronRight, "Open exercise")
        }
    }
}
