package com.dannylombardo.gpstracker.ui.garage

import android.app.DatePickerDialog
import android.content.ActivityNotFoundException
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.rounded.Luggage
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dannylombardo.gpstracker.R
import com.dannylombardo.gpstracker.data.RouteSmoother
import com.dannylombardo.gpstracker.data.TripRepository
import com.dannylombardo.gpstracker.garage.RoadTrip
import com.dannylombardo.gpstracker.garage.RoadTrips
import com.dannylombardo.gpstracker.share.DriveCard
import com.dannylombardo.gpstracker.share.DriveSharing
import com.dannylombardo.gpstracker.share.ShareRoute
import com.dannylombardo.gpstracker.trips.Polyline
import com.dannylombardo.gpstracker.ui.ColoredStretch
import com.dannylombardo.gpstracker.ui.GlassTextButton
import com.dannylombardo.gpstracker.ui.GroupedRow
import com.dannylombardo.gpstracker.ui.GroupedSection
import com.dannylombardo.gpstracker.ui.LatLon
import com.dannylombardo.gpstracker.ui.RouteMap
import com.dannylombardo.gpstracker.ui.RowDivider
import com.dannylombardo.gpstracker.ui.formatDuration
import com.dannylombardo.gpstracker.ui.formatKm
import com.dannylombardo.gpstracker.ui.formatMoney
import com.dannylombardo.gpstracker.ui.formatShortDate
import com.dannylombardo.gpstracker.ui.formatTime
import com.dannylombardo.gpstracker.ui.localDateOf
import com.dannylombardo.gpstracker.ui.theme.LocalDarkTheme
import com.dannylombardo.gpstracker.ui.theme.apple
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

private fun dates(roadTrip: RoadTrip): String {
    val from = LocalDate.ofEpochDay(roadTrip.startDay)
    val to = LocalDate.ofEpochDay(roadTrip.endDay)
    return if (from == to) formatShortDate(from) else gs(R.string.gar_to, formatShortDate(from), formatShortDate(to))
}

/** The list of road trips, with "New" to make one from a name and a range of days. */
@Composable
internal fun RoadTripsScreen(vm: GarageViewModel, onBack: () -> Unit) {
    val roadTrips by vm.roadTrips.collectAsStateWithLifecycle()
    var creating by remember { mutableStateOf(false) }

    GarageList(
        title = gs(R.string.gar_road_trips),
        subtitle = gs(R.string.gar_days_of_driving_as_one_trip),
        onBack = onBack,
        actions = { GlassTextButton(gs(R.string.gar_new), onClick = { creating = true }) },
    ) {
        item {
            GroupedSection(footer = gs(R.string.gar_a_road_trip_gathers_every_drive_between)) {
                if (roadTrips.isEmpty()) {
                    GroupedRow(gs(R.string.gar_no_road_trips_yet), subtitle = gs(R.string.gar_tap_new_name_it_and_pick_its))
                }
                roadTrips.forEachIndexed { index, roadTrip ->
                    if (index > 0) RowDivider()
                    GroupedRow(
                        roadTrip.name,
                        icon = Icons.Rounded.Luggage,
                        iconColor = MaterialTheme.apple.indigo,
                        subtitle = dates(roadTrip),
                        showChevron = true,
                        onClick = { vm.open(GaragePage.RoadTripDetail(roadTrip.id)) },
                    )
                }
            }
        }
    }

    if (creating) {
        NewRoadTripDialog(
            onCreate = { name, from, to ->
                vm.addRoadTrip(name, from, to)
                creating = false
            },
            onDismiss = { creating = false },
        )
    }
}

@Composable
private fun NewRoadTripDialog(onCreate: (String, LocalDate, LocalDate) -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var name by remember { mutableStateOf("") }
    var from by remember { mutableStateOf(LocalDate.now().minusDays(2)) }
    var to by remember { mutableStateOf(LocalDate.now()) }
    fun pick(current: LocalDate, onPicked: (LocalDate) -> Unit) {
        DatePickerDialog(context, { _, y, m, d -> onPicked(LocalDate.of(y, m + 1, d)) }, current.year, current.monthValue - 1, current.dayOfMonth).show()
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(gs(R.string.gar_new_road_trip)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text(gs(R.string.gar_name)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                TextButton(onClick = { pick(from) { from = it } }) { Text(gs(R.string.gar_first_day, formatShortDate(from))) }
                TextButton(onClick = { pick(to) { to = it } }) { Text(gs(R.string.gar_last_day, formatShortDate(to))) }
            }
        },
        confirmButton = { TextButton(enabled = name.isNotBlank(), onClick = { onCreate(name, from, to) }) { Text(gs(R.string.gar_create)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(gs(R.string.gar_cancel)) } },
    )
}

/** One road trip: every drive's route on one map, the totals, the drives, and Share. */
@Composable
internal fun RoadTripDetailScreen(vm: GarageViewModel, id: Long, onBack: () -> Unit, onOpenTrip: (Long) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val roadTrips by vm.roadTrips.collectAsStateWithLifecycle()
    val trips by vm.allTrips.collectAsStateWithLifecycle()
    val fuelUps by vm.allFuelUps.collectAsStateWithLifecycle()
    val roadTrip = roadTrips.firstOrNull { it.id == id }
    if (roadTrip == null) {
        GarageList(title = gs(R.string.gar_road_trip), onBack = onBack) {}
        return
    }
    val summary = remember(roadTrip, trips, fuelUps) { RoadTrips.summarise(roadTrip, trips, fuelUps, java.time.ZoneId.systemDefault()) }
    val accent = MaterialTheme.colorScheme.primary
    // Each drive's route, so the map shows where the whole trip went.
    val routes by produceState(emptyList<List<LatLon>>(), summary.drives.map { it.id }) {
        value = withContext(Dispatchers.Default) {
            val repository = TripRepository.get(context)
            summary.drives.map { trip ->
                if (trip.isManual) {
                    trip.plannedRoute?.let(Polyline::decode).orEmpty()
                } else {
                    RouteSmoother.smooth(repository.routePoints(trip.id)).map { LatLon(it.latitude, it.longitude) }
                }
            }.filter { it.size >= 2 }
        }
    }
    var confirmDelete by remember { mutableStateOf(false) }

    fun share() {
        scope.launch {
            try {
                val text = buildString {
                    append(gs(R.string.gar_in_drives_over_days, roadTrip.name, dates(roadTrip), formatKm(summary.distanceMeters), summary.drives.size, summary.days))
                    append(gs(R.string.gar_of_driving, formatDuration(summary.drivingMillis)))
                    if (summary.fuelCost > 0) append(gs(R.string.gar_of_fuel, formatMoney(summary.fuelCost)))
                    append(".")
                }
                val content = DriveCard.Content(
                    date = "${roadTrip.name} · ${dates(roadTrip)}",
                    distance = formatKm(summary.distanceMeters),
                    duration = formatDuration(summary.drivingMillis),
                    score = null,
                    // Each drive's ends are cut off, as on a single drive's card, so no address shows.
                    route = withContext(Dispatchers.Default) { routes.flatMap { ShareRoute.trimEnds(it) } },
                )
                val intent = withContext(Dispatchers.IO) {
                    val bitmap = DriveCard.render(content, accent.toArgb(), context.getString(R.string.app_name))
                    DriveSharing.prepare(context, bitmap, "driven-road-trip-${roadTrip.id}.png").also { bitmap.recycle() }
                }
                context.startActivity(intent.putExtra(Intent.EXTRA_TEXT, text))
            } catch (e: ActivityNotFoundException) {
                Toast.makeText(context, gs(R.string.gar_no_app_on_this_phone_can_share), Toast.LENGTH_SHORT).show()
            }
        }
    }

    GarageList(title = roadTrip.name, subtitle = dates(roadTrip), onBack = onBack) {
        if (routes.isNotEmpty()) {
            item {
                Box(Modifier.fillMaxWidth().height(260.dp).clip(RoundedCornerShape(20.dp))) {
                    RouteMap(
                        points = routes.flatten(),
                        routeColor = accent,
                        dark = LocalDarkTheme.current,
                        modifier = Modifier.fillMaxWidth().height(260.dp),
                        // One stretch per drive, so two drives aren't joined by a line across the map.
                        stretches = routes.map { ColoredStretch(accent, it) },
                    )
                }
            }
        }
        item {
            GroupedSection(header = gs(R.string.gar_totals)) {
                GroupedRow(gs(R.string.gar_distance), value = formatKm(summary.distanceMeters))
                RowDivider(16.dp)
                GroupedRow(gs(R.string.gar_driving_time), value = formatDuration(summary.drivingMillis))
                RowDivider(16.dp)
                GroupedRow(gs(R.string.gar_drives_and_stops), value = gs(R.string.gar_drives_stops, summary.drives.size, summary.stops))
                RowDivider(16.dp)
                GroupedRow(
                    gs(R.string.gar_fuel),
                    value = if (summary.fillUps == 0) gs(R.string.gar_no_fill_ups_logged) else formatMoney(summary.fuelCost),
                    subtitle = if (summary.fillUps == 0) null else gs(R.string.gar_fill_ups_l, summary.fillUps, "%.0f".format(summary.litres)),
                )
            }
        }
        item {
            GroupedSection {
                GroupedRow(gs(R.string.gar_share_a_summary), icon = Icons.Rounded.Share, iconColor = MaterialTheme.apple.blue, subtitle = gs(R.string.gar_a_picture_of_the_route_and_totals), showChevron = true, onClick = ::share)
                RowDivider()
                GroupedRow(gs(R.string.gar_delete_this_road_trip), icon = Icons.Outlined.Delete, iconColor = MaterialTheme.apple.red, titleColor = MaterialTheme.apple.red, subtitle = gs(R.string.gar_its_drives_stay), onClick = { confirmDelete = true })
            }
        }
        if (summary.drives.isNotEmpty()) {
            item {
                GroupedSection(header = gs(R.string.gar_drives_2)) {
                    summary.drives.forEachIndexed { index, trip ->
                        if (index > 0) RowDivider(16.dp)
                        GroupedRow(
                            "${formatShortDate(localDateOf(trip.startTime))}, ${formatTime(trip.startTime)}",
                            subtitle = formatDuration((trip.endTime ?: trip.startTime) - trip.startTime),
                            value = formatKm(trip.distanceMeters),
                            showChevron = true,
                            onClick = { onOpenTrip(trip.id) },
                        )
                    }
                }
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(gs(R.string.gar_delete_this_road_trip_2)) },
            text = { Text(gs(R.string.gar_only_the_grouping_is_removed_its_drives)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    vm.deleteRoadTrip(roadTrip.id)
                    onBack()
                }) { Text(gs(R.string.gar_delete), color = MaterialTheme.apple.red) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(gs(R.string.gar_cancel)) } },
        )
    }
}
