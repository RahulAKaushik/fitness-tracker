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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.steadygym.R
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
        item { PageTitle(stringResource(R.string.app_name), stringResource(R.string.workout_one_set_at_a_time), LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE, d MMMM"))) }
        if (state.preferences.backupDue(state.sessions)) item {
            Card { Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionTitle(stringResource(R.string.workout_time_for_a_backup))
                Text(stringResource(R.string.workout_save_your_workout_records_and_machine))
                Button(onClick = onBackup) { Text(stringResource(R.string.workout_open_backup_options)) }
                TextButton(onClick = onDismissBackup, enabled = !busy) { Text(stringResource(R.string.workout_remind_me_after_more_sessions)) }
            } }
        }
        if (active != null && active.day != selectedDay) item {
            Card(onClick = { selectDay(active.day) }, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                Column(Modifier.fillMaxWidth().padding(18.dp)) { SectionTitle(stringResource(R.string.workout_workout_in_progress)); Text(stringResource(R.string.workout_tap_to_resume, active.label)) }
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
                Text(if (state.plan.workouts.any { it.day == selectedDay }) stringResource(R.string.workout_edit_workout_move_day) else stringResource(R.string.workout_create_workout_for_this_day))
            }
        }
        if (workout == null) {
            item { Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                Column(Modifier.fillMaxWidth().padding(24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Icon(Icons.Outlined.SelfImprovement, null, Modifier.size(40.dp))
                    Text(stringResource(R.string.workout_room_to_recover), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                    Text(stringResource(R.string.workout_no_workout_is_scheduled_for_choose, selectedDay.dayLabel()))
                }
            } }
            item { InfoCard(stringResource(R.string.workout_your_routine), stringResource(R.string.workout_training_days, state.plan.workouts.size, state.plan.prescriptionLabel, state.plan.title)) }
        } else {
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                    Column(Modifier.fillMaxWidth().padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("${selectedDay.dayLabel()} · ${plan.prescriptionLabel}", style = MaterialTheme.typography.labelLarge)
                        Text(workout.label, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                        Text(workout.focus, style = MaterialTheme.typography.bodyMedium)
                        Text(stringResource(R.string.workout_exercises_planned_sets, workout.exercises.size, workout.exercises.sumOf { it.prescription.sets }), style = MaterialTheme.typography.labelLarge)
                        if (active?.day == selectedDay) {
                            val done = workout.exercises.sumOf { e -> minOf(e.prescription.sets, currentSets.count { it.slotId == e.id }) }
                            LinearProgressIndicator(progress = { done.toFloat() / workout.exercises.sumOf { it.prescription.sets } }, modifier = Modifier.fillMaxWidth())
                            Text(stringResource(R.string.workout_sets_saved_in_progress, currentSets.size), style = MaterialTheme.typography.bodySmall)
                            OutlinedButton(onClick = { onEditSession(active) }, enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.workout_edit_this_session_only)) }
                            Button(onClick = onFinish, enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.common_finish_workout)) }
                        } else Button(onClick = { onStart(selectedDay) }, enabled = !busy && active == null, modifier = Modifier.fillMaxWidth()) { Text(if (active == null) stringResource(R.string.workout_start_workout) else stringResource(R.string.workout_finish_your_active_workout_first)) }
                    }
                }
            }
            item { InfoCard(stringResource(R.string.workout_first_warm_up_min, plan.warmup), plan.practice.ifBlank { stringResource(R.string.workout_follow_your_warm_up_routine_before) }) }
            item { SectionTitle(stringResource(R.string.workout_today_s_exercises)) }
            itemsIndexed(workout.exercises, key = { _, e -> e.id }) { index, e ->
                val count = if (active?.day == selectedDay) currentSets.count { it.slotId == e.id } else 0
                ExerciseCard(e, index + 1, count, skipped = active?.day == selectedDay && e.id in active.skipped) { onExercise(selectedDay, e.id) }
            }
            if (workout.cardio.isNotBlank()) item { InfoCard(stringResource(R.string.workout_finish_with_cardio), workout.cardio) }
            item { InfoCard(stringResource(R.string.workout_cool_down_min, plan.cooldown), plan.effort.ifBlank { stringResource(R.string.workout_follow_the_recovery_guidance_in_your) }) }
        }
    }
}

@Composable fun ExerciseCard(exercise: Exercise, index: Int?, completed: Int = 0, skipped: Boolean = false, onClick: () -> Unit) {
    Card(onClick = onClick, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        Row(Modifier.fillMaxWidth().padding(18.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Box(Modifier.size(40.dp).background(MaterialTheme.colorScheme.secondaryContainer, CircleShape), contentAlignment = Alignment.Center) {
                if (skipped) Icon(Icons.Outlined.SkipNext, stringResource(R.string.common_skipped_this_session), Modifier.size(20.dp))
                else if (completed >= exercise.prescription.sets) Icon(Icons.Outlined.Check, stringResource(R.string.workout_planned_sets_logged), Modifier.size(20.dp))
                else if (index != null) Text(index.toString().padStart(2, '0'), style = MaterialTheme.typography.labelLarge)
                else Icon(Icons.Outlined.FitnessCenter, null, Modifier.size(20.dp))
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(exercise.name, fontWeight = FontWeight.SemiBold)
                Text(stringResource(R.string.workout_sets_reps, exercise.prescription.sets, exercise.prescription.reps, if (exercise.prescription.perArm) stringResource(R.string.workout_per_arm_suffix) else ""), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (skipped) Text(stringResource(R.string.common_skipped_this_session), color = MaterialTheme.colorScheme.primary)
                if (completed > 0) Text(stringResource(R.string.workout_sets_saved, completed), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
            }
            Icon(Icons.Outlined.ChevronRight, stringResource(R.string.workout_open_exercise))
        }
    }
}
