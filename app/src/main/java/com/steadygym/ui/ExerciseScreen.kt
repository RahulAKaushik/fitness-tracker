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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import coil.compose.AsyncImage
import com.steadygym.GymViewModel
import com.steadygym.model.*
import kotlinx.coroutines.delay
import org.json.JSONObject
import java.io.File

@OptIn(ExperimentalLayoutApi::class)
@Composable fun ExerciseScreen(exercise: Exercise, workout: Workout, state: GymState, vm: GymViewModel, busy: Boolean, canLog: Boolean) {
    val context = LocalContext.current
    var showGuide by rememberSaveable { mutableStateOf(!canLog) }
    val active = state.active
    val lastSlot = state.sets.lastOrNull { it.slotId == exercise.id && it.sessionId == active?.id }
    var variant by rememberSaveable { mutableStateOf(lastSlot?.exerciseId ?: exercise.id) }
    val alternative = exercise.alternatives.firstOrNull { it.id == variant }
    val exerciseId = alternative?.id ?: exercise.id
    val name = alternative?.name ?: exercise.name
    var alternativesOpen by remember { mutableStateOf(false) }
    var machineOpen by remember { mutableStateOf(false) }
    var machineId by rememberSaveable(exerciseId) { mutableStateOf(state.sets.lastOrNull { it.exerciseId == exerciseId }?.machineId) }
    val machines = state.machines.filter { it.exerciseId == exerciseId }
    val machine = machines.firstOrNull { it.id == machineId }
    var machineDialog by rememberSaveable { mutableStateOf(false) }
    var editingMachineId by rememberSaveable { mutableStateOf<String?>(null) }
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
    fun openLink(url: String) {
        try { context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri())) }
        catch (_: Exception) { vm.message.value = "No app could open this link. Install a browser or YouTube." }
    }
    LazyColumn(Modifier.fillMaxSize().imePadding().testTag("exerciseList"), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
        item {
            PageTitle(workout.label, name)
            Spacer(Modifier.height(16.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatTile("SETS", exercise.prescription.sets.toString(), Modifier.weight(1f))
                StatTile(if (exercise.prescription.perArm) "REPS / ARM" else "REPS", exercise.prescription.reps, Modifier.weight(1f))
                StatTile("REST", "${exercise.prescription.restSeconds}s", Modifier.weight(1f))
            }
            Spacer(Modifier.height(12.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = !showGuide, onClick = { showGuide = false }, label = { Text(if (canLog) "Log & machines" else "My machines") })
                FilterChip(selected = showGuide, onClick = { showGuide = true }, label = { Text("Technique & video") })
            }
        }
        if (exercise.alternatives.isNotEmpty()) item {
            Box {
                OutlinedButton(onClick = { alternativesOpen = true }, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Outlined.SwapHoriz, null); Spacer(Modifier.width(8.dp)); Text("Choose exercise variation") }
                DropdownMenu(expanded = alternativesOpen, onDismissRequest = { alternativesOpen = false }) {
                    DropdownMenuItem(text = { Text(exercise.name) }, onClick = { variant = exercise.id; alternativesOpen = false })
                    exercise.alternatives.forEach { a -> DropdownMenuItem(text = { Text(a.name) }, onClick = { variant = a.id; alternativesOpen = false }) }
                }
            }
            Text("Alternatives replace this exercise. They have separate machine and weight history.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (showGuide) item { PersonalGuideCard(exerciseId, state, vm, busy) }
        if (showGuide) item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SectionTitle(if (alternative == null) "How to perform it" else "About this alternative")
                    Text(if (alternative != null) alternative.notes.ifBlank { "Open a video demonstration for this variation." } else exercise.cues.ifBlank { "No technique notes were included in this plan. Open a video demonstration below." })
                    if (video != null) FilledTonalButton(onClick = { openLink(video) }, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Outlined.PlayCircle, null); Spacer(Modifier.width(8.dp)); Text("Open video guide") }
                    TextButton(onClick = { openLink("https://www.youtube.com/results?search_query=${Uri.encode("$name exercise proper technique tutorial")}") }, modifier = Modifier.fillMaxWidth()) { Text("Find ${if (video != null) "more " else ""}videos on YouTube") }
                    Text("Videos open externally and need internet.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        if (!showGuide) item {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SectionTitle("Your machine")
                Box {
                    OutlinedButton(onClick = { machineOpen = true }, modifier = Modifier.fillMaxWidth()) { Text(machine?.name ?: "Free weights / no machine", Modifier.weight(1f)); Icon(Icons.Outlined.ExpandMore, null) }
                    DropdownMenu(expanded = machineOpen, onDismissRequest = { machineOpen = false }) {
                        DropdownMenuItem(text = { Text("Free weights / no machine") }, onClick = { machineId = null; machineOpen = false })
                        machines.forEach { m -> DropdownMenuItem(text = { Text(m.name) }, onClick = { machineId = m.id; machineOpen = false }) }
                    }
                }
                machine?.photo?.let { AsyncImage(File(vm.repository.photoDir, it), "Photo of ${machine.name}", Modifier.fillMaxWidth().heightIn(max = 220.dp)) }
                if (!machine?.notes.isNullOrBlank()) Text(machine!!.notes, style = MaterialTheme.typography.bodyMedium)
                Row {
                    TextButton(onClick = { editingMachineId = null; machineDialog = true }) { Icon(Icons.Outlined.Add, null); Text("Add machine") }
                    if (machine != null) TextButton(onClick = { editingMachineId = machine.id; machineDialog = true }) { Text("Edit machine") }
                }
            }
        }
        if (canLog && !showGuide) {
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                    Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        SectionTitle("Log a working set")
                        Text("Next working set: ${state.sets.count { it.sessionId == active?.id && it.slotId == exercise.id } + 1} · target ${exercise.prescription.sets}", style = MaterialTheme.typography.bodyMedium)
                        if (skipped) Text("Skipped this session. Include it again in Edit this session only to log more sets.")
                        if (active != null && active.day != workout.day) Text("Finish your ${active.label} workout before starting this day.")
                        OutlinedTextField(weight, { weight = it; error = null }, label = { Text("Weight · kg") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            OutlinedButton(enabled = !busy, onClick = { weight = ((weight.replace(',', '.').toDoubleOrNull() ?: 0.0) - state.preferences.kgStep).coerceIn(0.0, 2000.0).kg() }) { Text("−${state.preferences.kgStep.kg()} kg") }
                            OutlinedButton(enabled = !busy, onClick = { weight = ((weight.replace(',', '.').toDoubleOrNull() ?: 0.0) + state.preferences.kgStep).coerceIn(0.0, 2000.0).kg() }) { Text("+${state.preferences.kgStep.kg()} kg") }
                        }
                        OutlinedTextField(reps, { reps = it; error = null }, label = { Text(if (exercise.prescription.perArm) "Reps / arm" else "Reps") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.fillMaxWidth())
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            OutlinedButton(enabled = !busy, onClick = { reps = ((reps.toIntOrNull() ?: 1) - state.preferences.repsStep).coerceIn(1, 1000).toString() }) { Text("−${state.preferences.repsStep} reps") }
                            OutlinedButton(enabled = !busy, onClick = { reps = ((reps.toIntOrNull() ?: 0) + state.preferences.repsStep).coerceIn(1, 1000).toString() }) { Text("+${state.preferences.repsStep} reps") }
                        }
                        StepSettings(state.preferences, vm, busy)
                        error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                        Text("Use displayed kg, or kg per dumbbell.", style = MaterialTheme.typography.bodySmall)
                        Button(onClick = {
                            try {
                                val (w, r) = SetValidation.parse(weight, reps)
                                save(w, r)
                            } catch (e: IllegalArgumentException) { error = e.message }
                        }, enabled = !busy && !skipped && (active == null || active.day == workout.day), modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                            Icon(Icons.Outlined.Check, null); Spacer(Modifier.width(8.dp)); Text(if (active == null) "Start workout & save set" else "Save set")
                        }
                        repeatSet?.let { previousSet ->
                            OutlinedButton(enabled = !busy && !skipped && (active == null || active.day == workout.day), onClick = {
                                weight = previousSet.weight.kg(); reps = previousSet.reps.toString(); save(previousSet.weight, previousSet.reps)
                            }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Repeat last set · ${previousSet.weight.kg()} kg × ${previousSet.reps}") }
                            Text("Uses your last set on ${machine?.name ?: "free weights / no machine"}.", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
            item { SectionTitle("This workout · ${saved.size} sets on this equipment") }
            if (saved.isEmpty()) item { Text("Each saved set appears here immediately.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            itemsIndexed(saved, key = { _, set -> set.id }) { i, set -> SetRow(i + 1, set, !busy, { editing = set }, { deleting = set }) }
        } else if (!canLog && !showGuide) item { InfoCard("Ready to train?", "Open a day in Workout to start logging. Your machine choices and photos are available there too.") }
        if (!showGuide) item {
            InfoCard("Last time · ${machine?.name ?: "free weights / no machine"}", if (last == null) "No earlier sessions on this equipment." else "${last.loggedAt.dateLabel()}\n" + previous.filter { it.sessionId == last.sessionId }.joinToString("  ·  ") { "${it.weight.kg()} kg × ${it.reps}" })
        }
    }
    if (machineDialog) MachineDialog(exerciseId, editingMachine, vm, busy, onDismiss = { machineDialog = false }) { id -> machineId = id; machineDialog = false }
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
            Text("${set.weight.kg()} kg × ${set.reps}", Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
            IconButton(onClick = edit, enabled = enabled) { Icon(Icons.Outlined.Edit, "Edit set $index", Modifier.size(20.dp)) }
            IconButton(onClick = delete, enabled = enabled) { Icon(Icons.Outlined.DeleteOutline, "Delete set $index", Modifier.size(20.dp)) }
        }
    }
}

@Composable fun EditSetDialog(set: LoggedSet, state: GymState, vm: GymViewModel, busy: Boolean, dismiss: () -> Unit) {
    var weight by rememberSaveable(set.id) { mutableStateOf(set.weight.kg()) }
    var reps by rememberSaveable(set.id) { mutableStateOf(set.reps.toString()) }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(onDismissRequest = dismiss, title = { Text("Edit set") }, text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("${set.exerciseName}\n${set.machineName}")
            OutlinedTextField(weight, { weight = it }, label = { Text("Weight · kg") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true)
            OutlinedTextField(reps, { reps = it }, label = { Text("Reps") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true)
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        }
    }, confirmButton = { TextButton(enabled = !busy, onClick = {
        try { val (w, r) = SetValidation.parse(weight, reps); vm.run("Set updated.", done = dismiss) { vm.repository.saveSet(set.sessionId, set.exerciseId, set.exerciseName, set.slotId, state.machines.firstOrNull { it.id == set.machineId }, w, r, set) } }
        catch (e: Exception) { error = e.message }
    }) { Text("Save changes") } }, dismissButton = { TextButton(onClick = dismiss) { Text("Cancel") } })
}

@Composable fun DeleteSetDialog(set: LoggedSet, vm: GymViewModel, busy: Boolean, dismiss: () -> Unit) {
    AlertDialog(onDismissRequest = dismiss, title = { Text("Delete this set?") }, text = { Text("${set.exerciseName}: ${set.weight.kg()} kg × ${set.reps}") },
        confirmButton = { TextButton(enabled = !busy, onClick = { vm.deleteSet(set.id); dismiss() }) { Text("Delete set") } }, dismissButton = { TextButton(onClick = dismiss) { Text("Cancel") } })
}
