package com.steadygym.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import coil.compose.AsyncImage
import com.steadygym.GymViewModel
import com.steadygym.R
import com.steadygym.model.GymState
import com.steadygym.model.Machine
import com.steadygym.model.MachineRemoval
import com.steadygym.model.SetsOfRemovedMachine
import java.io.File

@OptIn(ExperimentalLayoutApi::class)
@Composable fun MachineDialog(exerciseId: String, existing: Machine?, vm: GymViewModel, busy: Boolean, onDismiss: () -> Unit, onSaved: (String) -> Unit) {
    val context = LocalContext.current
    val cameraUnavailable = stringResource(R.string.machine_camera_unavailable_choose_a_photo_from)
    var name by rememberSaveable { mutableStateOf(existing?.name ?: "") }
    var notes by rememberSaveable { mutableStateOf(existing?.notes ?: "") }
    var photo by rememberSaveable { mutableStateOf<String?>(null) }
    var cameraUri by rememberSaveable { mutableStateOf<String?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri -> if (uri != null) photo = uri.toString() }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { success -> if (success) photo = cameraUri }
    AlertDialog(onDismissRequest = { if (!busy) onDismiss() }, title = { Text(if (existing == null) stringResource(R.string.machine_add_a_machine) else stringResource(R.string.common_edit_machine)) }, text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.machine_give_this_setup_a_name_you))
            OutlinedTextField(name, { if (it.length <= 100) name = it }, label = { Text(stringResource(R.string.machine_machine_name)) }, placeholder = { Text(stringResource(R.string.machine_e_g_chest_press_by_the)) }, singleLine = true)
            OutlinedTextField(notes, { if (it.length <= 2000) notes = it }, label = { Text(stringResource(R.string.machine_setup_notes_optional)) }, placeholder = { Text(stringResource(R.string.machine_seat_4_neutral_handles)) }, minLines = 2)
            val image = photo?.toUri() ?: existing?.photo?.let { File(vm.repository.photoDir, it) }
            if (image != null) AsyncImage(image, stringResource(R.string.machine_machine_photo_preview), Modifier.fillMaxWidth().height(160.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(enabled = !busy, onClick = { picker.launch("image/*") }) { Text(stringResource(R.string.machine_choose_photo)) }
                OutlinedButton(enabled = !busy, onClick = {
                    try {
                        val file = File.createTempFile("capture-", ".jpg", File(context.cacheDir, "camera").apply { mkdirs() })
                        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
                        cameraUri = uri.toString(); camera.launch(uri)
                    } catch (_: Exception) { vm.message.value = cameraUnavailable }
                }) { Text(stringResource(R.string.machine_camera)) }
            }
            Text(stringResource(R.string.machine_photos_are_copied_into_the_app), style = MaterialTheme.typography.bodySmall)
        }
    }, confirmButton = { TextButton(enabled = !busy && name.isNotBlank(), onClick = { vm.saveMachine(exerciseId, name, notes, photo?.toUri(), existing, onSaved) }) { Text(stringResource(R.string.machine_save_machine)) } },
        dismissButton = { TextButton(enabled = !busy, onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } })
}

private const val MOVE_PREFIX = "machine:"
private const val KEEP_AS_FREE = "free"
private const val DELETE_SETS = "delete"

/**
 * Asks before removing [machine]. A machine nobody logged on is simply removed. Otherwise the person chooses where its
 * sets go: another machine of the same exercise (the likeliest one is pre-selected), free weights, or nowhere because
 * they are deleted, which needs a second confirmation. [onRemoved] gets the machine to select afterwards (null = free weights).
 */
@Composable fun RemoveMachineDialog(machine: Machine, state: GymState, vm: GymViewModel, busy: Boolean, onDismiss: () -> Unit, onRemoved: (String?) -> Unit) {
    val sets = state.sets.filter { it.machineId == machine.id }
    val workouts = sets.map { it.sessionId }.distinct().size
    val others = state.machines.filter { it.exerciseId == machine.exerciseId && it.id != machine.id }
    val suggested = remember(machine.id) { MachineRemoval.suggestedTarget(machine, state.machines, state.sets) }
    var choice by rememberSaveable(machine.id) { mutableStateOf(suggested?.let { MOVE_PREFIX + it } ?: KEEP_AS_FREE) }
    var confirmDelete by rememberSaveable(machine.id) { mutableStateOf(false) }
    val setWord = if (sets.size == 1) stringResource(R.string.machine_word_set) else stringResource(R.string.machine_word_sets)
    fun remove() {
        val then = when {
            choice == DELETE_SETS -> SetsOfRemovedMachine.Delete
            choice == KEEP_AS_FREE -> SetsOfRemovedMachine.FreeWeights
            else -> SetsOfRemovedMachine.MoveToMachine(choice.removePrefix(MOVE_PREFIX))
        }
        val selectAfter = choice.takeIf { it.startsWith(MOVE_PREFIX) }?.removePrefix(MOVE_PREFIX)
        vm.removeMachine(machine.id, if (sets.isEmpty()) null else then) { onRemoved(if (sets.isEmpty()) null else selectAfter) }
    }
    if (confirmDelete) {
        AlertDialog(onDismissRequest = { if (!busy) confirmDelete = false },
            title = { Text(stringResource(R.string.machine_delete_title, sets.size.toString(), setWord)) },
            text = { Text(stringResource(R.string.machine_delete_warning)) },
            confirmButton = { TextButton(enabled = !busy, onClick = { remove() }) { Text(stringResource(R.string.machine_delete_confirm), color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(enabled = !busy, onClick = { confirmDelete = false }) { Text(stringResource(R.string.machine_keep_them)) } })
        return
    }
    AlertDialog(onDismissRequest = { if (!busy) onDismiss() }, title = { Text(stringResource(R.string.machine_remove_title, machine.name)) }, text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (sets.isEmpty()) Text(stringResource(R.string.machine_remove_unused))
            else {
                Text(stringResource(R.string.machine_remove_used, sets.size.toString(), setWord, workouts.toString(), if (workouts == 1) stringResource(R.string.history_workout) else stringResource(R.string.history_workouts)))
                others.forEach { other ->
                    val key = MOVE_PREFIX + other.id
                    ChoiceRow(choice == key, { choice = key }, stringResource(if (other.id == suggested) R.string.machine_move_to_suggested else R.string.machine_move_to, other.name))
                }
                ChoiceRow(choice == KEEP_AS_FREE, { choice = KEEP_AS_FREE }, stringResource(R.string.machine_move_to_free))
                ChoiceRow(choice == DELETE_SETS, { choice = DELETE_SETS }, stringResource(R.string.machine_delete_the_sets), MaterialTheme.colorScheme.error)
            }
        }
    }, confirmButton = {
        val deleting = sets.isNotEmpty() && choice == DELETE_SETS
        TextButton(enabled = !busy, onClick = { if (deleting) confirmDelete = true else remove() }) {
            Text(if (deleting) stringResource(R.string.machine_delete_confirm) else stringResource(R.string.machine_remove_confirm), color = if (deleting) MaterialTheme.colorScheme.error else androidx.compose.ui.graphics.Color.Unspecified)
        }
    }, dismissButton = { TextButton(enabled = !busy, onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } })
}

@Composable private fun ChoiceRow(selected: Boolean, onSelect: () -> Unit, text: String, color: androidx.compose.ui.graphics.Color = androidx.compose.ui.graphics.Color.Unspecified) {
    Row(Modifier.fillMaxWidth().selectable(selected, onClick = onSelect, role = Role.RadioButton), verticalAlignment = Alignment.CenterVertically) {
        RadioButton(selected, onClick = null)
        Text(text, Modifier.padding(start = 12.dp, top = 10.dp, bottom = 10.dp), color = color)
    }
}
