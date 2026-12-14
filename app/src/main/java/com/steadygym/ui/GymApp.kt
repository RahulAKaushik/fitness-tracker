package com.steadygym.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.steadygym.GymViewModel
import com.steadygym.R
import com.steadygym.model.*
import java.time.LocalDate
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable fun GymApp(vm: GymViewModel) {
    val state by vm.state.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    val pending by vm.pendingPlan.collectAsStateWithLifecycle()
    val undo by vm.undoSetId.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var selectedDay by rememberSaveable { mutableStateOf(LocalDate.now().dayOfWeek.name.lowercase(Locale.ROOT)) }
    // Where the user is: a tab, plus any pages opened above it. The last page is the one on screen; none means the tabs.
    var stack by rememberSaveable(stateSaver = ScreenStackSaver) { mutableStateOf<List<Screen>>(emptyList()) }
    var finish by remember { mutableStateOf(false) }
    val top = stack.lastOrNull()
    fun open(page: Screen) { stack = stack + page }
    fun back() { stack = stack.dropLast(1) }
    fun showTabs(day: String) { selectedDay = day; stack = emptyList(); tab = 0 }
    LaunchedEffect(message) { message?.let { snackbar.showSnackbar(it); vm.message.value = null } }
    val setSavedText = stringResource(R.string.app_set_saved)
    val undoText = stringResource(R.string.app_undo)
    LaunchedEffect(undo) { undo?.let { id ->
        snackbar.currentSnackbarData?.dismiss()
        if (snackbar.showSnackbar(setSavedText, undoText, duration = SnackbarDuration.Long) == SnackbarResult.ActionPerformed) vm.undoSet(id)
        if (vm.undoSetId.value == id) vm.undoSetId.value = null
    } }
    val s = state
    val activePlan = remember(s?.active?.currentPlanJson) { s?.active?.let { PlanParser.parse(it.currentPlanJson) } }
    BackHandler(top != null && !top.hasOwnTopBar) { back() }
    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            if (top != null && !top.hasOwnTopBar) TopAppBar(title = { Text(when (top) { is Screen.SessionPage -> stringResource(R.string.app_workout_details); is Screen.AlternativePage -> stringResource(R.string.alternatives_add_title); else -> stringResource(R.string.app_exercise) }) }, navigationIcon = {
                IconButton(onClick = { back() }) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.action_back)) }
            })
        },
        bottomBar = {
            // Above the keyboard while typing (the larger of the keyboard and the system navigation bar), so the rest
            // timer stays visible and the content above ends exactly where this bar starts, with no gap. The tabs
            // step aside while the keyboard is open to leave room to type.
            val keyboardOpen = WindowInsets.ime.getBottom(LocalDensity.current) > 0
            Column(Modifier.windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))) {
            if (s?.active != null) RestBar(vm.timer)
            if (top == null && !keyboardOpen) NavigationBar(windowInsets = WindowInsets(0, 0, 0, 0), containerColor = MaterialTheme.colorScheme.surface) {
                val labels = listOf(stringResource(R.string.app_workout), stringResource(R.string.app_exercises), stringResource(R.string.app_history), stringResource(R.string.app_plan))
                val icons = listOf(Icons.Outlined.FitnessCenter, Icons.AutoMirrored.Outlined.MenuBook, Icons.Outlined.History, Icons.Outlined.Tune)
                labels.forEachIndexed { index, label -> NavigationBarItem(selected = tab == index, onClick = { tab = index }, icon = { Icon(icons[index], null) }, label = { Text(label) }) }
            }
            }
        }
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            if (s == null) {
                Column(Modifier.align(Alignment.Center).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    if (busy) CircularProgressIndicator() else { Text(stringResource(R.string.app_could_not_load_your_workouts)); Button(onClick = { vm.run { } }) { Text(stringResource(R.string.app_try_again)) } }
                }
            } else when (top) {
                null -> when (tab) {
                    0 -> WorkoutScreen(s, activePlan, selectedDay, { selectedDay = it }, busy,
                        onStart = { day -> vm.start(day) { selectedDay = vm.state.value?.active?.day ?: day } },
                        onFinish = { finish = true },
                        onEdit = { day -> open(Screen.EditorPage(day)) },
                        onEditSession = { session -> open(Screen.EditorPage(session.day, session.id)) },
                        onBackup = { tab = 3 }, onDismissBackup = { vm.dismissBackupReminder() },
                        onExercise = { day, id -> open(Screen.ExercisePage(day, id)) })
                    1 -> CatalogBrowser(s, vm, busy) { open(Screen.CatalogPage(it.definition.id)) }
                    2 -> HistoryScreen(s) { open(Screen.SessionPage(it)) }
                    3 -> PlanScreen(s, vm, busy)
                }
                is Screen.EditorPage -> key(top) { DayEditorScreen(top.day, s, vm, busy, top.seed,
                    onClose = { back() },
                    onSaved = { day -> showTabs(day) }, sessionId = top.sessionId) }
                is Screen.ExercisePage -> {
                    // While that day is being trained, show its session snapshot, which may differ from the routine.
                    val plan = if (s.active?.day == top.day && tab == 0) activePlan else s.plan
                    val workout = plan?.workouts?.firstOrNull { it.day == top.day }
                    val exercise = workout?.exercises?.firstOrNull { it.id == top.exerciseId }
                    if (exercise != null) key(exercise.id, workout.day, tab) {
                        ExerciseScreen(exercise, workout, s, vm, busy, canLog = tab == 0, initialVariant = top.variant,
                            onAddAlternative = { open(Screen.AlternativePage(workout.day, exercise.id)) })
                    }
                    else LaunchedEffect(top) { back() }
                }
                is Screen.AlternativePage -> {
                    val plan = if (s.active?.day == top.day && tab == 0) activePlan else s.plan
                    val workout = plan?.workouts?.firstOrNull { it.day == top.day }
                    val exercise = workout?.exercises?.firstOrNull { it.id == top.exerciseId }
                    if (exercise != null) AlternativePicker(exercise, workout, s, vm, busy, sessionId = s.active?.takeIf { it.day == top.day && tab == 0 }?.id) { added ->
                        // Back to the exercise it was opened from, already on the new alternative.
                        val below = stack.getOrNull(stack.lastIndex - 1)
                        stack = if (below is Screen.ExercisePage && below.exerciseId == top.exerciseId) stack.dropLast(2) + below.copy(variant = added) else stack.dropLast(1)
                    }
                    else LaunchedEffect(top) { back() }
                }
                is Screen.CatalogPage -> {
                    val item = s.catalogItems.firstOrNull { it.definition.id == top.itemId }
                    if (item != null) CatalogDetail(item, s, vm, busy,
                        onRecord = { open(Screen.SavedEntryPage(item.definition.id, it.id)) },
                        onAdd = { day, e -> open(Screen.EditorPage(day, seed = PlanEditor.exercise(e).toString())) })
                    else LaunchedEffect(top) { back() }
                }
                is Screen.SavedEntryPage -> {
                    val record = s.catalogItems.firstOrNull { it.definition.id == top.itemId }?.records?.firstOrNull { it.id == top.entryId }
                    if (record != null) {
                        val workout = Workout("catalog", stringResource(R.string.app_my_exercise), "", listOf(record), "")
                        key(record.id, workout.day, tab) { ExerciseScreen(record, workout, s, vm, busy, canLog = tab == 0) }
                    } else LaunchedEffect(top) { back() }
                }
                is Screen.SessionPage -> {
                    val session = s.sessions.firstOrNull { it.id == top.sessionId }
                    if (session != null) SessionScreen(session, s, vm, busy) { showTabs(session.day) } else LaunchedEffect(top) { back() }
                }
            }
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth().align(Alignment.TopCenter))
        }
    }
    if (finish && s?.active != null) AlertDialog(onDismissRequest = { finish = false }, title = { Text(stringResource(R.string.app_finish_this_workout)) },
        text = { Text(stringResource(R.string.app_sets_are_saved_you_can_review, s.sets.count { it.sessionId == s.active!!.id })) },
        confirmButton = { TextButton(enabled = !busy, onClick = { vm.finish(s.active!!.id); finish = false }) { Text(stringResource(R.string.common_finish_workout)) } },
        dismissButton = { TextButton(onClick = { finish = false }) { Text(stringResource(R.string.app_keep_training)) } })
    pending?.let { next -> AlertDialog(onDismissRequest = { vm.pendingPlan.value = null }, title = { Text(stringResource(R.string.app_update_your_plan)) },
        text = { LazyColumn(Modifier.heightIn(max = 420.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item { Text(stringResource(R.string.app_this_replaces_your_weekly_routine_saved, next.title)) }
            items(PlanComparison.describe(s!!.plan, next)) { Text("• $it") }
        } },
        confirmButton = { TextButton(enabled = !busy, onClick = { vm.importPlan() }) { Text(stringResource(R.string.app_import_plan)) } },
        dismissButton = { TextButton(onClick = { vm.pendingPlan.value = null }) { Text(stringResource(R.string.action_cancel)) } }) }
}
