package com.dannylombardo.gpstracker.ui

import com.dannylombardo.gpstracker.R
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.LocalGasStation
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import com.dannylombardo.gpstracker.ui.theme.apple
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dannylombardo.gpstracker.data.DriveBin
import com.dannylombardo.gpstracker.data.FuelUp
import com.dannylombardo.gpstracker.data.Trip
import com.dannylombardo.gpstracker.data.WeeklySummary
import com.dannylombardo.gpstracker.ui.theme.tabular
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter

/**
 * Every past drive, a section per week with its kilometres, newest first. The two most
 * recent weeks start open; older ones fold away until tapped. [expanded] holds the weeks
 * opened or closed by hand, kept outside so it survives a visit to a drive's page.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AllDrivesScreen(
    viewModel: MainViewModel,
    listState: LazyListState,
    expanded: SnapshotStateMap<LocalDate, Boolean>,
    onBack: () -> Unit,
) {
    val history by viewModel.history.collectAsStateWithLifecycle()
    val binnedCount = binCount(viewModel)
    val cars by viewModel.cars.collectAsStateWithLifecycle()
    val viewedCarId by viewModel.viewedCarId.collectAsStateWithLifecycle()
    val showCarNames = cars.size > 1 && viewedCarId == null
    val carNames = cars.associate { it.id to it.name }
    val thisWeek = WeeklySummary.weekStartOf(LocalDate.now())
    val scrolled by listState.scrolledState()
    val search = rememberDriveSearch(viewModel)
    val allTrips by viewModel.trips.collectAsStateWithLifecycle()

    PageScaffold(
        title = stringResource(R.string.drv_history_all_drives),
        scrolled = scrolled,
        onBack = {
            search.onClear()
            onBack()
        },
        actions = {
            CarMenuButton(viewModel)
            BulkNotDrivingButton(if (search.isActive) search.results else allTrips)
            BinButton(binnedCount, onClick = viewModel::openBin)
        },
    ) { padding ->
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = padding.calculateTopPadding() + 4.dp,
                bottom = padding.calculateBottomPadding() + 32.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (history.isEmpty()) {
                item(key = "empty") {
                    ListEmptyState(
                        title = stringResource(R.string.drv_no_drives_yet),
                        body = stringResource(R.string.drv_history_drives_empty),
                        icon = { IconBadgeHistory() },
                    )
                }
            } else {
                item(key = "search") { DriveSearchBar(search) }
            }
            // While searching, the matching drives replace the week-by-week list.
            if (search.isActive) {
                driveSearchResults(search, viewModel, carNames, showCarNames)
                return@LazyColumn
            }
            history.forEach { week ->
                val start = week.weekStart
                val open = expanded[start] ?: (start >= thisWeek.minusWeeks(1))
                item(key = "week-$start") {
                    WeekHeader(
                        week = week,
                        title = weekTitle(start, thisWeek),
                        open = open,
                        onToggle = { expanded[start] = !open },
                        modifier = Modifier.animateItem(),
                    )
                }
                if (open) {
                    week.trips.groupBy { localDateOf(it.startTime) }.forEach { (day, trips) ->
                        item(key = "day-$day") { SectionHeader(formatDayHeading(day), Modifier.animateItem()) }
                        items(trips, key = { "trip-${it.id}" }) { trip ->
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
            }
            if (history.isNotEmpty()) {
                item(key = "hint") {
                    Text(
                        stringResource(R.string.drv_history_swipe_drive, DriveBin.KEEP_DAYS),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun weekTitle(start: LocalDate, thisWeek: LocalDate): String = when (start) {
    thisWeek -> stringResource(R.string.drv_this_week)
    thisWeek.minusWeeks(1) -> stringResource(R.string.drv_last_week)
    else -> "${formatShortDate(start)} – ${formatShortDate(start.plusDays(6))}"
}

/** A week's title and kilometres; tapping it folds the week's drives in or out. */
@Composable
private fun WeekHeader(
    week: WeeklySummary,
    title: String,
    open: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val drives = pluralStringResource(R.plurals.drv_drives_count, week.driveCount, week.driveCount)
    val others = if (week.otherDriverCount > 0) " · " + pluralStringResource(R.plurals.drv_by_someone_else, week.otherDriverCount, week.otherDriverCount) else ""
    FoldHeader(
        title = title,
        detail = "$drives · ${formatDuration(week.drivingMillis, zero = "0 min")}$others",
        value = kmNumber(week.distanceMeters),
        unit = distanceUnit(),
        open = open,
        onToggle = onToggle,
        modifier = modifier,
    )
}

/** A section title with its headline figure; tapping it folds the section in or out. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FoldHeader(
    title: String,
    detail: String,
    value: String,
    unit: String?,
    open: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val arrow by animateFloatAsState(if (open) 180f else 0f, label = "arrow")
    Row(
        modifier
            .fillMaxWidth()
            .padding(top = 12.dp)
            .clip(MaterialTheme.shapes.small)
            .clickable(onClick = onToggle)
            .padding(start = 4.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleLarge)
            Text(
                detail,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Row(verticalAlignment = Alignment.Bottom) {
            Text(value, style = MaterialTheme.typography.titleLarge.tabular())
            if (unit != null) {
                Text(
                    unit,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 3.dp, bottom = 2.dp),
                )
            }
        }
        Spacer(Modifier.width(6.dp))
        Box(
            Modifier.size(28.dp).background(MaterialTheme.apple.fill, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Rounded.ExpandMore,
                contentDescription = if (open) stringResource(R.string.drv_hide) else stringResource(R.string.drv_show),
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp).rotate(arrow),
            )
        }
    }
}

/** How many drives and fill-ups are waiting in Recently deleted. */
@Composable
private fun binCount(viewModel: MainViewModel): Int {
    val trips by viewModel.binnedTrips.collectAsStateWithLifecycle()
    val fuelUps by viewModel.binnedFuelUps.collectAsStateWithLifecycle()
    return trips.size + fuelUps.size
}

/** The top bar's way into Recently deleted, with a count when something's in it. */
@Composable
private fun BinButton(count: Int, onClick: () -> Unit) {
    GlassIconButton(Icons.Outlined.Delete, contentDescription = stringResource(R.string.drv_recently_deleted), onClick = onClick, badge = count)
}

/**
 * Every fill-up, a section per month with its cost, litres and count, newest first. This
 * month and last start open; older ones fold away until tapped. [expanded] holds the
 * months opened or closed by hand.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AllFillUpsScreen(
    viewModel: MainViewModel,
    listState: LazyListState,
    expanded: SnapshotStateMap<YearMonth, Boolean>,
    onBack: () -> Unit,
) {
    val months by viewModel.fuelHistory.collectAsStateWithLifecycle()
    val fuelUpStats by viewModel.fuelUpStats.collectAsStateWithLifecycle()
    val binnedCount = binCount(viewModel)
    val cars by viewModel.cars.collectAsStateWithLifecycle()
    val viewedCarId by viewModel.viewedCarId.collectAsStateWithLifecycle()
    val showCarNames = cars.size > 1 && viewedCarId == null
    val carNames = cars.associate { it.id to it.name }
    val thisMonth = YearMonth.now()
    val monthFormat = remember { DateTimeFormatter.ofPattern("MMMM yyyy") }
    val scrolled by listState.scrolledState()

    PageScaffold(
        title = stringResource(R.string.drv_history_all_fillups),
        scrolled = scrolled,
        onBack = onBack,
        actions = {
            CarMenuButton(viewModel)
            BinButton(binnedCount, onClick = viewModel::openBin)
        },
    ) { padding ->
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = padding.calculateTopPadding() + 4.dp,
                bottom = padding.calculateBottomPadding() + 32.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (months.isEmpty()) {
                item(key = "empty") {
                    ListEmptyState(
                        title = stringResource(R.string.drv_no_fillups_yet),
                        body = stringResource(R.string.drv_history_fillups_empty),
                        icon = {
                            IconBadge(
                                Icons.Rounded.LocalGasStation,
                                container = MaterialTheme.colorScheme.tertiaryContainer,
                                content = MaterialTheme.colorScheme.onTertiaryContainer,
                                size = 64.dp,
                            )
                        },
                    )
                }
            }
            months.forEach { month ->
                val open = expanded[month.month] ?: (month.month >= thisMonth.minusMonths(1))
                item(key = "month-${month.month}") {
                    val count = month.fuelUps.size
                    FoldHeader(
                        title = when (month.month) {
                            thisMonth -> stringResource(R.string.drv_this_month)
                            thisMonth.minusMonths(1) -> stringResource(R.string.drv_last_month)
                            else -> month.month.format(monthFormat)
                        },
                        detail = pluralStringResource(R.plurals.drv_fillups_count, count, count) + " · ${formatLitres(month.litres)}",
                        value = formatMoney(month.cost),
                        unit = null,
                        open = open,
                        onToggle = { expanded[month.month] = !open },
                        modifier = Modifier.animateItem(),
                    )
                }
                if (open) {
                    items(month.fuelUps, key = { "fuel-${it.id}" }) { fuelUp ->
                        SwipeToBin(onBin = { viewModel.moveFuelUpToBin(fuelUp.id) }, modifier = Modifier.animateItem()) {
                            FuelUpRow(
                                fuelUp,
                                fuelUpStats[fuelUp.id],
                                carName = fuelUp.carId?.let { carNames[it] }.takeIf { showCarNames },
                                onClick = { viewModel.openFuelUp(fuelUp) },
                            )
                        }
                    }
                }
            }
            if (months.isNotEmpty()) {
                item(key = "hint") {
                    Text(
                        stringResource(R.string.drv_history_swipe_fillup, DriveBin.KEEP_DAYS),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    )
                }
            }
        }
    }
}

/** Drives and fill-ups deleted in the last 30 days, each with how long it has left, ready to restore or delete for good. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RecentlyDeletedScreen(viewModel: MainViewModel, onBack: () -> Unit) {
    val binned by viewModel.binnedTrips.collectAsStateWithLifecycle()
    val binnedFuelUps by viewModel.binnedFuelUps.collectAsStateWithLifecycle()
    val cars by viewModel.cars.collectAsStateWithLifecycle()
    val carNames = cars.associate { it.id to it.name }
    val total = binned.size + binnedFuelUps.size
    var deleting by remember { mutableStateOf<Trip?>(null) }
    var deletingFuelUp by remember { mutableStateOf<FuelUp?>(null) }
    var emptying by remember { mutableStateOf(false) }
    val now = System.currentTimeMillis()
    val binList = rememberLazyListState()
    val scrolled by binList.scrolledState()

    PageScaffold(
        title = stringResource(R.string.drv_recently_deleted),
        scrolled = scrolled,
        onBack = onBack,
        actions = {
            if (total > 0) GlassTextButton(stringResource(R.string.drv_empty), onClick = { emptying = true }, color = MaterialTheme.apple.red)
        },
    ) { padding ->
        LazyColumn(
            state = binList,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = padding.calculateTopPadding() + 4.dp,
                bottom = padding.calculateBottomPadding() + 32.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "about") {
                Text(
                    stringResource(R.string.drv_bin_note, DriveBin.KEEP_DAYS),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (total == 0) {
                item(key = "empty") {
                    ListEmptyState(
                        title = stringResource(R.string.drv_bin_empty_title),
                        body = stringResource(R.string.drv_bin_empty_body),
                        icon = {
                            IconBadge(
                                Icons.Outlined.Delete,
                                container = MaterialTheme.colorScheme.secondaryContainer,
                                content = MaterialTheme.colorScheme.onSecondaryContainer,
                                size = 64.dp,
                            )
                        },
                    )
                }
            }
            if (binned.isNotEmpty() && binnedFuelUps.isNotEmpty()) item(key = "drives") { SectionHeader("Drives") }
            items(binned, key = { "binned-${it.id}" }) { trip ->
                Column(Modifier.animateItem(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    DriveRow(
                        trip,
                        carName = trip.carId?.let { carNames[it] }.takeIf { cars.size > 1 },
                        viewModel = viewModel,
                        onClick = { viewModel.openTrip(trip.id) },
                    )
                    BinActions(
                        label = formatDayAndDate(trip.startTime),
                        daysLeft = DriveBin.daysLeft(trip.deletedAt ?: now, now),
                        onRestore = { viewModel.restoreTrip(trip.id) },
                        onDelete = { deleting = trip },
                    )
                }
            }
            if (binnedFuelUps.isNotEmpty()) {
                if (binned.isNotEmpty()) item(key = "fill-ups") { SectionHeader("Fill-ups") }
                items(binnedFuelUps, key = { "binned-fuel-${it.id}" }) { fuelUp ->
                    Column(Modifier.animateItem(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        FuelUpRow(
                            fuelUp,
                            stats = null,
                            carName = fuelUp.carId?.let { carNames[it] }.takeIf { cars.size > 1 },
                            onClick = null,
                        )
                        BinActions(
                            label = null,
                            daysLeft = DriveBin.daysLeft(fuelUp.deletedAt ?: now, now),
                            onRestore = { viewModel.restoreFuelUp(fuelUp.id) },
                            onDelete = { deletingFuelUp = fuelUp },
                        )
                    }
                }
            }
        }
    }

    deleting?.let { trip ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            icon = { Icon(Icons.Outlined.DeleteForever, contentDescription = null) },
            title = { Text(stringResource(R.string.drv_delete_for_good_question)) },
            text = { Text(stringResource(R.string.drv_bin_delete_drive, formatKm(trip.distanceMeters))) },
            confirmButton = {
                TextButton(onClick = {
                    deleting = null
                    viewModel.deleteTripForever(trip.id)
                }) { Text(stringResource(R.string.drv_delete), color = MaterialTheme.apple.red) }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text(stringResource(R.string.drv_cancel)) } },
        )
    }

    deletingFuelUp?.let { fuelUp ->
        AlertDialog(
            onDismissRequest = { deletingFuelUp = null },
            icon = { Icon(Icons.Outlined.DeleteForever, contentDescription = null) },
            title = { Text(stringResource(R.string.drv_delete_for_good_question)) },
            text = { Text(stringResource(R.string.drv_bin_delete_fillup, formatMoney(fuelUp.totalCost))) },
            confirmButton = {
                TextButton(onClick = {
                    deletingFuelUp = null
                    viewModel.deleteFuelUpForever(fuelUp.id)
                }) { Text(stringResource(R.string.drv_delete), color = MaterialTheme.apple.red) }
            },
            dismissButton = { TextButton(onClick = { deletingFuelUp = null }) { Text(stringResource(R.string.drv_cancel)) } },
        )
    }

    if (emptying) {
        AlertDialog(
            onDismissRequest = { emptying = false },
            icon = { Icon(Icons.Outlined.DeleteForever, contentDescription = null) },
            title = { Text(stringResource(R.string.drv_bin_empty_question)) },
            text = {
                val parts = listOfNotNull(
                    binned.size.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.drv_drives_count, it, it) },
                    binnedFuelUps.size.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.drv_fillups_count, it, it) },
                )
                Text(stringResource(R.string.drv_bin_will_delete, parts.joinToString(stringResource(R.string.drv_and_joiner))))
            },
            confirmButton = {
                TextButton(onClick = {
                    emptying = false
                    viewModel.emptyBin()
                }) { Text(stringResource(R.string.drv_empty), color = MaterialTheme.apple.red) }
            },
            dismissButton = { TextButton(onClick = { emptying = false }) { Text(stringResource(R.string.drv_cancel)) } },
        )
    }
}

/** Under a binned item: when it's from, how long it has left, and the buttons to restore or delete it for good. */
@Composable
private fun BinActions(label: String?, daysLeft: Int, onRestore: () -> Unit, onDelete: () -> Unit) {
    Row(Modifier.padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        val left = pluralStringResource(R.plurals.drv_bin_days_left, daysLeft, daysLeft)
        Text(
            label?.let { "$it · $left" } ?: left,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        TintedButton(stringResource(R.string.drv_restore), onClick = onRestore, icon = Icons.Rounded.Restore, modifier = Modifier.heightIn(min = 38.dp))
        Spacer(Modifier.width(8.dp))
        GlassIconButton(
            Icons.Outlined.DeleteForever,
            contentDescription = stringResource(R.string.drv_delete_for_good),
            onClick = onDelete,
            tint = MaterialTheme.apple.red,
            size = 38.dp,
            iconSize = 20.dp,
        )
    }
}

@Composable
private fun IconBadgeHistory() {
    IconBadge(
        Icons.Rounded.History,
        container = MaterialTheme.colorScheme.secondaryContainer,
        content = MaterialTheme.colorScheme.onSecondaryContainer,
        size = 64.dp,
    )
}

@Composable
private fun ListEmptyState(title: String, body: String, icon: @Composable () -> Unit) {
    EmptyState(title = title, body = body, icon = icon)
}
