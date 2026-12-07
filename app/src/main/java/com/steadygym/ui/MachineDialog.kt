package com.steadygym.ui

import android.net.Uri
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
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import coil.compose.AsyncImage
import com.steadygym.GymViewModel
import com.steadygym.model.Machine
import java.io.File

@OptIn(ExperimentalLayoutApi::class)
@Composable fun MachineDialog(exerciseId: String, existing: Machine?, vm: GymViewModel, busy: Boolean, onDismiss: () -> Unit, onSaved: (String) -> Unit) {
    val context = LocalContext.current
    var name by rememberSaveable { mutableStateOf(existing?.name ?: "") }
    var notes by rememberSaveable { mutableStateOf(existing?.notes ?: "") }
    var photo by rememberSaveable { mutableStateOf<String?>(null) }
    var cameraUri by rememberSaveable { mutableStateOf<String?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri -> if (uri != null) photo = uri.toString() }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { success -> if (success) photo = cameraUri }
    AlertDialog(onDismissRequest = { if (!busy) onDismiss() }, title = { Text(if (existing == null) "Add a machine" else "Edit machine") }, text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Give this setup a name you’ll recognize. Its weights and reps are tracked separately.")
            OutlinedTextField(name, { if (it.length <= 100) name = it }, label = { Text("Machine name") }, placeholder = { Text("e.g. Chest press by the window") }, singleLine = true)
            OutlinedTextField(notes, { if (it.length <= 2000) notes = it }, label = { Text("Setup notes (optional)") }, placeholder = { Text("Seat 4 · neutral handles") }, minLines = 2)
            val image = photo?.let { Uri.parse(it) } ?: existing?.photo?.let { File(vm.repository.photoDir, it) }
            if (image != null) AsyncImage(image, "Machine photo preview", Modifier.fillMaxWidth().height(160.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(enabled = !busy, onClick = { picker.launch("image/*") }) { Text("Choose photo") }
                OutlinedButton(enabled = !busy, onClick = {
                    try {
                        val file = File.createTempFile("capture-", ".jpg", File(context.cacheDir, "camera").apply { mkdirs() })
                        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
                        cameraUri = uri.toString(); camera.launch(uri)
                    } catch (_: Exception) { vm.message.value = "Camera unavailable. Choose a photo from your gallery." }
                }) { Text("Camera") }
            }
            Text("Photos are copied into the app and stored on this phone.", style = MaterialTheme.typography.bodySmall)
        }
    }, confirmButton = { TextButton(enabled = !busy && name.isNotBlank(), onClick = { vm.saveMachine(exerciseId, name, notes, photo?.let { Uri.parse(it) }, existing, onSaved) }) { Text("Save machine") } },
        dismissButton = { TextButton(enabled = !busy, onClick = onDismiss) { Text("Cancel") } })
}
