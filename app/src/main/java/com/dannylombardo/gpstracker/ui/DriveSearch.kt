package com.dannylombardo.gpstracker.ui

import com.dannylombardo.gpstracker.R
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.dannylombardo.gpstracker.data.Car
import com.dannylombardo.gpstracker.data.DriveFilter
import com.dannylombardo.gpstracker.data.Trip
import com.dannylombardo.gpstracker.ui.theme.apple
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

/**
 * Holds the All drives search. It lives with the activity rather than the page, so the
 * search is still there after opening one of the drives it found and coming back.
 */
class DriveSearchViewModel : ViewModel() {
    private val _filter = MutableStateFlow(DriveFilter.NONE)
    val filter: StateFlow<DriveFilter> = _filter.asStateFlow()

    fun update(filter: DriveFilter) {
        _filter.value = filter
    }

    fun clear() {
        _filter.value = DriveFilter.NONE
    }
}

/** The search as the All drives page uses it: what's picked, the drives it found, and how to change it. */
internal class DriveSearch(
    val filter: DriveFilter,
    val results: List<Trip>,
    val cars: List<Car>,
    /** Car chips only make sense when the page lists every car's drives. */
    val showCars: Boolean,
    val onChange: (DriveFilter) -> Unit,
    val onClear: () -> Unit,
) {
    val isActive: Boolean get() = filter.isActive
}

/**
 * The search for the All drives page. While a search is on, Back clears it before leaving
 * the page. [viewModel]'s drives are already narrowed to the car picked in the top bar.
 */
@Composable
internal fun rememberDriveSearch(viewModel: MainViewModel): DriveSearch {
    val search: DriveSearchViewModel = viewModel()
    val picked by search.filter.collectAsStateWithLifecycle()
    val trips by viewModel.trips.collectAsStateWithLifecycle()
    val cars by viewModel.cars.collectAsStateWithLifecycle()
    val viewedCarId by viewModel.viewedCarId.collectAsStateWithLifecycle()
    val labels = LocalDriveLabels.current
    val showCars = cars.size > 1 && viewedCarId == null
    // A car chip picked earlier means nothing once the top bar shows a single car.
    val filter = if (showCars) picked else picked.copy(carId = null)
    val results = remember(trips, labels, cars, filter) {
        filter.apply(trips, labels, cars.associate { it.id to it.name }, ZoneId.systemDefault())
    }
    BackHandler(enabled = filter.isActive) { search.clear() }
    return DriveSearch(filter, results, cars, showCars, search::update, search::clear)
}

/** A search field and a row of filter chips: dates, purpose, car, and a way to clear them all. */
@Composable
internal fun DriveSearchBar(search: DriveSearch, modifier: Modifier = Modifier) {
    val filter = search.filter
    val keyboard = LocalSoftwareKeyboardController.current
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            Modifier
                .fillMaxWidth()
                .height(48.dp)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh, CircleShape)
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.Search, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                val style = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface)
                if (filter.query.isEmpty()) {
                    Text(stringResource(R.string.drv_search_hint), style = style.copy(color = MaterialTheme.apple.tertiaryLabel))
                }
                BasicTextField(
                    value = filter.query,
                    onValueChange = { search.onChange(filter.copy(query = it)) },
                    singleLine = true,
                    textStyle = style,
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (filter.query.isNotEmpty()) {
                Icon(
                    Icons.Rounded.Cancel,
                    contentDescription = stringResource(R.string.drv_search_clear_text),
                    tint = MaterialTheme.apple.tertiaryLabel,
                    modifier = Modifier.size(20.dp).clip(CircleShape).clickable { search.onChange(filter.copy(query = "")) },
                )
            }
        }
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (search.isActive) {
                Capsule(stringResource(R.string.drv_clear), selected = false, onClick = search.onClear, icon = Icons.Rounded.Close)
            }
            DateChip(filter, onChange = search.onChange)
            DriveFilter.PurposeFilter.entries.filter { it != DriveFilter.PurposeFilter.ANY }.forEach { purpose ->
                val on = filter.purpose == purpose
                Capsule(
                    purpose.label,
                    selected = on,
                    onClick = { search.onChange(filter.copy(purpose = if (on) DriveFilter.PurposeFilter.ANY else purpose)) },
                )
            }
            if (search.showCars) {
                search.cars.forEach { car ->
                    val on = filter.carId == car.id
                    Capsule(
                        car.name,
                        selected = on,
                        onClick = { search.onChange(filter.copy(carId = if (on) null else car.id)) },
                        icon = Icons.Rounded.DirectionsCar,
                    )
                }
            }
        }
    }
}

/** The dates chip: a menu of ready-made ranges, or any two days picked on a calendar. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DateChip(filter: DriveFilter, onChange: (DriveFilter) -> Unit) {
    var menuOpen by remember { mutableStateOf(false) }
    var pickerOpen by remember { mutableStateOf(false) }
    val today = LocalDate.now()
    val picked = filter.from != null || filter.to != null
    val label = when {
        !picked -> stringResource(R.string.drv_search_any_time)
        else -> DriveFilter.DateRange.of(filter.from, filter.to, today)?.label ?: dateSpanLabel(filter.from, filter.to)
    }
    Box {
        Capsule(label, selected = picked, onClick = { menuOpen = true }, icon = Icons.Rounded.CalendarMonth)
        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.drv_search_any_time)) },
                onClick = {
                    menuOpen = false
                    onChange(filter.copy(from = null, to = null))
                },
            )
            DriveFilter.DateRange.entries.forEach { range ->
                DropdownMenuItem(
                    text = { Text(range.label) },
                    onClick = {
                        menuOpen = false
                        val (from, to) = range.days(today)
                        onChange(filter.copy(from = from, to = to))
                    },
                )
            }
            DropdownMenuItem(
                text = { Text(stringResource(R.string.drv_search_pick_dates)) },
                onClick = {
                    menuOpen = false
                    pickerOpen = true
                },
            )
        }
    }
    if (pickerOpen) {
        // The picker works in UTC midnights; turn them straight into calendar days.
        fun utcMillis(day: LocalDate?) = day?.atStartOfDay(ZoneOffset.UTC)?.toInstant()?.toEpochMilli()
        fun dayOf(millis: Long?) = millis?.let { Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate() }
        val state = rememberDateRangePickerState(
            initialSelectedStartDateMillis = utcMillis(filter.from),
            initialSelectedEndDateMillis = utcMillis(filter.to),
        )
        DatePickerDialog(
            onDismissRequest = { pickerOpen = false },
            confirmButton = {
                TextButton(
                    enabled = state.selectedStartDateMillis != null,
                    onClick = {
                        pickerOpen = false
                        val from = dayOf(state.selectedStartDateMillis)
                        // One day tapped means just that day.
                        val to = dayOf(state.selectedEndDateMillis) ?: from
                        onChange(filter.copy(from = from, to = to))
                    },
                ) { Text(stringResource(R.string.drv_show)) }
            },
            dismissButton = { TextButton(onClick = { pickerOpen = false }) { Text(stringResource(R.string.drv_cancel)) } },
        ) {
            DateRangePicker(state = state, modifier = Modifier.weight(1f))
        }
    }
}

/** "Dec 1, 2026 – Dec 5, 2026", or one side open: "From Dec 1, 2026". */
@Composable
private fun dateSpanLabel(from: LocalDate?, to: LocalDate?): String = when {
    from != null && to != null && from == to -> formatShortDate(from)
    from != null && to != null -> "${formatShortDate(from)} – ${formatShortDate(to)}"
    from != null -> stringResource(R.string.drv_search_from, formatShortDate(from))
    to != null -> stringResource(R.string.drv_search_until, formatShortDate(to))
    else -> stringResource(R.string.drv_search_any_time)
}

/**
 * The drives the search found, newest first under a heading per day, with how many and how
 * far. Rows work as anywhere else: tap to open, swipe to delete.
 */
internal fun LazyListScope.driveSearchResults(
    search: DriveSearch,
    viewModel: MainViewModel,
    carNames: Map<Long, String>,
    showCarNames: Boolean,
) {
    val found = search.results
    item(key = "search-summary") {
        val drives = pluralStringResource(R.plurals.drv_drives_count, found.size, found.size)
        Text(
            "$drives · ${formatKm(found.sumOf { it.distanceMeters })}",
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(start = 4.dp, top = 4.dp).animateItem(),
        )
    }
    if (found.isEmpty()) {
        item(key = "search-empty") {
            Column(
                Modifier.fillMaxWidth().padding(vertical = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                IconBadge(
                    Icons.Rounded.SearchOff,
                    container = MaterialTheme.colorScheme.secondaryContainer,
                    content = MaterialTheme.colorScheme.onSecondaryContainer,
                    size = 64.dp,
                )
                Text(stringResource(R.string.drv_search_none), style = MaterialTheme.typography.titleMedium)
                Text(
                    stringResource(R.string.drv_search_try_other),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                TintedButton(stringResource(R.string.drv_search_clear), onClick = search.onClear, icon = Icons.Rounded.Close)
            }
        }
        return
    }
    found.groupBy { localDateOf(it.startTime) }.forEach { (day, trips) ->
        item(key = "search-day-$day") { SectionHeader(formatDayHeading(day), Modifier.animateItem()) }
        items(trips, key = { "search-trip-${it.id}" }) { trip ->
            SwipeToBin(onBin = { viewModel.moveToBin(trip.id) }, modifier = Modifier.animateItem()) {
                DriveRow(
                    trip,
                    carName = trip.carId?.let { carNames[it] }.takeIf { showCarNames },
                    viewModel = viewModel,
                    onClick = { viewModel.openTrip(trip.id) },
                )
            }
        }
    }
}
