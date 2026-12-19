package com.dannylombardo.gpstracker.ui

import com.dannylombardo.gpstracker.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.dannylombardo.gpstracker.data.Trip
import com.dannylombardo.gpstracker.data.TripRepository
import com.dannylombardo.gpstracker.garage.DismissedBrakes
import com.dannylombardo.gpstracker.garage.DriveAnalysis
import com.dannylombardo.gpstracker.garage.GarageRepository
import com.dannylombardo.gpstracker.ui.theme.tabular
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/**
 * The hard brakes found on a drive, on its page. GPS can't see a pothole or a tunnel, so
 * each one can be waved off with "Not a hard brake"; the drive's score is then worked out
 * again without it. Draws nothing for a drive with none.
 */
@Composable
internal fun HardBrakesCard(trip: Trip) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val events by produceState<List<DriveAnalysis.BrakeEvent>>(emptyList(), trip.id) {
        value = withContext(Dispatchers.Default) {
            DriveAnalysis.hardBrakeEvents(DriveAnalysis.samples(TripRepository.get(context).routePoints(trip.id)))
        }
    }
    if (events.isEmpty()) return
    var dismissed by remember(trip.id) { mutableStateOf(DismissedBrakes.forTrip(context, trip.id)) }
    GlassCard {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(R.string.drv_brakes_title), style = MaterialTheme.typography.titleMedium)
            events.forEach { event ->
                val off = event.time in dismissed
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "${formatTimeWithSeconds(event.time)} · ${event.fromKmh.roundToInt()} → ${event.toKmh.roundToInt()} km/h",
                        style = MaterialTheme.typography.bodyLarge.tabular(),
                        textDecoration = if (off) TextDecoration.LineThrough else null,
                        color = if (off) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = {
                        DismissedBrakes.set(context, trip.id, event.time, dismissed = !off)
                        dismissed = DismissedBrakes.forTrip(context, trip.id)
                        // Work the drive's score out again without (or with) it.
                        scope.launch { GarageRepository.get(context).reanalyse(listOf(trip.id)) }
                    }) { Text(if (off) stringResource(R.string.drv_undo) else stringResource(R.string.drv_brakes_not_one)) }
                }
            }
            Text(
                stringResource(R.string.drv_brakes_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
