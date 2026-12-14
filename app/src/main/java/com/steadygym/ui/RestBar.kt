package com.steadygym.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.steadygym.R
import com.steadygym.data.RestTimer
import kotlinx.coroutines.delay

@OptIn(ExperimentalLayoutApi::class)
@Composable fun RestBar(timer: RestTimer) {
    var state by remember { mutableStateOf(timer.read()) }
    var remaining by remember { mutableIntStateOf(state?.seconds() ?: 0) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(timer, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            timer.reschedule()
            while (true) {
                state = timer.read(); remaining = state?.seconds() ?: 0
                state?.takeIf { remaining == 0 && !it.delivered }?.let { timer.complete(it.token) }
                delay(500)
            }
        }
    }
    state?.let { s ->
        Surface(color = MaterialTheme.colorScheme.secondaryContainer, modifier = Modifier.testTag("restBar")) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
                Text(if (remaining > 0) stringResource(R.string.rest_countdown_label, remaining / 60, (remaining % 60).toString().padStart(2, '0'), s.label) else stringResource(R.string.rest_rest_complete, s.label), maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { timer.adjust(-15); state = timer.read(); remaining = state?.seconds() ?: 0 }, enabled = remaining > 0) { Text(stringResource(R.string.rest_minus_15_seconds)) }
                    TextButton(onClick = { timer.adjust(15); state = timer.read(); remaining = state?.seconds() ?: 0 }) { Text(stringResource(R.string.rest_plus_15_seconds)) }
                    TextButton(onClick = { timer.cancel(); state = null }) { Text(if (remaining > 0) stringResource(R.string.rest_skip_rest) else stringResource(R.string.rest_dismiss)) }
                }
            }
        }
    }
}
