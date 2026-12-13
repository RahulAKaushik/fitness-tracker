package com.steadygym.ui

import android.Manifest
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.steadygym.GymViewModel
import com.steadygym.model.*

@Composable fun TrainingSettings(state: GymState, vm: GymViewModel, busy: Boolean) {
    val p = state.preferences
    val context = LocalContext.current
    var exact by remember { mutableStateOf(vm.timer.exactAllowed()) }
    var notifications by remember { mutableStateOf(vm.timer.notificationsAllowed()) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { exact = vm.timer.exactAllowed(); notifications = vm.timer.notificationsAllowed(); vm.timer.reschedule() }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { notifications = vm.timer.notificationsAllowed() }
    fun open(intent: Intent) { runCatching { context.startActivity(intent) }.onFailure { vm.message.value = "Open this app's notification and alarm settings in Android Settings." } }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionTitle("Training controls")
        StepSettings(p, vm, busy)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Rest completion alerts", Modifier.weight(1f))
            Switch(p.restAlerts, modifier = Modifier.semantics { contentDescription = "Rest completion alerts" }, enabled = !busy, onCheckedChange = { enabled ->
                vm.updatePreferences { it.copy(restAlerts = enabled) }
                if (enabled && Build.VERSION.SDK_INT >= 33 && !notifications) permission.launch(Manifest.permission.POST_NOTIFICATIONS)
            })
        }
        Text("The countdown always works in the app. Alerts can notify and vibrate while you watch a video or lock the screen.", style = MaterialTheme.typography.bodySmall)
        if (p.restAlerts) {
            if (!notifications) {
                Text("Notifications are disabled. Enable them for background alerts.", style = MaterialTheme.typography.bodySmall)
                TextButton(onClick = { open(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)) }) { Text("Notification settings") }
            }
            if (!exact && Build.VERSION.SDK_INT >= 31) {
                Text("Android may delay alerts unless precise alarms are allowed. The visible countdown still ends on time.", style = MaterialTheme.typography.bodySmall)
                TextButton(onClick = { open(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, "package:${context.packageName}".toUri())) }) { Text("Allow precise rest alerts") }
            } else Text("Precise alarms are allowed. Sound and vibration follow your Android notification settings.", style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable fun StepSettings(p: AppPreferences, vm: GymViewModel, busy: Boolean) {
    var editing by rememberSaveable { mutableStateOf(false) }
    TextButton(enabled = !busy, onClick = { editing = true }) { Text("Set-entry steps · ${p.kgStep.kg()} kg / ${p.repsStep} reps") }
    if (editing) {
        var kg by rememberSaveable { mutableStateOf(p.kgStep.kg()) }
        var reps by rememberSaveable { mutableStateOf(p.repsStep.toString()) }
        var error by remember { mutableStateOf<String?>(null) }
        AlertDialog(onDismissRequest = { editing = false }, title = { Text("Set-entry increments") }, text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(kg, { kg = it }, label = { Text("Kg step · 0.1–100") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true)
                OutlinedTextField(reps, { reps = it }, label = { Text("Rep step · 1–100") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true)
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        }, confirmButton = { TextButton(enabled = !busy, onClick = {
            try { val updated = AppPreferences.parse(p.copy(kgStep = kg.replace(',', '.').toDouble(), repsStep = reps.toInt()).json()); vm.updatePreferences { it.copy(kgStep = updated.kgStep, repsStep = updated.repsStep) }; editing = false }
            catch (_: Exception) { error = "Use a kg step from 0.1 to 100 and whole-number reps from 1 to 100." }
        }) { Text("Save steps") } }, dismissButton = { TextButton(onClick = { editing = false }) { Text("Cancel") } })
    }
}
