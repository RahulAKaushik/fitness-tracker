package com.steadygym.ui

import android.content.Intent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import com.steadygym.GymViewModel
import com.steadygym.model.*

@Composable fun PersonalGuideCard(id: String, state: GymState, vm: GymViewModel, busy: Boolean) {
    val guide = state.guides.firstOrNull { it.exerciseId == id }
    var editing by rememberSaveable(id) { mutableStateOf(false) }
    val context = LocalContext.current
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SectionTitle("My setup checklist")
            if (guide?.cues.isNullOrBlank()) Text("Save your own cues and preferred demonstration. Machine-specific seat settings stay with your machine.", style = MaterialTheme.typography.bodySmall)
            guide?.cues?.lines()?.filter { it.isNotBlank() }?.forEachIndexed { index, line ->
                var checked by rememberSaveable(id, guide.cues, index) { mutableStateOf(false) }
                Row(Modifier.fillMaxWidth().toggleable(value = checked, role = Role.Checkbox, onValueChange = { checked = it }), verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked, onCheckedChange = null)
                    Text(line, Modifier.weight(1f))
                }
            }
            guide?.url?.takeIf { it.isNotBlank() }?.let { url ->
                Button(onClick = { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri())) }.onFailure { vm.message.value = "No app could open this link. Install a browser or YouTube." } }, modifier = Modifier.fillMaxWidth()) { Text("Open my video") }
            }
            TextButton(enabled = !busy, onClick = { editing = true }) { Text(if (guide == null) "Add my guide" else "Edit my guide") }
        }
    }
    if (editing) {
        var url by rememberSaveable(id) { mutableStateOf(guide?.url ?: "") }
        var cues by rememberSaveable(id) { mutableStateOf(guide?.cues ?: "") }
        var error by remember { mutableStateOf<String?>(null) }
        AlertDialog(onDismissRequest = { if (!busy) editing = false }, title = { Text("My technique guide") }, text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("These notes survive plan imports. Your plan's original instructions stay available below.")
                OutlinedTextField(url, { url = it }, label = { Text("HTTPS demonstration link") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(cues, { cues = it }, label = { Text("Checklist · one cue per line") }, minLines = 3, modifier = Modifier.fillMaxWidth())
                if (guide != null) TextButton(enabled = !busy, onClick = { vm.saveGuide(PersonalGuide(id, "", "")) { editing = false } }) { Text("Remove my guide") }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        }, confirmButton = { TextButton(enabled = !busy, onClick = {
            try { val g = PersonalGuide.parse(PersonalGuide(id, url, cues).json()); vm.saveGuide(g) { editing = false } }
            catch (e: Exception) { error = e.message }
        }) { Text("Save guide") } }, dismissButton = { TextButton(enabled = !busy, onClick = { editing = false }) { Text("Cancel") } })
    }
}
