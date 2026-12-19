package com.dannylombardo.gpstracker.ui

import com.dannylombardo.gpstracker.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dannylombardo.gpstracker.data.DriveEdit
import com.dannylombardo.gpstracker.data.DriveEditor
import com.dannylombardo.gpstracker.data.Trip
import com.dannylombardo.gpstracker.data.toFix
import com.dannylombardo.gpstracker.tracking.StopFinder
import kotlinx.coroutines.launch

/**
 * "Fix this drive" on a drive's page: join it to the drive right before or after when a
 * short stop split one journey in two, or cut it at a stop when two journeys got recorded
 * as one. The originals go to Recently deleted, so nothing is lost.
 */
@Composable
internal fun DriveEditCard(trip: Trip, viewModel: MainViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val trips by viewModel.trips.collectAsStateWithLifecycle()
    val before = DriveEdit.previousMergeable(trip, trips)
    val after = DriveEdit.nextMergeable(trip, trips)
    // Stops of two minutes or more along the way; the drive's end isn't a place to cut.
    val stops by produceState(emptyList<Long>(), trip.id) {
        value = StopFinder.find(viewModel.routePoints(trip.id).map { it.toFix() }).filter { !it.isDriveEnd }.map { it.timeMillis }
    }
    if (before == null && after == null && stops.isEmpty()) return
    var confirm by remember(trip.id) { mutableStateOf<Pair<String, suspend () -> Long?>?>(null) }
    val editor = remember { DriveEditor.get(context) }

    GlassCard {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(stringResource(R.string.drv_edit_title), style = MaterialTheme.typography.titleMedium)
            before?.let { other ->
                TintedButton(stringResource(R.string.drv_edit_join_before, formatTime(other.startTime)), onClick = {
                    confirm = context.getString(R.string.drv_edit_join_question) to { editor.merge(other.id, trip.id, System.currentTimeMillis()) }
                })
            }
            after?.let { other ->
                TintedButton(stringResource(R.string.drv_edit_join_after, formatTime(other.startTime)), onClick = {
                    confirm = context.getString(R.string.drv_edit_join_question) to { editor.merge(trip.id, other.id, System.currentTimeMillis()) }
                })
            }
            stops.forEach { stop ->
                TintedButton(stringResource(R.string.drv_edit_split, formatTime(stop)), onClick = {
                    confirm = context.getString(R.string.drv_edit_split_question, formatTime(stop)) to { editor.split(trip.id, stop, System.currentTimeMillis()) }
                })
            }
            Text(
                stringResource(R.string.drv_edit_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    confirm?.let { (question, action) ->
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text(question) },
            text = { Text(stringResource(R.string.drv_edit_carry_over)) },
            confirmButton = {
                TextButton(onClick = {
                    confirm = null
                    scope.launch { action()?.let(viewModel::openTrip) }
                }) { Text(stringResource(R.string.drv_edit_do_it)) }
            },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text(stringResource(R.string.drv_cancel)) } },
        )
    }
}
