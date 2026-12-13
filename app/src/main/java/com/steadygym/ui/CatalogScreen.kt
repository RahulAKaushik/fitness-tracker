package com.steadygym.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import com.steadygym.GymViewModel
import com.steadygym.R
import com.steadygym.model.*

@Composable fun CatalogBrowser(state: GymState, vm: GymViewModel, busy: Boolean, picking: Boolean = false,
    excludedIds: Set<String> = emptySet(), onSelect: (CatalogItem) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    var scope by rememberSaveable { mutableStateOf("My exercises") }
    var equipment by rememberSaveable { mutableStateOf("All equipment") }
    var muscle by rememberSaveable { mutableStateOf("All muscles") }
    var creating by rememberSaveable { mutableStateOf(false) }
    val rows = remember(state.catalogItems, query, scope, equipment, muscle) { ExerciseCatalog.search(state.catalogItems, query, scope, equipment, muscle) }
    Column(Modifier.fillMaxSize().imePadding().padding(horizontal = 20.dp)) {
        Spacer(Modifier.height(16.dp))
        PageTitle(if (picking) stringResource(R.string.catalog_choose_a_movement) else stringResource(R.string.catalog_your_exercise_library), if (picking) stringResource(R.string.catalog_find_an_exercise) else stringResource(R.string.catalog_familiar_first))
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(query, { query = it }, label = { Text(stringResource(R.string.catalog_search_name_or_alias)) }, trailingIcon = { if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Outlined.Close, stringResource(R.string.catalog_clear_search)) } }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("My exercises", "All exercises", "Scheduled", "Previously done").forEach { label -> FilterChip(scope == label, onClick = { scope = label }, label = { Text(scopeLabel(label)) }) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CatalogFilter(equipment, listOf("All equipment") + state.catalogItems.map { it.definition.equipment }.distinct().sorted(), Modifier.weight(1f), label = { filterLabel(it) }) { equipment = it }
            CatalogFilter(muscle, listOf("All muscles") + state.catalogItems.flatMap { it.definition.muscles }.distinct().sorted(), Modifier.weight(1f), label = { filterLabel(it) }) { muscle = it }
        }
        Text("${rows.size} ${if (rows.size == 1) stringResource(R.string.catalog_result) else stringResource(R.string.catalog_results)} · ${if (scope == "My exercises") stringResource(R.string.catalog_scheduled_previously_done_or_custom) else stringResource(R.string.catalog_aliases_included_in_search)}", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(vertical = 8.dp))
        LazyColumn(Modifier.weight(1f).testTag("catalogList"), verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(bottom = 20.dp)) {
            items(rows, key = { it.definition.id }) { item ->
                val added = item.relatedIds.any { it in excludedIds }
                Card(onClick = { onSelect(item) }, enabled = !busy && (!picking || !added), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text(item.definition.name, fontWeight = FontWeight.SemiBold)
                        Text((listOf(item.definition.equipment) + item.definition.muscles).joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        val labels = buildList {
                            if (added && picking) add(stringResource(R.string.catalog_already_in_this_day))
                            if (item.scheduledDays.isNotEmpty()) add(stringResource(R.string.catalog_scheduled, item.scheduledDays.joinToString { it.take(3).dayLabel() }))
                            if (item.performed) add(stringResource(R.string.catalog_previously_done))
                            if (item.custom) add(stringResource(R.string.catalog_custom))
                        }
                        if (labels.isNotEmpty()) Text(labels.joinToString(" · "), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelSmall)
                        if (item.exercise.name != item.definition.name) Text(stringResource(R.string.catalog_your_saved_name, item.exercise.name), style = MaterialTheme.typography.bodySmall)
                        val alias = (item.definition.aliases + item.records.map { it.name }).distinctBy(::normalizeExerciseName).filter { normalizeExerciseName(it) != normalizeExerciseName(item.definition.name) }.take(3)
                        if (alias.isNotEmpty()) Text(stringResource(R.string.catalog_also_called, alias.joinToString()), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            if (rows.isEmpty()) item {
                InfoCard(stringResource(R.string.catalog_no_matches_in_this_view), stringResource(R.string.catalog_try_all_exercises_clear_the_filters))
                TextButton(onClick = { scope = "All exercises"; equipment = "All equipment"; muscle = "All muscles" }) { Text(stringResource(R.string.catalog_search_the_full_catalogue)) }
            }
            item {
                OutlinedButton(enabled = !busy, onClick = { creating = true }, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Outlined.Add, null); Spacer(Modifier.width(8.dp)); Text(stringResource(R.string.catalog_create_custom_exercise)) }
                Text(stringResource(R.string.catalog_known_aliases_share_one_catalogue_entry), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
    if (creating) CustomExerciseDialog(query, state, vm, busy, { creating = false }) { item -> creating = false; onSelect(item) }
}

/**
 * A drop-down of [choices]. The strings are lookup keys (and, for equipment and muscles, catalogue data), so they are
 * what [onChange] receives; [label] only decides what is shown for each one.
 */
@Composable fun CatalogFilter(value: String, choices: List<String>, modifier: Modifier = Modifier,
    label: @Composable (String) -> String = { it.dayLabel() }, onChange: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) { Text(label(value), Modifier.weight(1f), style = MaterialTheme.typography.labelMedium); Icon(Icons.Outlined.ExpandMore, null, Modifier.size(18.dp)) }
        DropdownMenu(open, onDismissRequest = { open = false }) { choices.forEach { choice -> DropdownMenuItem(text = { Text(label(choice)) }, onClick = { onChange(choice); open = false }) } }
    }
}

/** Display text for the catalogue scope keys that [ExerciseCatalog.search] compares against. */
@Composable private fun scopeLabel(key: String): String = when (key) {
    "My exercises" -> stringResource(R.string.catalog_scope_my_exercises)
    "All exercises" -> stringResource(R.string.catalog_scope_all_exercises)
    "Scheduled" -> stringResource(R.string.catalog_scope_scheduled)
    "Previously done" -> stringResource(R.string.catalog_scope_previously_done)
    else -> key
}

/** Display text for an equipment or muscle filter entry. Only the "All ..." entries are UI text; the rest is catalogue data. */
@Composable private fun filterLabel(choice: String): String = when (choice) {
    "All equipment" -> stringResource(R.string.catalog_filter_all_equipment)
    "All muscles" -> stringResource(R.string.catalog_filter_all_muscles)
    else -> choice.dayLabel()
}

@Composable fun CatalogDetail(item: CatalogItem, state: GymState, vm: GymViewModel, busy: Boolean,
    onRecord: (Exercise) -> Unit, onAdd: (String, Exercise) -> Unit) {
    val context = LocalContext.current
    var dayMenu by remember { mutableStateOf(false) }
    var recordId by rememberSaveable(item.definition.id) { mutableStateOf(item.exercise.id) }
    val selected = item.records.firstOrNull { it.id == recordId } ?: item.exercise
    val sets = state.sets.filter { it.exerciseId in item.relatedIds }
    val noBrowser = stringResource(R.string.catalog_no_browser_could_open_this_link)
    fun video(url: String) { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri())) }.onFailure { vm.message.value = noBrowser } }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        item { PageTitle(item.definition.equipment, item.definition.name, (item.definition.muscles + item.definition.category).joinToString(" · ")) }
        if (item.definition.aliases.isNotEmpty()) item { Text(stringResource(R.string.catalog_also_called, item.definition.aliases.joinToString()), style = MaterialTheme.typography.bodyMedium) }
        item {
            Box {
                Button(enabled = !busy, onClick = { dayMenu = true }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.catalog_add_to_a_workout_day)) }
                DropdownMenu(dayMenu, onDismissRequest = { dayMenu = false }) { PlanParser.days.forEach { day -> DropdownMenuItem(text = { Text(day.dayLabel()) }, onClick = { dayMenu = false; onAdd(day, selected) }) } }
            }
        }
        if (item.records.isNotEmpty()) item {
            SectionTitle(stringResource(R.string.catalog_your_saved_entries))
            Text(stringResource(R.string.catalog_reuse_a_saved_entry_to_keep), style = MaterialTheme.typography.bodySmall)
            item.records.forEach { e ->
                Row(Modifier.fillMaxWidth()) {
                    RadioButton(selected.id == e.id, onClick = { recordId = e.id })
                    TextButton(onClick = { recordId = e.id; onRecord(e) }) { Text(stringResource(R.string.catalog_saved_entry_sets, e.name, state.sets.count { it.exerciseId == e.id })) }
                }
            }
        }
        item { PersonalGuideCard(selected.id, state, vm, busy) }
        item { InfoCard(stringResource(R.string.common_how_to_perform_it), item.definition.instructions.ifBlank { selected.cues.ifBlank { stringResource(R.string.catalog_no_instructions_saved_use_the_video) } }) }
        if (item.definition.category in listOf("cardio", "stretching")) item { InfoCard(stringResource(R.string.catalog_reference_movement), stringResource(R.string.catalog_the_current_workout_log_records_kg)) }
        item {
            (selected.videoUrl ?: item.definition.videoUrl)?.let { url -> FilledTonalButton(onClick = { video(url) }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.common_open_video_guide)) } }
            OutlinedButton(onClick = { video("https://www.youtube.com/results?search_query=${Uri.encode(item.definition.name + " exercise technique tutorial")}") }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.catalog_find_videos_on_youtube)) }
        }
        item { InfoCard(stringResource(R.string.catalog_your_history), stringResource(R.string.catalog_logged_sets_workouts, sets.size, sets.map { it.sessionId }.distinct().size) + if (item.scheduledDays.isEmpty()) stringResource(R.string.catalog_history_not_scheduled) else stringResource(R.string.catalog_history_scheduled_days, item.scheduledDays.joinToString { it.dayLabel() })) }
        item { Text(stringResource(R.string.catalog_instructions_catalogue_free_exercise_db_public, item.definition.source), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}

@Composable private fun CustomExerciseDialog(initial: String, state: GymState, vm: GymViewModel, busy: Boolean, dismiss: () -> Unit, saved: (CatalogItem) -> Unit) {
    var name by rememberSaveable { mutableStateOf(initial) }
    var equipment by rememberSaveable { mutableStateOf("Unspecified") }
    var muscle by rememberSaveable { mutableStateOf("") }
    var notes by rememberSaveable { mutableStateOf("") }
    val matches = remember(name, state.catalogItems) { if (name.length < 3) emptyList() else ExerciseCatalog.search(state.catalogItems, name, "All exercises", "All equipment", "All muscles").take(3) }
    AlertDialog(onDismissRequest = { if (!busy) dismiss() }, title = { Text(stringResource(R.string.catalog_custom_exercise)) }, text = {
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item { OutlinedTextField(name, { if (it.length <= 100) name = it }, label = { Text(stringResource(R.string.catalog_exercise_name)) }, singleLine = true) }
            if (matches.isNotEmpty()) {
                item { Text(stringResource(R.string.catalog_existing_matches_reuse_one_if_it), style = MaterialTheme.typography.bodySmall) }
                items(matches) { item -> TextButton(onClick = { saved(item) }) { Text(item.definition.name) } }
            }
            item { CatalogFilter(equipment, listOf("Unspecified", "Barbell", "Dumbbell", "Cable", "Machine", "Bodyweight", "Kettlebells", "Bands", "Other")) { equipment = it } }
            item { OutlinedTextField(muscle, { if (it.length <= 60) muscle = it.lowercase() }, label = { Text(stringResource(R.string.catalog_primary_muscle_optional)) }, singleLine = true) }
            item { OutlinedTextField(notes, { if (it.length <= 10000) notes = it }, label = { Text(stringResource(R.string.catalog_technique_notes_optional)) }, minLines = 2) }
        }
    }, confirmButton = { TextButton(enabled = !busy && name.trim().length >= 2, onClick = {
        vm.saveCustom(name, equipment, muscle, notes) { id -> vm.state.value?.catalogItems?.firstOrNull { it.definition.id == id }?.let(saved) }
    }) { Text(stringResource(R.string.catalog_save_exercise)) } }, dismissButton = { TextButton(enabled = !busy, onClick = dismiss) { Text(stringResource(R.string.action_cancel)) } })
}
