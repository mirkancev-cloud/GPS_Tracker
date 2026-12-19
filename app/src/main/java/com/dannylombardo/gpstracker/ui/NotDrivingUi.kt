package com.dannylombardo.gpstracker.ui

import com.dannylombardo.gpstracker.R
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.NoTransfer
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dannylombardo.gpstracker.data.NotDrivingReason
import com.dannylombardo.gpstracker.data.Trip
import com.dannylombardo.gpstracker.tracking.NotDrivingStore
import kotlinx.coroutines.launch

/**
 * On a trip marked "Not my car": what kind of trip it was. Purely a label for your own
 * records; the trip is left out of everything either way.
 */
@Composable
internal fun NotDrivingReasonCard(trip: Trip) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val reasons by remember { NotDrivingStore.reasons(context) }.collectAsStateWithLifecycle()
    val current = NotDrivingReason.shownFor(trip, reasons.orEmpty())
    GlassCard {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(stringResource(R.string.drv_notdriving_title), style = MaterialTheme.typography.titleMedium)
            ReasonChips(current) { picked ->
                scope.launch { NotDrivingStore.mark(context, listOf(trip.id), picked) }
            }
            Text(
                stringResource(R.string.drv_notdriving_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** One chip per reason; tapping the picked one again clears it. */
@Composable
private fun ReasonChips(selected: NotDrivingReason?, onPick: (NotDrivingReason?) -> Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        NotDrivingReason.entries.forEach { reason ->
            Capsule(reason.label, selected = reason == selected, onClick = { onPick(if (reason == selected) null else reason) })
        }
    }
}

/**
 * The All drives top bar's "I wasn't driving" button: tick several trips (a week of bus
 * commutes, say), pick a reason and mark them all at once. [trips] is what the page is
 * showing, so a search narrows the list first.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BulkNotDrivingButton(trips: List<Trip>) {
    var open by remember { mutableStateOf(false) }
    GlassIconButton(Icons.Rounded.NoTransfer, contentDescription = stringResource(R.string.drv_notdriving_mark_description), onClick = { open = true })
    if (!open) return
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val labels = LocalDriveLabels.current
    // Trips already marked this way don't need doing again.
    val candidates = remember(trips) { trips.filter { !it.notMyCar }.take(200) }
    var picked by remember { mutableStateOf(emptySet<Long>()) }
    var reason by remember { mutableStateOf<NotDrivingReason?>(NotDrivingReason.PASSENGER) }
    ModalBottomSheet(onDismissRequest = { open = false }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.drv_notdriving_title), style = MaterialTheme.typography.titleLarge)
            Text(
                stringResource(R.string.drv_notdriving_sheet_note),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            ReasonChips(reason) { reason = it }
            LazyColumn(Modifier.weight(1f, fill = false)) {
                items(candidates, key = { it.id }) { trip ->
                    val on = trip.id in picked
                    val toggle = { picked = if (on) picked - trip.id else picked + trip.id }
                    Row(Modifier.fillMaxWidth().clickable(onClick = toggle), verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = on, onCheckedChange = { toggle() })
                        Column(Modifier.weight(1f)) {
                            Text(
                                labels[trip.id] ?: manualRouteLabel(trip) ?: formatTime(trip.startTime),
                                style = MaterialTheme.typography.bodyLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                "${formatDayHeading(localDateOf(trip.startTime))} · ${formatTime(trip.startTime)} · ${formatKm(trip.distanceMeters)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
            PrimaryButton(
                if (picked.isEmpty()) {
                    stringResource(R.string.drv_notdriving_pick)
                } else {
                    pluralStringResource(R.plurals.drv_notdriving_mark_count, picked.size, picked.size)
                },
                enabled = picked.isNotEmpty(),
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    val ids = picked
                    open = false
                    picked = emptySet()
                    scope.launch { NotDrivingStore.mark(context, ids, reason) }
                },
            )
        }
    }
}
