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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import com.steadygym.GymViewModel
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
        PageTitle(if (picking) "Choose a movement" else "Your exercise library", if (picking) "Find an exercise" else "Familiar first.")
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(query, { query = it }, label = { Text("Search name or alias") }, trailingIcon = { if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Outlined.Close, "Clear search") } }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("My exercises", "All exercises", "Scheduled", "Previously done").forEach { label -> FilterChip(scope == label, onClick = { scope = label }, label = { Text(label) }) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CatalogFilter(equipment, listOf("All equipment") + state.catalogItems.map { it.definition.equipment }.distinct().sorted(), Modifier.weight(1f)) { equipment = it }
            CatalogFilter(muscle, listOf("All muscles") + state.catalogItems.flatMap { it.definition.muscles }.distinct().sorted(), Modifier.weight(1f)) { muscle = it }
        }
        Text("${rows.size} ${if (rows.size == 1) "result" else "results"} · ${if (scope == "My exercises") "scheduled, previously done or custom" else "aliases included in search"}", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(vertical = 8.dp))
        LazyColumn(Modifier.weight(1f).testTag("catalogList"), verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(bottom = 20.dp)) {
            items(rows, key = { it.definition.id }) { item ->
                val added = item.relatedIds.any { it in excludedIds }
                Card(onClick = { onSelect(item) }, enabled = !busy && (!picking || !added), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text(item.definition.name, fontWeight = FontWeight.SemiBold)
                        Text((listOf(item.definition.equipment) + item.definition.muscles).joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        val labels = buildList {
                            if (added && picking) add("Already in this day")
                            if (item.scheduledDays.isNotEmpty()) add("Scheduled: ${item.scheduledDays.joinToString { it.take(3).dayLabel() }}")
                            if (item.performed) add("Previously done")
                            if (item.custom) add("Custom")
                        }
                        if (labels.isNotEmpty()) Text(labels.joinToString(" · "), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelSmall)
                        if (item.exercise.name != item.definition.name) Text("Your saved name: ${item.exercise.name}", style = MaterialTheme.typography.bodySmall)
                        val alias = (item.definition.aliases + item.records.map { it.name }).distinctBy(::normalizeExerciseName).filter { normalizeExerciseName(it) != normalizeExerciseName(item.definition.name) }.take(3)
                        if (alias.isNotEmpty()) Text("Also called: ${alias.joinToString()}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            if (rows.isEmpty()) item {
                InfoCard("No matches in this view", "Try All exercises, clear the filters, or create a custom exercise below.")
                TextButton(onClick = { scope = "All exercises"; equipment = "All equipment"; muscle = "All muscles" }) { Text("Search the full catalogue") }
            }
            item {
                OutlinedButton(enabled = !busy, onClick = { creating = true }, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Outlined.Add, null); Spacer(Modifier.width(8.dp)); Text("Create custom exercise") }
                Text("Known aliases share one catalogue entry. Equipment and grip variations stay separate. Your existing logs are never merged automatically.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
    if (creating) CustomExerciseDialog(query, state, vm, busy, { creating = false }) { item -> creating = false; onSelect(item) }
}

@Composable fun CatalogFilter(value: String, choices: List<String>, modifier: Modifier = Modifier, onChange: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) { Text(value.dayLabel(), Modifier.weight(1f), style = MaterialTheme.typography.labelMedium); Icon(Icons.Outlined.ExpandMore, null, Modifier.size(18.dp)) }
        DropdownMenu(open, onDismissRequest = { open = false }) { choices.forEach { choice -> DropdownMenuItem(text = { Text(choice.dayLabel()) }, onClick = { onChange(choice); open = false }) } }
    }
}

@Composable fun CatalogDetail(item: CatalogItem, state: GymState, vm: GymViewModel, busy: Boolean,
    onRecord: (Exercise) -> Unit, onAdd: (String, Exercise) -> Unit) {
    val context = LocalContext.current
    var dayMenu by remember { mutableStateOf(false) }
    var recordId by rememberSaveable(item.definition.id) { mutableStateOf(item.exercise.id) }
    val selected = item.records.firstOrNull { it.id == recordId } ?: item.exercise
    val sets = state.sets.filter { it.exerciseId in item.relatedIds }
    fun video(url: String) { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri())) }.onFailure { vm.message.value = "No browser could open this link." } }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        item { PageTitle(item.definition.equipment, item.definition.name, (item.definition.muscles + item.definition.category).joinToString(" · ")) }
        if (item.definition.aliases.isNotEmpty()) item { Text("Also called: ${item.definition.aliases.joinToString()}", style = MaterialTheme.typography.bodyMedium) }
        item {
            Box {
                Button(enabled = !busy, onClick = { dayMenu = true }, modifier = Modifier.fillMaxWidth()) { Text("Add to a workout day") }
                DropdownMenu(dayMenu, onDismissRequest = { dayMenu = false }) { PlanParser.days.forEach { day -> DropdownMenuItem(text = { Text(day.dayLabel()) }, onClick = { dayMenu = false; onAdd(day, selected) }) } }
            }
        }
        if (item.records.isNotEmpty()) item {
            SectionTitle("Your saved entries")
            Text("Reuse a saved entry to keep its machine and weight history. Separate existing entries remain separate.", style = MaterialTheme.typography.bodySmall)
            item.records.forEach { e ->
                Row(Modifier.fillMaxWidth()) {
                    RadioButton(selected.id == e.id, onClick = { recordId = e.id })
                    TextButton(onClick = { recordId = e.id; onRecord(e) }) { Text("${e.name} · ${state.sets.count { it.exerciseId == e.id }} sets") }
                }
            }
        }
        item { PersonalGuideCard(selected.id, state, vm, busy) }
        item { InfoCard("How to perform it", item.definition.instructions.ifBlank { selected.cues.ifBlank { "No instructions saved. Use the video search below." } }) }
        if (item.definition.category in listOf("cardio", "stretching")) item { InfoCard("Reference movement", "The current workout log records kg and reps. Time and distance logging are not available yet.") }
        item {
            (selected.videoUrl ?: item.definition.videoUrl)?.let { url -> FilledTonalButton(onClick = { video(url) }, modifier = Modifier.fillMaxWidth()) { Text("Open video guide") } }
            OutlinedButton(onClick = { video("https://www.youtube.com/results?search_query=${Uri.encode(item.definition.name + " exercise technique tutorial")}") }, modifier = Modifier.fillMaxWidth()) { Text("Find videos on YouTube") }
        }
        item { InfoCard("Your history", "${sets.size} logged sets · ${sets.map { it.sessionId }.distinct().size} workouts" + if (item.scheduledDays.isEmpty()) "\nNot currently scheduled" else "\nScheduled: ${item.scheduledDays.joinToString { it.dayLabel() }}") }
        item { Text("Instructions: ${item.definition.source}. Catalogue: Free Exercise DB (public domain), starter plan and your custom entries.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}

@Composable private fun CustomExerciseDialog(initial: String, state: GymState, vm: GymViewModel, busy: Boolean, dismiss: () -> Unit, saved: (CatalogItem) -> Unit) {
    var name by rememberSaveable { mutableStateOf(initial) }
    var equipment by rememberSaveable { mutableStateOf("Unspecified") }
    var muscle by rememberSaveable { mutableStateOf("") }
    var notes by rememberSaveable { mutableStateOf("") }
    val matches = remember(name, state.catalogItems) { if (name.length < 3) emptyList() else ExerciseCatalog.search(state.catalogItems, name, "All exercises", "All equipment", "All muscles").take(3) }
    AlertDialog(onDismissRequest = { if (!busy) dismiss() }, title = { Text("Custom exercise") }, text = {
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item { OutlinedTextField(name, { if (it.length <= 100) name = it }, label = { Text("Exercise name") }, singleLine = true) }
            if (matches.isNotEmpty()) {
                item { Text("Existing matches — reuse one if it is the same movement:", style = MaterialTheme.typography.bodySmall) }
                items(matches) { item -> TextButton(onClick = { saved(item) }) { Text(item.definition.name) } }
            }
            item { CatalogFilter(equipment, listOf("Unspecified", "Barbell", "Dumbbell", "Cable", "Machine", "Bodyweight", "Kettlebells", "Bands", "Other")) { equipment = it } }
            item { OutlinedTextField(muscle, { if (it.length <= 60) muscle = it.lowercase() }, label = { Text("Primary muscle (optional)") }, singleLine = true) }
            item { OutlinedTextField(notes, { if (it.length <= 10000) notes = it }, label = { Text("Technique notes (optional)") }, minLines = 2) }
        }
    }, confirmButton = { TextButton(enabled = !busy && name.trim().length >= 2, onClick = {
        vm.saveCustom(name, equipment, muscle, notes) { id -> vm.state.value?.catalogItems?.firstOrNull { it.definition.id == id }?.let(saved) }
    }) { Text("Save exercise") } }, dismissButton = { TextButton(enabled = !busy, onClick = dismiss) { Text("Cancel") } })
}
