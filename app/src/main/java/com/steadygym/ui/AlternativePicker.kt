package com.steadygym.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.steadygym.GymViewModel
import com.steadygym.R
import com.steadygym.model.*

/**
 * Lets the person pick a library exercise to offer in place of [exercise], for when its machine is busy.
 * With a workout of that day running ([sessionId]) the alternative is added to that workout right away and, by
 * default, to the weekly routine too, so it is there next time. Without one it goes to the routine.
 * [onAdded] receives the id the new alternative has, so the exercise screen can open on it.
 */
@Composable fun AlternativePicker(exercise: Exercise, workout: Workout, state: GymState, vm: GymViewModel, busy: Boolean,
    sessionId: String?, onAdded: (String) -> Unit) {
    var chosenId by rememberSaveable { mutableStateOf<String?>(null) }
    var alsoInRoutine by rememberSaveable { mutableStateOf(true) }
    // Nothing from this day can be offered twice: not the exercises themselves, nor an alternative already added.
    val excluded = remember(workout, exercise) { workout.exercises.map { it.id }.toSet() + exercise.alternatives.map { it.id } }
    CatalogBrowser(state, vm, busy, picking = true, excludedIds = excluded) { chosenId = it.definition.id }
    state.catalogItems.firstOrNull { it.definition.id == chosenId }?.let { picked ->
        val entry = picked.exercise
        val alternative = PlanEditor.alternative(entry)
        AlertDialog(onDismissRequest = { if (!busy) chosenId = null },
            title = { Text(stringResource(R.string.alternatives_confirm_title, entry.name)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(stringResource(R.string.alternatives_confirm_text, exercise.name))
                    if (sessionId != null) Row(Modifier.fillMaxWidth().toggleable(alsoInRoutine, role = Role.Checkbox) { alsoInRoutine = it }, verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(alsoInRoutine, onCheckedChange = null)
                        Text(stringResource(R.string.alternatives_also_in_routine), Modifier.padding(start = 12.dp, top = 8.dp, bottom = 8.dp))
                    } else Text(stringResource(R.string.alternatives_saved_in_routine), style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                TextButton(enabled = !busy, onClick = {
                    vm.addAlternative(workout.day, exercise.id, alternative, toRoutine = sessionId == null || alsoInRoutine, sessionId = sessionId) {
                        onAdded(PlanParser.alternativeId(exercise.id, alternative))
                    }
                }) { Text(stringResource(R.string.alternatives_add)) }
            },
            dismissButton = { TextButton(enabled = !busy, onClick = { chosenId = null }) { Text(stringResource(R.string.action_cancel)) } })
    }
}
