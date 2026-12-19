package com.dannylombardo.gpstracker.ui

import com.dannylombardo.gpstracker.tracking.ContextWords
import com.dannylombardo.gpstracker.R
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.dannylombardo.gpstracker.data.Trip
import com.dannylombardo.gpstracker.garage.GarageRepository
import com.dannylombardo.gpstracker.garage.RouteLegs
import com.dannylombardo.gpstracker.garage.RouteRecords
import com.dannylombardo.gpstracker.tracking.PhoneUseScore
import com.dannylombardo.gpstracker.tracking.PhoneUseWatcher
import kotlinx.coroutines.flow.first

/**
 * On a drive's page, when the drive is on a route you've driven three times or more: how
 * long it took next to the usual and the shortest door-to-door time. Time only, never speed.
 */
@Composable
internal fun RouteRecordCard(trip: Trip) {
    val context = LocalContext.current
    val comparison by produceState<RouteRecords.Comparison?>(null, trip.id, trip.endTime) {
        value = runCatching { RouteRecords.forTrip(RouteLegs.routes(context), trip.id) }.getOrNull()
    }
    val c = comparison ?: return
    GlassCard {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(stringResource(R.string.drv_route_regular), style = MaterialTheme.typography.titleMedium)
            Text(
                pluralStringResource(R.plurals.drv_route_driven_times, c.route.count, c.route.count, c.text),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Figure(stringResource(R.string.drv_route_this_drive), formatDuration(c.thisMillis))
                Figure(stringResource(R.string.drv_route_usual), formatDuration(c.route.usualMillis))
                Figure(stringResource(R.string.drv_route_shortest), formatDuration(c.route.shortest.durationMillis))
            }
            Text(
                stringResource(R.string.drv_route_door_to_door),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun Figure(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleMedium)
    }
}

/**
 * On a drive's page: how often the phone was picked up while the car was moving, with a
 * switch to let that take a few points off the score. Hidden for drives from before it was counted.
 */
@Composable
internal fun PhoneUseCard(trip: Trip) {
    val context = LocalContext.current
    val pickups = remember(trip.id) { PhoneUseWatcher.pickupsFor(context, trip.id) } ?: return
    var inScore by remember { mutableStateOf(PhoneUseWatcher.countsInScore(context)) }
    val score by produceState<Int?>(null, trip.id) {
        value = runCatching { GarageRepository.get(context).insights.first().firstOrNull { it.tripId == trip.id }?.score }.getOrNull()
    }
    GroupedSection(
        header = stringResource(R.string.drv_phone_header),
        footer = stringResource(R.string.drv_phone_footer),
    ) {
        GroupedRow(
            PhoneUseScore.describe(pickups, ContextWords(context)),
            subtitle = score?.takeIf { inScore && pickups > 0 }?.let { stringResource(R.string.drv_phone_score_with, PhoneUseScore.adjusted(it, pickups), -PhoneUseScore.penalty(pickups)) },
        )
        RowDivider(16.dp)
        GroupedRow(
            stringResource(R.string.drv_phone_count_in_score),
            subtitle = stringResource(R.string.drv_phone_points_off, PhoneUseScore.MAX_PENALTY),
            onClick = {
                inScore = !inScore
                PhoneUseWatcher.setCountsInScore(context, inScore)
            },
            trailing = {
                AppSwitch(checked = inScore, onCheckedChange = {
                    inScore = it
                    PhoneUseWatcher.setCountsInScore(context, it)
                })
            },
        )
    }
}
