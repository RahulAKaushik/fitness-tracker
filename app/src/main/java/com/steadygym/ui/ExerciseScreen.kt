package com.steadygym.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import coil.compose.AsyncImage
import com.steadygym.GymViewModel
import com.steadygym.R
import com.steadygym.model.*
import kotlinx.coroutines.delay
import org.json.JSONObject
import java.io.File

@OptIn(ExperimentalLayoutApi::class)
/**
 * [initialVariant] is the alternative to start on (the one just added, for instance). [onAddAlternative] opens the picker
 * for a new alternative; it is null where alternatives cannot be added, such as a saved library entry.
 */
@Composable fun ExerciseScreen(exercise: Exercise, workout: Workout, state: GymState, vm: GymViewModel, busy: Boolean, canLog: Boolean,
    initialVariant: String? = null, onAddAlternative: (() -> Unit)? = null) {
    val context = LocalContext.current
    var showGuide by rememberSaveable { mutableStateOf(!canLog) }
    val active = state.active
    val lastSlot = state.sets.lastOrNull { it.slotId == exercise.id && it.sessionId == active?.id }
    var variant by rememberSaveable { mutableStateOf(initialVariant ?: lastSlot?.exerciseId ?: exercise.id) }
    val alternative = exercise.alternatives.firstOrNull { it.id == variant }
    val exerciseId = alternative?.id ?: exercise.id
    val name = alternative?.name ?: exercise.name
    var machineOpen by remember { mutableStateOf(false) }
    var machineId by rememberSaveable(exerciseId) { mutableStateOf(MachineDefaults.preselected(exerciseId, state.machines, state.sets, active?.id)) }
    val machines = state.machines.filter { it.exerciseId == exerciseId }
    val machine = machines.firstOrNull { it.id == machineId }
    var machineDialog by rememberSaveable { mutableStateOf(false) }
    var editingMachineId by rememberSaveable { mutableStateOf<String?>(null) }
    var removingMachineId by rememberSaveable { mutableStateOf<String?>(null) }
    val removingMachine = state.machines.firstOrNull { it.id == removingMachineId }
    val editingMachine = state.machines.firstOrNull { it.id == editingMachineId }
    val previous = state.sets.filter { it.exerciseId == exerciseId && it.machineId == machine?.id && it.sessionId != active?.id }
    val last = previous.lastOrNull()
    val saved = state.sets.filter { it.sessionId == active?.id && it.slotId == exercise.id && it.exerciseId == exerciseId && it.machineId == machine?.id }
    var weight by rememberSaveable(exerciseId, machine?.id) { mutableStateOf((saved.lastOrNull() ?: last)?.weight?.kg() ?: "") }
    var reps by rememberSaveable(exerciseId, machine?.id) { mutableStateOf((saved.lastOrNull() ?: last)?.reps?.toString() ?: "") }
    var error by remember { mutableStateOf<String?>(null) }
    var editing by remember { mutableStateOf<LoggedSet?>(null) }
    var deleting by remember { mutableStateOf<LoggedSet?>(null) }
    val skipped = active?.day == workout.day && exercise.id in active.skipped
    val repeatSet = saved.lastOrNull() ?: last
    fun save(w: Double, r: Int) { vm.saveWorkingSet(workout.day, exerciseId, name, exercise.id, machine, w, r, exercise.prescription.restSeconds) }
    val guides = remember { JSONObject(context.assets.open("video_guides.json").bufferedReader().use { it.readText() }) }
    val video = alternative?.videoUrl ?: if (alternative == null) exercise.videoUrl ?: guides.optString(exercise.id).takeIf { it.isNotBlank() } else null
    val noAppForLink = stringResource(R.string.common_no_app_could_open_this_link)
    fun openLink(url: String) {
        try { context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri())) }
        catch (_: Exception) { vm.message.value = noAppForLink }
    }
    LazyColumn(Modifier.fillMaxSize().imePadding().testTag("exerciseList"), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
        item {
            PageTitle(workout.label, name)
            Spacer(Modifier.height(16.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatTile(stringResource(R.string.exercise_stat_sets), exercise.prescription.sets.toString(), Modifier.weight(1f))
                StatTile(if (exercise.prescription.perArm) stringResource(R.string.exercise_stat_reps_per_arm) else stringResource(R.string.exercise_stat_reps), exercise.prescription.reps, Modifier.weight(1f))
                StatTile(stringResource(R.string.exercise_stat_rest), stringResource(R.string.exercise_stat_rest_value, exercise.prescription.restSeconds), Modifier.weight(1f))
            }
            Spacer(Modifier.height(12.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = !showGuide, onClick = { showGuide = false }, label = { Text(if (canLog) stringResource(R.string.exercise_log_machines) else stringResource(R.string.exercise_my_machines)) })
                FilterChip(selected = showGuide, onClick = { showGuide = true }, label = { Text(stringResource(R.string.exercise_technique_video)) })
            }
        }
        if (exercise.alternatives.isNotEmpty() || onAddAlternative != null) item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionTitle(stringResource(R.string.exercise_swap_title))
                    Text(stringResource(R.string.exercise_swap_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = alternative == null, onClick = { variant = exercise.id }, label = { Text(exercise.name) })
                        exercise.alternatives.forEach { a -> FilterChip(selected = alternative?.id == a.id, onClick = { variant = a.id }, label = { Text(a.name) }) }
                        if (onAddAlternative != null) AssistChip(onClick = onAddAlternative, enabled = !busy, label = { Text(stringResource(R.string.exercise_add_alternative)) }, leadingIcon = { Icon(Icons.Outlined.Add, null, Modifier.size(18.dp)) })
                    }
                }
            }
        }
        if (showGuide) item { PersonalGuideCard(exerciseId, state, vm, busy) }
        if (showGuide) item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SectionTitle(if (alternative == null) stringResource(R.string.common_how_to_perform_it) else stringResource(R.string.exercise_about_this_alternative))
                    Text(if (alternative != null) alternative.notes.ifBlank { stringResource(R.string.exercise_open_a_video_demonstration_for_this) } else exercise.cues.ifBlank { stringResource(R.string.exercise_no_technique_notes_were_included_in) })
                    if (video != null) FilledTonalButton(onClick = { openLink(video) }, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Outlined.PlayCircle, null); Spacer(Modifier.width(8.dp)); Text(stringResource(R.string.common_open_video_guide)) }
                    TextButton(onClick = { openLink("https://www.youtube.com/results?search_query=${Uri.encode("$name exercise proper technique tutorial")}") }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.exercise_find_videos_on_youtube, if (video != null) stringResource(R.string.exercise_more_prefix) else "")) }
                    Text(stringResource(R.string.exercise_videos_open_externally_and_need_internet), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        if (!showGuide) item {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SectionTitle(stringResource(R.string.exercise_your_machine))
                Box {
                    OutlinedButton(onClick = { machineOpen = true }, modifier = Modifier.fillMaxWidth()) { Text(machine?.name ?: stringResource(R.string.exercise_free_weights_no_machine), Modifier.weight(1f)); Icon(Icons.Outlined.ExpandMore, null) }
                    DropdownMenu(expanded = machineOpen, onDismissRequest = { machineOpen = false }) {
                        DropdownMenuItem(text = { Text(stringResource(R.string.exercise_free_weights_no_machine)) }, onClick = { machineId = null; machineOpen = false })
                        machines.forEach { m -> DropdownMenuItem(text = { Text(m.name) }, onClick = { machineId = m.id; machineOpen = false }) }
                    }
                }
                machine?.photo?.let { AsyncImage(File(vm.repository.photoDir, it), stringResource(R.string.exercise_photo_of, machine.name), Modifier.fillMaxWidth().heightIn(max = 220.dp)) }
                if (!machine?.notes.isNullOrBlank()) Text(machine!!.notes, style = MaterialTheme.typography.bodyMedium)
                FlowRow {
                    TextButton(onClick = { editingMachineId = null; machineDialog = true }) { Icon(Icons.Outlined.Add, null); Text(stringResource(R.string.exercise_add_machine)) }
                    if (machine != null) TextButton(onClick = { editingMachineId = machine.id; machineDialog = true }) { Text(stringResource(R.string.common_edit_machine)) }
                    if (machine != null) TextButton(enabled = !busy, onClick = { removingMachineId = machine.id }) { Text(stringResource(R.string.machine_remove_machine)) }
                }
            }
        }
        if (canLog && !showGuide) {
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                    Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        SectionTitle(stringResource(R.string.exercise_log_a_working_set))
                        Text(stringResource(R.string.exercise_next_working_set_target, state.sets.count { it.sessionId == active?.id && it.slotId == exercise.id } + 1, exercise.prescription.sets), style = MaterialTheme.typography.bodyMedium)
                        if (skipped) Text(stringResource(R.string.exercise_skipped_this_session_include_it_again))
                        if (active != null && active.day != workout.day) Text(stringResource(R.string.exercise_finish_your_workout_before_starting_this, active.label))
                        OutlinedTextField(weight, { weight = it; error = null }, label = { Text(stringResource(R.string.exercise_weight_kg)) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            OutlinedButton(enabled = !busy, onClick = { weight = ((weight.replace(',', '.').toDoubleOrNull() ?: 0.0) - state.preferences.kgStep).coerceIn(0.0, 2000.0).kg() }) { Text(stringResource(R.string.exercise_weight_minus, state.preferences.kgStep.kg())) }
                            OutlinedButton(enabled = !busy, onClick = { weight = ((weight.replace(',', '.').toDoubleOrNull() ?: 0.0) + state.preferences.kgStep).coerceIn(0.0, 2000.0).kg() }) { Text(stringResource(R.string.exercise_weight_plus, state.preferences.kgStep.kg())) }
                        }
                        OutlinedTextField(reps, { reps = it; error = null }, label = { Text(if (exercise.prescription.perArm) stringResource(R.string.exercise_reps_per_arm_label) else stringResource(R.string.exercise_reps_label)) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.fillMaxWidth())
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            OutlinedButton(enabled = !busy, onClick = { reps = ((reps.toIntOrNull() ?: 1) - state.preferences.repsStep).coerceIn(1, 1000).toString() }) { Text(stringResource(R.string.exercise_reps_minus, state.preferences.repsStep)) }
                            OutlinedButton(enabled = !busy, onClick = { reps = ((reps.toIntOrNull() ?: 0) + state.preferences.repsStep).coerceIn(1, 1000).toString() }) { Text(stringResource(R.string.exercise_reps_plus, state.preferences.repsStep)) }
                        }
                        StepSettings(state.preferences, vm, busy)
                        error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                        Text(stringResource(R.string.exercise_use_displayed_kg_or_kg_per), style = MaterialTheme.typography.bodySmall)
                        Button(onClick = {
                            try {
                                val (w, r) = SetValidation.parse(weight, reps)
                                save(w, r)
                            } catch (e: IllegalArgumentException) { error = e.message }
                        }, enabled = !busy && !skipped && (active == null || active.day == workout.day), modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                            Icon(Icons.Outlined.Check, null); Spacer(Modifier.width(8.dp)); Text(if (active == null) stringResource(R.string.exercise_start_workout_save_set) else stringResource(R.string.exercise_save_set))
                        }
                        repeatSet?.let { previousSet ->
                            OutlinedButton(enabled = !busy && !skipped && (active == null || active.day == workout.day), onClick = {
                                weight = previousSet.weight.kg(); reps = previousSet.reps.toString(); save(previousSet.weight, previousSet.reps)
                            }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(stringResource(R.string.exercise_repeat_last_set, previousSet.weight.kg(), previousSet.reps)) }
                            Text(stringResource(R.string.exercise_uses_your_last_set_on, machine?.name ?: stringResource(R.string.exercise_free_weights_inline)), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
            item { SectionTitle(stringResource(R.string.exercise_this_workout_sets_on_this_equipment, saved.size)) }
            if (saved.isEmpty()) item { Text(stringResource(R.string.exercise_each_saved_set_appears_here_immediately), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            itemsIndexed(saved, key = { _, set -> set.id }) { i, set -> SetRow(i + 1, set, !busy, { editing = set }, { deleting = set }) }
        } else if (!canLog && !showGuide) item { InfoCard(stringResource(R.string.exercise_ready_to_train), stringResource(R.string.exercise_open_a_day_in_workout_to)) }
        if (!showGuide) item {
            InfoCard(stringResource(R.string.exercise_last_time, machine?.name ?: stringResource(R.string.exercise_free_weights_inline)), if (last == null) stringResource(R.string.exercise_no_earlier_sessions_on_this_equipment) else "${last.loggedAt.dateLabel()}\n" + previous.filter { it.sessionId == last.sessionId }.joinToString("  ·  ") { context.getString(R.string.exercise_set_weight_reps, it.weight.kg(), it.reps.toString()) })
        }
    }
    if (machineDialog) MachineDialog(exerciseId, editingMachine, vm, busy, onDismiss = { machineDialog = false }) { id -> machineId = id; machineDialog = false }
    removingMachine?.let { m -> RemoveMachineDialog(m, state, vm, busy, onDismiss = { removingMachineId = null }) { next -> machineId = next; removingMachineId = null } }
    editing?.let { set -> EditSetDialog(set, state, vm, busy) { editing = null } }
    deleting?.let { set -> DeleteSetDialog(set, vm, busy) { deleting = null } }
}

@Composable private fun StatTile(label: String, value: String, modifier: Modifier) {
    Surface(modifier, shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.secondaryContainer) {
        Column(Modifier.padding(vertical = 16.dp, horizontal = 8.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall)
            Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable fun SetRow(index: Int, set: LoggedSet, enabled: Boolean, edit: () -> Unit, delete: () -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("$index", Modifier.width(32.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(stringResource(R.string.exercise_set_weight_reps, set.weight.kg(), set.reps), Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
            IconButton(onClick = edit, enabled = enabled) { Icon(Icons.Outlined.Edit, stringResource(R.string.exercise_edit_set_description, index), Modifier.size(20.dp)) }
            IconButton(onClick = delete, enabled = enabled) { Icon(Icons.Outlined.DeleteOutline, stringResource(R.string.exercise_delete_set_description, index), Modifier.size(20.dp)) }
        }
    }
}

@Composable fun EditSetDialog(set: LoggedSet, state: GymState, vm: GymViewModel, busy: Boolean, dismiss: () -> Unit) {
    var weight by rememberSaveable(set.id) { mutableStateOf(set.weight.kg()) }
    var reps by rememberSaveable(set.id) { mutableStateOf(set.reps.toString()) }
    var error by remember { mutableStateOf<String?>(null) }
    val setUpdated = stringResource(R.string.exercise_set_updated)
    AlertDialog(onDismissRequest = dismiss, title = { Text(stringResource(R.string.exercise_edit_set_title)) }, text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("${set.exerciseName}\n${set.machineName}")
            OutlinedTextField(weight, { weight = it }, label = { Text(stringResource(R.string.exercise_weight_kg)) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true)
            OutlinedTextField(reps, { reps = it }, label = { Text(stringResource(R.string.exercise_reps_label)) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true)
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        }
    }, confirmButton = { TextButton(enabled = !busy, onClick = {
        try { val (w, r) = SetValidation.parse(weight, reps); vm.run(setUpdated, done = dismiss) { vm.repository.saveSet(set.sessionId, set.exerciseId, set.exerciseName, set.slotId, state.machines.firstOrNull { it.id == set.machineId }, w, r, set) } }
        catch (e: Exception) { error = e.message }
    }) { Text(stringResource(R.string.exercise_save_changes)) } }, dismissButton = { TextButton(onClick = dismiss) { Text(stringResource(R.string.action_cancel)) } })
}

@Composable fun DeleteSetDialog(set: LoggedSet, vm: GymViewModel, busy: Boolean, dismiss: () -> Unit) {
    AlertDialog(onDismissRequest = dismiss, title = { Text(stringResource(R.string.exercise_delete_this_set)) }, text = { Text(stringResource(R.string.exercise_delete_set_message, set.exerciseName, set.weight.kg(), set.reps)) },
        confirmButton = { TextButton(enabled = !busy, onClick = { vm.deleteSet(set.id); dismiss() }) { Text(stringResource(R.string.exercise_delete_set_button)) } }, dismissButton = { TextButton(onClick = dismiss) { Text(stringResource(R.string.action_cancel)) } })
}
