package com.dannylombardo.gpstracker.ui

import com.dannylombardo.gpstracker.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.dannylombardo.gpstracker.data.FuelEconomy
import com.dannylombardo.gpstracker.trips.Place
import com.dannylombardo.gpstracker.trips.PlannedRoute
import com.dannylombardo.gpstracker.trips.TripCost
import com.dannylombardo.gpstracker.ui.theme.apple
import com.dannylombardo.gpstracker.ui.theme.tabular
import kotlinx.coroutines.delay

/**
 * The Fuel tab's stringResource(R.string.fuel_trip_cost_title) button and its sheet: search a destination, and
 * the road distance from where the car is parked is priced at this car's real L/100km and
 * the last price paid. Uses the same place search and router as trips added by hand.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TripCostEntry(viewModel: MainViewModel, economy: FuelEconomy.Summary?, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    Box(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        TintedButton(stringResource(R.string.fuel_trip_cost_title), onClick = { open = true }, icon = Icons.Rounded.Route)
    }
    if (!open) return
    val context = LocalContext.current
    val from by produceState<Place?>(null) { value = lastParkedPlace(context) }
    val litresPer100Km = economy?.averageLitresPer100Km
    val price = economy?.fuelUps?.maxByOrNull { it.time }?.pricePerLitre?.takeIf { it > 0 }
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<Place>?>(emptyList()) }
    var searching by remember { mutableStateOf(false) }
    var destination by remember { mutableStateOf<Place?>(null) }
    var roundTrip by remember { mutableStateOf(false) }
    var route by remember { mutableStateOf<PlannedRoute?>(null) }
    var routeFailed by remember { mutableStateOf(false) }

    // Search a moment after typing stops, so each keystroke isn't a request.
    LaunchedEffect(query) {
        if (destination != null || query.trim().length < 3) {
            results = emptyList()
            return@LaunchedEffect
        }
        delay(450)
        searching = true
        results = viewModel.searchPlaces(query.trim())
        searching = false
    }
    LaunchedEffect(destination, from) {
        route = null
        routeFailed = false
        val to = destination ?: return@LaunchedEffect
        val start = from ?: return@LaunchedEffect
        route = viewModel.planRoute(start, to)
        routeFailed = route == null
    }

    ModalBottomSheet(onDismissRequest = { open = false }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.fuel_trip_cost_title), style = MaterialTheme.typography.titleLarge)
            when {
                litresPer100Km == null || price == null -> Note(
                    stringResource(R.string.fuel_trip_cost_needs),
                )
                else -> {
                    OutlinedTextField(
                        value = query,
                        onValueChange = {
                            query = it
                            destination = null
                        },
                        label = { Text(stringResource(R.string.fuel_trip_cost_where)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    val picked = destination
                    val found = results
                    when {
                        picked == null && searching -> CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                        picked == null && found == null -> Note(stringResource(R.string.fuel_trip_cost_search_failed))
                        picked == null && found != null -> if (found.isNotEmpty()) {
                            GroupedSection(footer = stringResource(R.string.fuel_trip_cost_search_by)) {
                                found.take(5).forEachIndexed { index, place ->
                                    if (index > 0) RowDivider()
                                    GroupedRow(
                                        place.name,
                                        icon = Icons.Rounded.Place,
                                        subtitle = place.detail,
                                        onClick = {
                                            destination = place
                                            query = place.name
                                        },
                                    )
                                }
                            }
                        }
                        from == null -> Note(stringResource(R.string.fuel_trip_cost_no_start))
                        routeFailed -> Note(stringResource(R.string.fuel_trip_cost_route_failed))
                        route == null -> CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                        else -> {
                            val planned = route!!
                            val estimate = TripCost.estimate(planned.distanceMeters, planned.durationMillis, litresPer100Km, price, roundTrip)
                            SegmentedControl(
                                options = listOf(stringResource(R.string.fuel_trip_cost_one_way), stringResource(R.string.fuel_trip_cost_round_trip)),
                                selected = if (roundTrip) 1 else 0,
                                onSelect = { roundTrip = it == 1 },
                            )
                            if (estimate != null) {
                                GlassCard {
                                    Text(formatMoney(estimate.cost), style = MaterialTheme.typography.displaySmall.tabular())
                                    Text(
                                        stringResource(R.string.fuel_trip_cost_summary, formatKm(estimate.distanceMeters), formatDuration(estimate.durationMillis), formatLitres(estimate.litres)),
                                        style = MaterialTheme.typography.bodyLarge,
                                    )
                                    Text(
                                        stringResource(R.string.fuel_trip_cost_basis, formatConsumption(litresPer100Km), formatPricePerLitre(price)),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(top = 8.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Note(text: String) {
    Row {
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
