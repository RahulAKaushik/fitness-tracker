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
    var exerciseId by rememberSaveable { mutableStateOf<String?>(null) }
    var exerciseDay by rememberSaveable { mutableStateOf<String?>(null) }
    var detailSession by rememberSaveable { mutableStateOf<String?>(null) }
    var finish by remember { mutableStateOf(false) }
    var editorDay by rememberSaveable { mutableStateOf<String?>(null) }
    var editorSession by rememberSaveable { mutableStateOf<String?>(null) }
    var editorSeed by rememberSaveable { mutableStateOf<String?>(null) }
    var catalogId by rememberSaveable { mutableStateOf<String?>(null) }
    var recordId by rememberSaveable { mutableStateOf<String?>(null) }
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
    val detailPlan = if (s?.active?.day == exerciseDay && tab == 0) activePlan else s?.plan
    val catalogItem = s?.catalogItems?.firstOrNull { it.definition.id == catalogId }
    val savedRecord = catalogItem?.records?.firstOrNull { it.id == recordId }
    val workout = if (savedRecord != null) Workout("catalog", stringResource(R.string.app_my_exercise), "", listOf(savedRecord), "") else detailPlan?.workouts?.firstOrNull { it.day == exerciseDay }
    val exercise = savedRecord ?: workout?.exercises?.firstOrNull { it.id == exerciseId }
    val onBack = { if (recordId != null) recordId = null else { exerciseId = null; detailSession = null; catalogId = null } }
    BackHandler(editorDay == null && (exerciseId != null || detailSession != null || catalogId != null)) { onBack() }
    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            if (editorDay == null && (exerciseId != null || detailSession != null || catalogId != null)) TopAppBar(title = { Text(if (detailSession != null) stringResource(R.string.app_workout_details) else stringResource(R.string.app_exercise)) }, navigationIcon = {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.action_back)) }
            })
        },
        bottomBar = {
            Column(Modifier.navigationBarsPadding()) {
            if (s?.active != null) RestBar(vm.timer)
            if (exerciseId == null && detailSession == null && catalogId == null && editorDay == null) NavigationBar(windowInsets = WindowInsets(0, 0, 0, 0), containerColor = MaterialTheme.colorScheme.surface) {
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
            } else if (editorDay != null) {
                key(editorDay) { DayEditorScreen(editorDay!!, s, vm, busy, editorSeed,
                    onClose = { editorDay = null; editorSeed = null; editorSession = null },
                    onSaved = { day -> selectedDay = day; editorDay = null; editorSeed = null; catalogId = null; recordId = null; exerciseId = null; detailSession = null; editorSession = null; tab = 0 }, sessionId = editorSession) }
            } else if (exercise != null && workout != null) {
                key(exercise.id, workout.day, tab) { ExerciseScreen(exercise, workout, s, vm, busy, canLog = tab == 0) }
            } else if (catalogItem != null) {
                CatalogDetail(catalogItem, s, vm, busy, onRecord = { recordId = it.id }, onAdd = { day, e -> editorDay = day; editorSeed = PlanEditor.exercise(e).toString() })
            } else if (detailSession != null) {
                val session = s.sessions.firstOrNull { it.id == detailSession }
                if (session != null) SessionScreen(session, s, vm, busy) { selectedDay = session.day; detailSession = null; tab = 0 } else LaunchedEffect(Unit) { detailSession = null }
            } else {
                when (tab) {
                    0 -> WorkoutScreen(s, activePlan, selectedDay, { selectedDay = it }, busy,
                        onStart = { day -> vm.start(day) { selectedDay = vm.state.value?.active?.day ?: day } },
                        onFinish = { finish = true },
                        onEdit = { day -> editorDay = day; editorSeed = null; editorSession = null },
                        onEditSession = { session -> editorDay = session.day; editorSession = session.id; editorSeed = null },
                        onBackup = { tab = 3 }, onDismissBackup = { vm.dismissBackupReminder() },
                        onExercise = { day, id -> exerciseDay = day; exerciseId = id })
                    1 -> CatalogBrowser(s, vm, busy) { catalogId = it.definition.id }
                    2 -> HistoryScreen(s) { detailSession = it }
                    3 -> PlanScreen(s, vm, busy)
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
