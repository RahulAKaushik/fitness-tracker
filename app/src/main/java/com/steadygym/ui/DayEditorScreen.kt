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
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.style.TextOverflow
import com.steadygym.GymViewModel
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
    fun close() { if (picker != -2) picker = -2 else if (modified) discard = true else onClose() }
    BackHandler { if (!busy) close() }
    Scaffold(contentWindowInsets = WindowInsets(0, 0, 0, 0), topBar = { TopAppBar(windowInsets = WindowInsets(0, 0, 0, 0), title = { Text(if (picker != -2) "Choose exercise" else if (sessionId != null) "Edit this session" else "Edit ${source.dayLabel()}", maxLines = 1, overflow = TextOverflow.Ellipsis) }, navigationIcon = {
        IconButton(enabled = !busy, onClick = { close() }) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, if (sessionId != null) "Close session editor" else "Close day editor") }
    }, actions = {
        if (picker == -2) TextButton(enabled = !busy && rows.isNotEmpty(), onClick = {
            try {
                PlanEditor.save(base, source, target, JSONObject(draft))
                if (sessionId != null) vm.editSession(sessionId, base, draft, skipped.intersect(rows.map { it.getString("id") }.toSet())) { onSaved(source) }
                else vm.editDay(base, source, target, draft, false) { onSaved(target) }
            } catch (e: Exception) { error = e.message }
        }) { Text(if (sessionId != null) "Save session" else "Save day") }
    }) }) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            if (picker != -2) {
                val ids = rows.filterIndexed { i, _ -> i != picker }.map { it.getString("id") }.toSet()
                CatalogBrowser(state, vm, busy, picking = true, excludedIds = ids) { item ->
                    pending = PlanEditor.exercise(item.exercise).toString(); pendingIndex = picker; picker = -2
                }
            } else LazyColumn(Modifier.fillMaxSize().imePadding().testTag("dayEditorList"), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                item {
                    Text(if (sessionId != null) "For this visit only" else "Change your routine", style = MaterialTheme.typography.headlineSmall)
                    Text(if (sessionId != null) "Add, replace, reorder or skip exercises. Your weekly routine and saved sets stay unchanged." else "Saved workouts and machine history stay as they are. Changes apply to future sessions.", style = MaterialTheme.typography.bodyMedium)
                    if (state.active != null && sessionId == null) Text("Your current workout keeps its original plan. Finish it to use these edits.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                }
                item { OutlinedTextField(day.optString("label"), { value -> change { it.put("label", value) } }, label = { Text("Workout name") }, singleLine = true, modifier = Modifier.fillMaxWidth()) }
                item { TextButton(onClick = { showNotes = !showNotes }) { Text(if (showNotes) "Hide focus and cardio" else "Edit focus and cardio") } }
                if (showNotes) item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(day.optString("focus"), { value -> change { it.put("focus", value) } }, label = { Text("Workout focus (optional)") }, modifier = Modifier.fillMaxWidth())
                        val cardio = day.optJSONObject("cardio") ?: JSONObject()
                        listOf("type" to "Cardio activity", "minutes" to "Cardio minutes", "intensity" to "Cardio intensity").forEach { (field, label) ->
                            OutlinedTextField(cardio.optString(field), { value -> change { d -> val c = d.optJSONObject("cardio") ?: JSONObject(); c.put(field, value); d.put("cardio", c) } }, label = { Text(label) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
                if (sessionId == null) item {
                    SectionTitle("Workout day")
                    CatalogFilter(target, PlanParser.days) { target = it }
                    if (target != source) Text(if (destination == null) "Move to ${target.dayLabel()}. ${source.dayLabel()} becomes a rest day." else "Swap with ${destination.label}. That workout moves to ${source.dayLabel()}.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                }
                item {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("${rows.size} exercises", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                        TextButton(enabled = !busy && rows.size < 60, onClick = { picker = -1 }) { Icon(Icons.Outlined.Add, null); Text("Add exercise") }
                    }
                }
                if (rows.isEmpty()) item { InfoCard("Build this workout", "Add at least one exercise, then save the day.") }
                itemsIndexed(rows, key = { _, e -> e.getString("id") }) { index, e ->
                    val p = e.optJSONObject("prescription") ?: e.getJSONObject("week_2")
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (sessionId != null) FilterChip(selected = e.getString("id") in skipped, onClick = {
                                val id = e.getString("id"); skippedRaw = JSONArray((if (id in skipped) skipped - id else skipped + id).toList()).toString()
                            }, label = { Text(if (e.getString("id") in skipped) "Skipped · tap to include" else "Skip this exercise") })
                            Text("${index + 1}. ${e.getString("name")}", style = MaterialTheme.typography.titleMedium)
                            Text("${p.getInt("working_sets")} sets × ${p.getString("reps")} reps · ${p.getInt("rest_seconds")}s rest${if (p.optBoolean("per_arm")) " · per arm" else ""}", style = MaterialTheme.typography.bodySmall)
                            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                TextButton(enabled = !busy, onClick = { pending = e.toString(); pendingIndex = index }) { Text("Targets") }
                                TextButton(enabled = !busy, onClick = { picker = index }) { Text("Replace") }
                                IconButton(enabled = !busy && index > 0, onClick = { change { val list = rows.toMutableList(); java.util.Collections.swap(list, index, index - 1); it.put("exercises", JSONArray(list)) } }) { Icon(Icons.Outlined.ArrowUpward, "Move ${e.getString("name")} up", Modifier.size(18.dp)) }
                                IconButton(enabled = !busy && index < rows.lastIndex, onClick = { change { val list = rows.toMutableList(); java.util.Collections.swap(list, index, index + 1); it.put("exercises", JSONArray(list)) } }) { Icon(Icons.Outlined.ArrowDownward, "Move ${e.getString("name")} down", Modifier.size(18.dp)) }
                                IconButton(enabled = !busy, onClick = { change { it.put("exercises", JSONArray(rows.filterIndexed { i, _ -> i != index })) } }) { Icon(Icons.Outlined.DeleteOutline, "Remove ${e.getString("name")}", Modifier.size(18.dp)) }
                            }
                        }
                    }
                }
                error?.let { item { Text(it, color = MaterialTheme.colorScheme.error) } }
                item { Text(if (sessionId != null) "Changes stay in this draft until you tap Save session. Sets already logged remain in History, even if their exercise is removed." else "Changes stay in this draft until you tap Save day.", style = MaterialTheme.typography.bodySmall) }
                if (exists && sessionId == null) item { OutlinedButton(enabled = !busy, onClick = { confirmRest = true }, modifier = Modifier.fillMaxWidth()) { Text("Make ${source.dayLabel()} a rest day") } }
            }
        }
    }
    pending?.let { raw ->
        PrescriptionDialog(raw, onDismiss = { pending = null }) { updated ->
            val id = updated.getString("id")
            val others = rows.filterIndexed { i, _ -> i != pendingIndex }
            val related = state.catalogItems.firstOrNull { id in it.relatedIds }?.relatedIds ?: setOf(id)
            if (others.any { it.getString("id") in related }) error = "That exercise is already in this workout. Change its targets instead."
            else change { val list = rows.toMutableList(); if (pendingIndex >= 0) list[pendingIndex] = updated else list.add(updated); it.put("exercises", JSONArray(list)) }
            pending = null
        }
    }
    if (discard) AlertDialog(onDismissRequest = { discard = false }, title = { Text("Discard changes?") }, text = { Text("Your saved routine will stay unchanged. Any custom exercises you created remain in your catalogue.") },
        confirmButton = { TextButton(onClick = onClose) { Text("Discard changes") } }, dismissButton = { TextButton(onClick = { discard = false }) { Text("Keep editing") } })
    if (confirmRest) AlertDialog(onDismissRequest = { confirmRest = false }, title = { Text("Make this a rest day?") }, text = { Text("Remove ${source.dayLabel()}'s scheduled workout. Its saved workout history and machine records remain.") },
        confirmButton = { TextButton(enabled = !busy, onClick = {
            try { PlanEditor.save(base, source, source, null, rest = true); vm.editDay(base, source, source, null, true) { onSaved(source) }; confirmRest = false }
            catch (e: Exception) { error = e.message; confirmRest = false }
        }) { Text("Make rest day") } }, dismissButton = { TextButton(onClick = { confirmRest = false }) { Text("Cancel") } })
}

@Composable private fun PrescriptionDialog(raw: String, onDismiss: () -> Unit, onSave: (JSONObject) -> Unit) {
    val exercise = remember(raw) { JSONObject(raw) }
    val p = exercise.optJSONObject("prescription") ?: exercise.getJSONObject("week_2")
    var sets by rememberSaveable(raw) { mutableStateOf(p.getInt("working_sets").toString()) }
    var reps by rememberSaveable(raw) { mutableStateOf(p.getString("reps")) }
    var rest by rememberSaveable(raw) { mutableStateOf(p.getInt("rest_seconds").toString()) }
    var perArm by rememberSaveable(raw) { mutableStateOf(p.optBoolean("per_arm")) }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Set targets") }, text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(exercise.getString("name"))
            Text("Choose your targets for this day.", style = MaterialTheme.typography.bodySmall)
            OutlinedTextField(sets, { sets = it }, label = { Text("Working sets") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
            OutlinedTextField(reps, { reps = it }, label = { Text("Rep target") }, singleLine = true)
            OutlinedTextField(rest, { rest = it }, label = { Text("Rest seconds") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
            Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(perArm, modifier = Modifier.semantics { contentDescription = "Reps per arm" }, onCheckedChange = { perArm = it }); Text("Reps per arm") }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        }
    }, confirmButton = { TextButton(onClick = {
        try { val result = JSONObject(raw).put("prescription", PlanEditor.prescription(PlanEditor.targets(sets, reps, rest, perArm))); onSave(result) }
        catch (e: Exception) { error = e.message }
    }) { Text("Use these targets") } }, dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } })
}
