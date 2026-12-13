package com.steadygym.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import coil.compose.AsyncImage
import com.steadygym.GymViewModel
import com.steadygym.R
import com.steadygym.model.Machine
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
