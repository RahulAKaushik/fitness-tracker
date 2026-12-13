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
import androidx.compose.ui.res.stringResource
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
import com.steadygym.R
import com.steadygym.model.*

@Composable fun TrainingSettings(state: GymState, vm: GymViewModel, busy: Boolean) {
    val p = state.preferences
    val context = LocalContext.current
    var exact by remember { mutableStateOf(vm.timer.exactAllowed()) }
    var notifications by remember { mutableStateOf(vm.timer.notificationsAllowed()) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { exact = vm.timer.exactAllowed(); notifications = vm.timer.notificationsAllowed(); vm.timer.reschedule() }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { notifications = vm.timer.notificationsAllowed() }
    val settingsHint = stringResource(R.string.training_open_this_app_s_notification_and)
    val restAlertsLabel = stringResource(R.string.training_rest_completion_alerts)
    fun open(intent: Intent) { runCatching { context.startActivity(intent) }.onFailure { vm.message.value = settingsHint } }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionTitle(stringResource(R.string.training_training_controls))
        StepSettings(p, vm, busy)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.training_rest_completion_alerts), Modifier.weight(1f))
            Switch(p.restAlerts, modifier = Modifier.semantics { contentDescription = restAlertsLabel }, enabled = !busy, onCheckedChange = { enabled ->
                vm.updatePreferences { it.copy(restAlerts = enabled) }
                if (enabled && Build.VERSION.SDK_INT >= 33 && !notifications) permission.launch(Manifest.permission.POST_NOTIFICATIONS)
            })
        }
        Text(stringResource(R.string.training_the_countdown_always_works_in_the), style = MaterialTheme.typography.bodySmall)
        if (p.restAlerts) {
            if (!notifications) {
                Text(stringResource(R.string.training_notifications_are_disabled_enable_them_for), style = MaterialTheme.typography.bodySmall)
                TextButton(onClick = { open(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)) }) { Text(stringResource(R.string.training_notification_settings)) }
            }
            if (!exact && Build.VERSION.SDK_INT >= 31) {
                Text(stringResource(R.string.training_android_may_delay_alerts_unless_precise), style = MaterialTheme.typography.bodySmall)
                TextButton(onClick = { open(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, "package:${context.packageName}".toUri())) }) { Text(stringResource(R.string.training_allow_precise_rest_alerts)) }
            } else Text(stringResource(R.string.training_precise_alarms_are_allowed_sound_and), style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable fun StepSettings(p: AppPreferences, vm: GymViewModel, busy: Boolean) {
    var editing by rememberSaveable { mutableStateOf(false) }
    TextButton(enabled = !busy, onClick = { editing = true }) { Text(stringResource(R.string.training_set_entry_steps_kg_reps, p.kgStep.kg(), p.repsStep)) }
    if (editing) {
        var kg by rememberSaveable { mutableStateOf(p.kgStep.kg()) }
        var reps by rememberSaveable { mutableStateOf(p.repsStep.toString()) }
        var error by remember { mutableStateOf<String?>(null) }
        val invalidSteps = stringResource(R.string.training_use_a_kg_step_from_0)
        AlertDialog(onDismissRequest = { editing = false }, title = { Text(stringResource(R.string.training_set_entry_increments)) }, text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(kg, { kg = it }, label = { Text(stringResource(R.string.training_kg_step_0_1_100)) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true)
                OutlinedTextField(reps, { reps = it }, label = { Text(stringResource(R.string.training_rep_step_1_100)) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true)
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        }, confirmButton = { TextButton(enabled = !busy, onClick = {
            try { val updated = AppPreferences.parse(p.copy(kgStep = kg.replace(',', '.').toDouble(), repsStep = reps.toInt()).json()); vm.updatePreferences { it.copy(kgStep = updated.kgStep, repsStep = updated.repsStep) }; editing = false }
            catch (_: Exception) { error = invalidSteps }
        }) { Text(stringResource(R.string.training_save_steps)) } }, dismissButton = { TextButton(onClick = { editing = false }) { Text(stringResource(R.string.action_cancel)) } })
    }
}
