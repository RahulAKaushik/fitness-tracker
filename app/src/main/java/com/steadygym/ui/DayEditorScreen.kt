package com.steadygym.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.style.TextOverflow
import com.steadygym.GymViewModel
import com.steadygym.R
import com.steadygym.model.*
import org.json.JSONArray
import org.json.JSONObject

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable fun DayEditorScreen(source: String, state: GymState, vm: GymViewModel, busy: Boolean, seed: String?,
    onClose: () -> Unit, onSaved: (String) -> Unit, sessionId: String? = null) {
    val session = state.sessions.firstOrNull { it.id == sessionId }
    val base by rememberSaveable { mutableStateOf(session?.currentPlanJson ?: state.plan.raw) }
    val initialSkipped by rememberSaveable { mutableStateOf(JSONArray(session?.skipped?.toList() ?: emptyList<String>()).toString()) }
    var skippedRaw by rememberSaveable { mutableStateOf(initialSkipped) }
    val skipped = remember(skippedRaw) { val j = JSONArray(skippedRaw); (0 until j.length()).map { j.getString(it) }.toSet() }
    val original = remember(base, source) { PlanEditor.day(base, source).toString() }
    var draft by rememberSaveable { mutableStateOf(original) }
    var target by rememberSaveable { mutableStateOf(source) }
    var picker by rememberSaveable { mutableIntStateOf(-2) } // -2 closed, -1 add, >=0 replace
    var altFor by rememberSaveable { mutableIntStateOf(-1) } // the exercise a new alternative is being chosen for, or -1
    var pending by rememberSaveable { mutableStateOf(seed) }
    var pendingIndex by rememberSaveable { mutableIntStateOf(-1) }
    var discard by rememberSaveable { mutableStateOf(false) }
    var confirmRest by rememberSaveable { mutableStateOf(false) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    var showNotes by rememberSaveable { mutableStateOf(false) }
    val day = remember(draft) { JSONObject(draft) }
    val rows = remember(draft) { day.getJSONArray("exercises").objects() }
    val exists = remember(base) { PlanParser.parse(base).workouts.any { it.day == source } }
    val destination = state.plan.workouts.firstOrNull { it.day == target && target != source }
    val modified = draft != original || target != source || skippedRaw != initialSkipped
    fun change(block: (JSONObject) -> Unit) { val next = JSONObject(draft); block(next); draft = next.toString(); error = null }
    fun close() { if (picker != -2) picker = -2 else if (altFor >= 0) altFor = -1 else if (modified) discard = true else onClose() }
    BackHandler { if (!busy) close() }
    Scaffold(contentWindowInsets = WindowInsets(0, 0, 0, 0), topBar = { TopAppBar(windowInsets = WindowInsets(0, 0, 0, 0), title = { Text(if (picker != -2) stringResource(R.string.editor_choose_exercise) else if (altFor >= 0) stringResource(R.string.editor_choose_alternative) else if (sessionId != null) stringResource(R.string.editor_edit_this_session) else stringResource(R.string.editor_title_edit_day, source.dayLabel()), maxLines = 1, overflow = TextOverflow.Ellipsis) }, navigationIcon = {
        IconButton(enabled = !busy, onClick = { close() }) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, if (sessionId != null) stringResource(R.string.editor_close_session_editor) else stringResource(R.string.editor_close_day_editor)) }
    }, actions = {
        if (picker == -2) TextButton(enabled = !busy && rows.isNotEmpty(), onClick = {
            try {
                PlanEditor.save(base, source, target, JSONObject(draft))
                if (sessionId != null) vm.editSession(sessionId, base, draft, skipped.intersect(rows.map { it.getString("id") }.toSet())) { onSaved(source) }
                else vm.editDay(base, source, target, draft, false) { onSaved(target) }
            } catch (e: Exception) { error = e.message }
        }) { Text(if (sessionId != null) stringResource(R.string.editor_save_session) else stringResource(R.string.editor_save_day)) }
    }) }) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            if (picker != -2) {
                val ids = rows.filterIndexed { i, _ -> i != picker }.map { it.getString("id") }.toSet()
                CatalogBrowser(state, vm, busy, picking = true, excludedIds = ids) { item ->
                    pending = PlanEditor.exercise(item.exercise).toString(); pendingIndex = picker; picker = -2
                }
            } else if (altFor >= 0) {
                val row = rows.getOrNull(altFor)
                // Nothing already in this workout can be offered, nor an alternative the exercise already has.
                val own = row?.let { r -> r.optJSONArray("alternatives").objects().map { PlanParser.alternativeId(r.getString("id"), it) } }.orEmpty()
                val taken = rows.map { it.getString("id") }.toSet() + own
                CatalogBrowser(state, vm, busy, picking = true, excludedIds = taken) { item ->
                    val target = altFor
                    altFor = -1
                    try { change { d -> val list = rows.toMutableList(); list[target] = PlanEditor.addAlternative(rows[target], PlanEditor.alternative(item.exercise)); d.put("exercises", JSONArray(list)) } }
                    catch (e: Exception) { error = e.message }
                }
            } else LazyColumn(Modifier.fillMaxSize().imePadding().testTag("dayEditorList"), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                item {
                    Text(if (sessionId != null) stringResource(R.string.editor_for_this_visit_only) else stringResource(R.string.editor_change_your_routine), style = MaterialTheme.typography.headlineSmall)
                    Text(if (sessionId != null) stringResource(R.string.editor_add_replace_reorder_or_skip_exercises) else stringResource(R.string.editor_saved_workouts_and_machine_history_stay), style = MaterialTheme.typography.bodyMedium)
                    if (state.active != null && sessionId == null) Text(stringResource(R.string.editor_your_current_workout_keeps_its_original), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                }
                item { OutlinedTextField(day.optString("label"), { value -> change { it.put("label", value) } }, label = { Text(stringResource(R.string.editor_workout_name)) }, singleLine = true, modifier = Modifier.fillMaxWidth()) }
                item { TextButton(onClick = { showNotes = !showNotes }) { Text(if (showNotes) stringResource(R.string.editor_hide_focus_and_cardio) else stringResource(R.string.editor_edit_focus_and_cardio)) } }
                if (showNotes) item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(day.optString("focus"), { value -> change { it.put("focus", value) } }, label = { Text(stringResource(R.string.editor_workout_focus_optional)) }, modifier = Modifier.fillMaxWidth())
                        val cardio = day.optJSONObject("cardio") ?: JSONObject()
                        listOf("type" to stringResource(R.string.editor_cardio_activity), "minutes" to stringResource(R.string.editor_cardio_minutes), "intensity" to stringResource(R.string.editor_cardio_intensity)).forEach { (field, label) ->
                            OutlinedTextField(cardio.optString(field), { value -> change { d -> val c = d.optJSONObject("cardio") ?: JSONObject(); c.put(field, value); d.put("cardio", c) } }, label = { Text(label) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
                if (sessionId == null) item {
                    SectionTitle(stringResource(R.string.editor_workout_day))
                    CatalogFilter(target, PlanParser.days) { target = it }
                    if (target != source) Text(if (destination == null) stringResource(R.string.editor_move_to_becomes_a_rest_day, target.dayLabel(), source.dayLabel()) else stringResource(R.string.editor_swap_with_that_workout_moves_to, destination.label, source.dayLabel()), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                }
                item {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.editor_exercise_count, rows.size), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                        TextButton(enabled = !busy && rows.size < 60, onClick = { picker = -1 }) { Icon(Icons.Outlined.Add, null); Text(stringResource(R.string.editor_add_exercise)) }
                    }
                }
                if (rows.isEmpty()) item { InfoCard(stringResource(R.string.editor_build_this_workout), stringResource(R.string.editor_add_at_least_one_exercise_then)) }
                itemsIndexed(rows, key = { _, e -> e.getString("id") }) { index, e ->
                    val p = e.optJSONObject("prescription") ?: e.getJSONObject("week_2")
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (sessionId != null) FilterChip(selected = e.getString("id") in skipped, onClick = {
                                val id = e.getString("id"); skippedRaw = JSONArray((if (id in skipped) skipped - id else skipped + id).toList()).toString()
                            }, label = { Text(if (e.getString("id") in skipped) stringResource(R.string.editor_skipped_tap_to_include) else stringResource(R.string.editor_skip_this_exercise)) })
                            Text("${index + 1}. ${e.getString("name")}", style = MaterialTheme.typography.titleMedium)
                            Text(stringResource(R.string.editor_exercise_summary, p.getInt("working_sets"), p.getString("reps"), p.getInt("rest_seconds"), if (p.optBoolean("per_arm")) stringResource(R.string.editor_per_arm_suffix) else ""), style = MaterialTheme.typography.bodySmall)
                            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                TextButton(enabled = !busy, onClick = { pending = e.toString(); pendingIndex = index }) { Text(stringResource(R.string.editor_targets)) }
                                TextButton(enabled = !busy, onClick = { picker = index }) { Text(stringResource(R.string.editor_replace)) }
                                IconButton(enabled = !busy && index > 0, onClick = { change { val list = rows.toMutableList(); java.util.Collections.swap(list, index, index - 1); it.put("exercises", JSONArray(list)) } }) { Icon(Icons.Outlined.ArrowUpward, stringResource(R.string.editor_move_up, e.getString("name")), Modifier.size(18.dp)) }
                                IconButton(enabled = !busy && index < rows.lastIndex, onClick = { change { val list = rows.toMutableList(); java.util.Collections.swap(list, index, index + 1); it.put("exercises", JSONArray(list)) } }) { Icon(Icons.Outlined.ArrowDownward, stringResource(R.string.editor_move_down, e.getString("name")), Modifier.size(18.dp)) }
                                IconButton(enabled = !busy, onClick = { change { it.put("exercises", JSONArray(rows.filterIndexed { i, _ -> i != index })) } }) { Icon(Icons.Outlined.DeleteOutline, stringResource(R.string.editor_remove, e.getString("name")), Modifier.size(18.dp)) }
                            }
                            val alternatives = e.optJSONArray("alternatives").objects()
                            if (alternatives.isNotEmpty()) Text(stringResource(R.string.editor_alternatives_count, alternatives.size.toString()), style = MaterialTheme.typography.labelLarge)
                            alternatives.forEachIndexed { altIndex, a ->
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Text(a.optString("name"), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                                    IconButton(enabled = !busy, onClick = { change { val list = rows.toMutableList(); list[index] = PlanEditor.removeAlternativeAt(rows[index], altIndex); it.put("exercises", JSONArray(list)) } }) {
                                        Icon(Icons.Outlined.Close, stringResource(R.string.editor_remove_alternative, a.optString("name")), Modifier.size(18.dp))
                                    }
                                }
                            }
                            TextButton(enabled = !busy, onClick = { altFor = index }) { Icon(Icons.Outlined.Add, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.editor_add_alternative)) }
                        }
                    }
                }
                error?.let { item { Text(it, color = MaterialTheme.colorScheme.error) } }
                item { Text(if (sessionId != null) stringResource(R.string.editor_draft_note_session) else stringResource(R.string.editor_draft_note_day), style = MaterialTheme.typography.bodySmall) }
                if (exists && sessionId == null) item { OutlinedButton(enabled = !busy, onClick = { confirmRest = true }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.editor_make_a_rest_day, source.dayLabel())) } }
            }
        }
    }
    val alreadyInWorkout = stringResource(R.string.editor_that_exercise_is_already_in_this)
    pending?.let { raw ->
        PrescriptionDialog(raw, onDismiss = { pending = null }) { updated ->
            val id = updated.getString("id")
            val others = rows.filterIndexed { i, _ -> i != pendingIndex }
            val related = state.catalogItems.firstOrNull { id in it.relatedIds }?.relatedIds ?: setOf(id)
            if (others.any { it.getString("id") in related }) error = alreadyInWorkout
            else change { val list = rows.toMutableList(); if (pendingIndex >= 0) list[pendingIndex] = updated else list.add(updated); it.put("exercises", JSONArray(list)) }
            pending = null
        }
    }
    if (discard) AlertDialog(onDismissRequest = { discard = false }, title = { Text(stringResource(R.string.editor_discard_changes_title)) }, text = { Text(stringResource(R.string.editor_your_saved_routine_will_stay_unchanged)) },
        confirmButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.editor_discard_changes_button)) } }, dismissButton = { TextButton(onClick = { discard = false }) { Text(stringResource(R.string.editor_keep_editing)) } })
    if (confirmRest) AlertDialog(onDismissRequest = { confirmRest = false }, title = { Text(stringResource(R.string.editor_make_this_a_rest_day)) }, text = { Text(stringResource(R.string.editor_remove_s_scheduled_workout_its_saved, source.dayLabel())) },
        confirmButton = { TextButton(enabled = !busy, onClick = {
            try { PlanEditor.save(base, source, source, null, rest = true); vm.editDay(base, source, source, null, true) { onSaved(source) }; confirmRest = false }
            catch (e: Exception) { error = e.message; confirmRest = false }
        }) { Text(stringResource(R.string.editor_make_rest_day)) } }, dismissButton = { TextButton(onClick = { confirmRest = false }) { Text(stringResource(R.string.action_cancel)) } })
}

@Composable private fun PrescriptionDialog(raw: String, onDismiss: () -> Unit, onSave: (JSONObject) -> Unit) {
    val exercise = remember(raw) { JSONObject(raw) }
    val p = exercise.optJSONObject("prescription") ?: exercise.getJSONObject("week_2")
    var sets by rememberSaveable(raw) { mutableStateOf(p.getInt("working_sets").toString()) }
    var reps by rememberSaveable(raw) { mutableStateOf(p.getString("reps")) }
    var rest by rememberSaveable(raw) { mutableStateOf(p.getInt("rest_seconds").toString()) }
    var perArm by rememberSaveable(raw) { mutableStateOf(p.optBoolean("per_arm")) }
    var error by remember { mutableStateOf<String?>(null) }
    val repsPerArmLabel = stringResource(R.string.editor_reps_per_arm)
    AlertDialog(onDismissRequest = onDismiss, title = { Text(stringResource(R.string.editor_set_targets)) }, text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(exercise.getString("name"))
            Text(stringResource(R.string.editor_choose_your_targets_for_this_day), style = MaterialTheme.typography.bodySmall)
            OutlinedTextField(sets, { sets = it }, label = { Text(stringResource(R.string.editor_working_sets)) }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
            OutlinedTextField(reps, { reps = it }, label = { Text(stringResource(R.string.editor_rep_target)) }, singleLine = true)
            OutlinedTextField(rest, { rest = it }, label = { Text(stringResource(R.string.editor_rest_seconds)) }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
            Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(perArm, modifier = Modifier.semantics { contentDescription = repsPerArmLabel }, onCheckedChange = { perArm = it }); Text(repsPerArmLabel) }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        }
    }, confirmButton = { TextButton(onClick = {
        try { val result = JSONObject(raw).put("prescription", PlanEditor.prescription(PlanEditor.targets(sets, reps, rest, perArm))); onSave(result) }
        catch (e: Exception) { error = e.message }
    }) { Text(stringResource(R.string.editor_use_these_targets)) } }, dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } })
}
