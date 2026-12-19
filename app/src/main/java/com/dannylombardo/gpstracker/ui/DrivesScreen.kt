package com.dannylombardo.gpstracker.ui

import com.dannylombardo.gpstracker.R
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.rounded.AddRoad
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.SwipeToDismissBoxState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.rememberScrollState
import com.dannylombardo.gpstracker.data.Car
import com.dannylombardo.gpstracker.data.Driver
import com.dannylombardo.gpstracker.tracking.BatteryOptimization
import com.dannylombardo.gpstracker.tracking.Permissions
import com.dannylombardo.gpstracker.data.Trip
import com.dannylombardo.gpstracker.data.WeeklySummary
import com.dannylombardo.gpstracker.ui.theme.LocalDesigns
import com.dannylombardo.gpstracker.ui.theme.WeekDesign
import com.dannylombardo.gpstracker.ui.theme.DriveRowDesign
import com.dannylombardo.gpstracker.ui.theme.HeroColors
import com.dannylombardo.gpstracker.ui.theme.apple
import com.dannylombardo.gpstracker.ui.theme.tabular
import kotlinx.coroutines.delay
import java.time.LocalDate

@Composable
internal fun DrivesScreen(viewModel: MainViewModel, listState: LazyListState, padding: PaddingValues) {
    val week by viewModel.week.collectAsStateWithLifecycle()
    val activeTrip by viewModel.activeTrip.collectAsStateWithLifecycle()
    val permissions by viewModel.permissions.collectAsStateWithLifecycle()
    val cars by viewModel.cars.collectAsStateWithLifecycle()
    val viewedCarId by viewModel.viewedCarId.collectAsStateWithLifecycle()
    val activeCar by viewModel.activeCar.collectAsStateWithLifecycle()
    val weekByCar by viewModel.weekByCar.collectAsStateWithLifecycle()
    val trips by viewModel.trips.collectAsStateWithLifecycle()
    val everyone by viewModel.everyoneWeek.collectAsStateWithLifecycle()
    val carBluetooth by viewModel.carBluetooth.collectAsStateWithLifecycle()
    val bluetoothTipDismissed by viewModel.bluetoothTipDismissed.collectAsStateWithLifecycle()
    val batteryTipDismissed by viewModel.batteryTipDismissed.collectAsStateWithLifecycle()
    val autoTrack by viewModel.autoTrack.collectAsStateWithLifecycle()
    // Car names only earn their space when several cars share one list.
    val showCarNames = cars.size > 1 && viewedCarId == null
    val carNames = cars.associate { it.id to it.name }
    val isCurrentWeek = viewModel.isCurrentWeek(week.weekStart)

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = padding.calculateTopPadding() + 8.dp,
            bottom = padding.calculateBottomPadding() + 24.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { ScreenHeader(stringResource(R.string.drv_drives), formatDayAndDate(System.currentTimeMillis())) }
        if (!permissions.canAutoTrack) {
            item { SetupCard(permissions, onChanged = viewModel::refresh) }
        } else if (autoTrack && !permissions.batteryUnrestricted && !batteryTipDismissed && activeTrip == null) {
            // Phone makers' power savers stop background apps, and drives silently stop being
            // detected. This matters more than the Bluetooth tip, so it goes first.
            item { BatteryTipCard(onDismiss = viewModel::dismissBatteryTip) }
        } else if (!permissions.bluetooth && carBluetooth && !bluetoothTipDismissed && activeTrip == null) {
            // Motion sensors can take a minute or two to notice a drive, so its start is lost.
            // Car Bluetooth starts the check the moment the phone connects, so offer it once.
            item { BluetoothTipCard(onChanged = viewModel::refresh, onDismiss = viewModel::dismissBluetoothTip) }
        }
        item {
            // First-week checklist; draws nothing once done or dismissed.
            if (permissions.canAutoTrack) SetupChecklistCard(viewModel, Modifier.padding(bottom = 12.dp))
            val trip = activeTrip
            if (trip != null) {
                LiveDriveCard(
                    trip = trip,
                    cars = cars,
                    car = cars.firstOrNull { it.id == trip.carId },
                    onPickCar = viewModel::setActiveCar,
                    onEndDrive = viewModel::endDrive,
                )
            } else {
                TrackingCard(
                    canAutoTrack = permissions.canAutoTrack,
                    cars = cars,
                    activeCar = activeCar,
                    onPickCar = viewModel::setActiveCar,
                    onStartDrive = viewModel::startDrive,
                )
            }
        }
        item {
            WeekCard(
                week = week,
                isCurrentWeek = isCurrentWeek,
                carSplit = weekByCar.takeIf { showCarNames },
                onPrevious = viewModel::previousWeek,
                onNext = viewModel::nextWeek,
                onDayClick = { index ->
                    val day = week.weekStart.plusDays(index.toLong())
                    if (day <= LocalDate.now()) viewModel.openDay(day)
                },
            )
        }
        val unanswered = week.trips.filter { it.isMine == null }
        if (unanswered.isNotEmpty()) {
            // Answer right here, one drive at a time, without opening each drive's page.
            item(key = "who-drove") {
                WhoDroveCard(
                    trip = unanswered.first(),
                    remaining = unanswered.size,
                    onAnswer = { driver -> viewModel.setDriver(unanswered.first().id, driver) },
                    onOpen = { viewModel.openTrip(unanswered.first().id) },
                    modifier = Modifier.animateItem(),
                )
            }
        }

        // Only worth a card when someone else actually drove; otherwise it repeats the week card.
        everyone?.takeIf { it.othersCount > 0 }?.let { all ->
            item(key = "everyone-title") {
                SectionTitle(
                    stringResource(R.string.drv_everyone_driving),
                    trailing = if (isCurrentWeek) stringResource(R.string.drv_this_week) else stringResource(R.string.drv_week_of, formatShortDate(week.weekStart)),
                )
            }
            item(key = "everyone") {
                EveryoneCard(
                    all,
                    showCars = cars.size > 1,
                    todayIndex = if (isCurrentWeek) LocalDate.now().dayOfWeek.value - 1 else null,
                )
            }
            item(key = "everyone-note") {
                Text(
                    stringResource(R.string.drv_everyone_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
        }

        val today = LocalDate.now()
        val todayTrips = trips.filter { localDateOf(it.startTime) == today }
        item(key = "today") { SectionTitle(stringResource(R.string.drv_today), action = stringResource(R.string.fuel_see_all), onAction = viewModel::openHistory) }
        if (todayTrips.isEmpty()) {
            item(key = "today-empty") { EmptyToday(hasOlderDrives = trips.isNotEmpty()) }
        } else {
            items(todayTrips, key = { "trip-${it.id}" }) { trip ->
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
        item(key = "add-trip") {
            Box(Modifier.fillMaxWidth().padding(top = 4.dp), contentAlignment = Alignment.Center) {
                TintedButton(
                    stringResource(R.string.drv_add_missed_trip),
                    onClick = { viewModel.openManualTrip() },
                    icon = Icons.Rounded.AddRoad,
                )
            }
        }
    }
}

/**
 * The headline card: the week's kilometres, a bar per day, and the rest of the week's figures.
 * This is the original design; the others picked in Theme & layout are in WeekDesigns.kt.
 */
@Composable
internal fun WeekCard(
    week: WeeklySummary,
    isCurrentWeek: Boolean,
    carSplit: List<Pair<Car, Double>>?,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onDayClick: (Int) -> Unit,
) {
    val design = LocalDesigns.current.week
    if (design != WeekDesign.Classic) {
        AltWeekCard(design, week, isCurrentWeek, carSplit, onPrevious, onNext, onDayClick)
        return
    }
    val onHero = HeroColors.content
    HeroCard(HeroColors.drive) {
        run {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        if (isCurrentWeek) stringResource(R.string.drv_this_week) else stringResource(R.string.drv_week_of, formatShortDate(week.weekStart)),
                        style = MaterialTheme.typography.titleMedium,
                        color = onHero,
                    )
                    Text(
                        "${formatShortDate(week.weekStart)} – ${formatShortDate(week.weekEnd)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = onHero.copy(alpha = 0.75f),
                    )
                }
                val arrowColors = IconButtonDefaults.iconButtonColors(
                    contentColor = onHero,
                    disabledContentColor = onHero.copy(alpha = 0.3f),
                )
                HeroArrow(Icons.Rounded.ChevronLeft, stringResource(R.string.drv_previous_week), enabled = true, onClick = onPrevious)
                HeroArrow(Icons.Rounded.ChevronRight, stringResource(R.string.drv_next_week), enabled = !isCurrentWeek, onClick = onNext)
            }

            CountingKm(week.distanceMeters, color = onHero, once = "week")

            val today = LocalDate.now()
            WeekBars(
                dailyMeters = week.dailyDistanceMeters,
                todayIndex = if (isCurrentWeek) today.dayOfWeek.value - 1 else null,
                barColor = onHero,
                trackColor = onHero.copy(alpha = 0.12f),
                labelColor = onHero.copy(alpha = 0.75f),
                onDayClick = onDayClick,
            )

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                HeroStat(stringResource(R.string.drv_drives), week.driveCount.toString(), onHero, Modifier.weight(1f))
                HeroStat(stringResource(R.string.drv_time), formatDuration(week.drivingMillis, zero = "0 min"), onHero, Modifier.weight(1f))
                HeroStat(stringResource(R.string.drv_avg_speed), formatSpeed(week.averageSpeedMetersPerSecond), onHero, Modifier.weight(1f))
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                HeroStat(stringResource(R.string.drv_top_speed), formatSpeed(week.topSpeedMetersPerSecond), onHero, Modifier.weight(1f))
                HeroStat(stringResource(R.string.drv_spent_on_fuel), formatMoney(week.moneySpent), onHero, Modifier.weight(1f))
                HeroStat(stringResource(R.string.drv_litres), formatLitres(week.litresBought), onHero, Modifier.weight(1f))
            }
            if (carSplit != null) CarSplit(carSplit, onHero)
            if (week.otherDriverCount > 0) {
                Text(
                    pluralStringResource(R.plurals.drv_driven_by_others, week.otherDriverCount, week.otherDriverCount),
                    style = MaterialTheme.typography.bodySmall,
                    color = onHero.copy(alpha = 0.75f),
                )
            }
        }
    }
}

/** How the week's kilometres split between cars: a stacked bar and each car's share. */
@Composable
internal fun CarSplit(split: List<Pair<Car, Double>>, onHero: Color) {
    val total = split.sumOf { it.second }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (total > 0) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(CircleShape)
                    .background(onHero.copy(alpha = 0.12f)),
            ) {
                split.forEachIndexed { index, (_, meters) ->
                    if (meters > 0) {
                        Box(
                            Modifier
                                .weight((meters / total).toFloat())
                                .fillMaxHeight()
                                .background(onHero.copy(alpha = carShadeAlpha(index))),
                        )
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            split.forEachIndexed { index, (car, meters) ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(8.dp).background(onHero.copy(alpha = carShadeAlpha(index)), CircleShape))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        "${car.name} ${formatKm(meters)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = onHero.copy(alpha = 0.9f),
                    )
                }
            }
        }
    }
}

/** Successive cars get lighter shades of the card's text colour. */
private fun carShadeAlpha(index: Int): Float = (0.95f - index * 0.25f).coerceAtLeast(0.3f)

/**
 * "Were you driving?" for the oldest unanswered drive, with the three answers as buttons, so
 * a few taps clear the lot. The next unanswered drive slides in after each answer.
 */
@Composable
private fun WhoDroveCard(
    trip: Trip,
    remaining: Int,
    onAnswer: (Driver) -> Unit,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    val answer: (Driver) -> Unit = {
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        onAnswer(it)
    }
    GlassCard(modifier = modifier, onClick = onOpen) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBadge(
                Icons.AutoMirrored.Rounded.HelpOutline,
                container = MaterialTheme.apple.orange,
                content = Color.White,
                size = 36.dp,
            )
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.drv_were_you_driving), style = MaterialTheme.typography.titleMedium)
                val end = trip.endTime ?: trip.startTime
                Text(
                    "${formatDayHeading(localDateOf(trip.startTime))} · ${formatTime(trip.startTime)} – ${formatTime(end)} · ${formatKm(trip.distanceMeters)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (remaining > 1) {
                Text(
                    stringResource(R.string.drv_one_of, remaining),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PrimaryButton(stringResource(R.string.drv_me), onClick = { answer(Driver.ME) }, modifier = Modifier.weight(1f))
            TintedButton(stringResource(R.string.drv_someone_else), onClick = { answer(Driver.SOMEONE_ELSE) }, modifier = Modifier.weight(1.4f))
            TintedButton(stringResource(R.string.drv_not_my_car), onClick = { answer(Driver.NOT_MY_CAR) }, modifier = Modifier.weight(1.3f))
        }
    }
}

/** A drive in a list, in the design picked in Theme & layout (the others are in RowDesigns.kt). */
@Composable
internal fun DriveRow(trip: Trip, carName: String?, viewModel: MainViewModel, onClick: () -> Unit) {
    when (val design = LocalDesigns.current.driveRow) {
        DriveRowDesign.Classic -> ClassicDriveRow(trip, carName, viewModel, onClick)
        else -> AltDriveRow(design, trip, carName, viewModel, onClick)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ClassicDriveRow(trip: Trip, carName: String?, viewModel: MainViewModel, onClick: () -> Unit) {
    val end = trip.endTime ?: trip.startTime
    val route by produceState<List<LatLon>?>(null, trip.id, trip.plannedRoute) { value = viewModel.routePreview(trip) }
    GlassCard(
        onClick = onClick,
        modifier = Modifier.alpha(if (trip.countsAsMine) 1f else 0.55f),
        contentPadding = PaddingValues(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .sharedElementBounds(driveMapKey(trip.id))
                    .size(64.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.apple.fill),
                contentAlignment = Alignment.Center,
            ) {
                val points = route
                if (points != null && points.size >= 2) {
                    RouteThumbnail(points, MaterialTheme.colorScheme.primary, Modifier.fillMaxSize())
                } else {
                    Icon(
                        Icons.Rounded.DirectionsCar,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                // Where it went, when the app knows the places ("Home → Work"); otherwise the times.
                val place = LocalDriveLabels.current[trip.id].takeIf { !trip.isManual }
                Text(
                    place ?: "${formatTime(trip.startTime)} – ${formatTime(end)}",
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    (if (trip.isManual) manualRouteLabel(trip) ?: stringResource(R.string.drv_added_by_hand) else
                        (if (place != null) "${formatTime(trip.startTime)} · " else "") +
                        stringResource(R.string.drv_row_duration_avg, formatDuration(end - trip.startTime), formatSpeed(trip.averageSpeedMetersPerSecond))) +
                        (carName?.let { " · $it" } ?: ""),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    when (val driver = trip.driver) {
                        null -> Pill(stringResource(R.string.drv_who_drove), MaterialTheme.apple.orange.copy(alpha = 0.16f), MaterialTheme.apple.orange)
                        Driver.SOMEONE_ELSE, Driver.NOT_MY_CAR ->
                            Pill(driver.label, MaterialTheme.colorScheme.surfaceContainerHighest, MaterialTheme.colorScheme.onSurfaceVariant)
                        Driver.ME -> Unit
                    }
                    if (trip.isManual) {
                        Pill(stringResource(R.string.drv_added_by_hand), MaterialTheme.apple.blue.copy(alpha = 0.14f), MaterialTheme.apple.blue)
                    }
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(kmNumber(trip.distanceMeters), style = MaterialTheme.typography.titleLarge.tabular())
                Text(distanceUnit(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** "Home → Costco" for a trip typed in by hand, with a two-way arrow for a round trip. */
internal fun manualRouteLabel(trip: Trip): String? {
    val from = trip.fromPlace ?: return null
    val to = trip.toPlace ?: return null
    return "$from ${if (trip.isRoundTrip) "⇄" else "→"} $to"
}

@Composable
internal fun Pill(text: String, container: Color, content: Color) {
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        color = content,
        modifier = Modifier
            .padding(top = 4.dp)
            .background(container, CircleShape)
            .padding(horizontal = 10.dp, vertical = 3.dp),
    )
}

@Composable
private fun EmptyToday(hasOlderDrives: Boolean) {
    EmptyState(
        title = stringResource(R.string.drv_no_drives_today),
        body = if (hasOlderDrives) stringResource(R.string.drv_today_empty_older)
        else stringResource(R.string.drv_today_empty),
    ) {
        IconBadge(
            Icons.Rounded.LocationOn,
            container = MaterialTheme.colorScheme.secondaryContainer,
            content = MaterialTheme.colorScheme.onSecondaryContainer,
            size = 64.dp,
        )
    }
}

/**
 * Swipe a drive or fill-up either way to move it to Recently deleted. The red backing with a
 * bin icon shows through as the row slides.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SwipeToBin(onBin: () -> Unit, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    // Plain remember, not the saved state rememberSwipeToDismissBoxState keeps: a list
    // brings saved state back when the same row returns, so after Undo the row would
    // come back still swiped and delete itself again. Past 40% of the row, so a sloppy
    // scroll doesn't throw anything away.
    val density = LocalDensity.current
    val state = remember {
        SwipeToDismissBoxState(SwipeToDismissBoxValue.Settled, density, positionalThreshold = { it * 0.4f })
    }
    val binned = state.currentValue != SwipeToDismissBoxValue.Settled
    LaunchedEffect(binned) { if (binned) onBin() }
    // A tick under your thumb the moment letting go would delete.
    val haptics = LocalHapticFeedback.current
    val armed = state.targetValue != SwipeToDismissBoxValue.Settled
    LaunchedEffect(armed) { if (armed) haptics.performHapticFeedback(HapticFeedbackType.LongPress) }
    SwipeToDismissBox(
        state = state,
        modifier = modifier,
        backgroundContent = {
            val swiping = state.dismissDirection != SwipeToDismissBoxValue.Settled
            val color by animateColorAsState(
                if (swiping) MaterialTheme.apple.red else Color.Transparent,
                label = "swipe",
            )
            Box(
                Modifier
                    .fillMaxSize()
                    .clip(MaterialTheme.shapes.medium)
                    .background(color)
                    .padding(horizontal = 24.dp),
                contentAlignment = if (state.dismissDirection == SwipeToDismissBoxValue.StartToEnd) {
                    Alignment.CenterStart
                } else {
                    Alignment.CenterEnd
                },
            ) {
                if (swiping) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Outlined.Delete, contentDescription = null, tint = Color.White)
                        Text(stringResource(R.string.drv_delete), style = MaterialTheme.typography.labelMedium, color = Color.White)
                    }
                }
            }
        },
    ) { content() }
}

/** Shown while a drive is being recorded, with a pulsing dot and the distance so far. */
@Composable
private fun LiveDriveCard(trip: Trip, cars: List<Car>, car: Car?, onPickCar: (Long) -> Unit, onEndDrive: () -> Unit) {
    val onHero = HeroColors.content
    val pulse = rememberInfiniteTransition(label = "recording")
    val dotAlpha by pulse.animateFloat(
        initialValue = 1f,
        targetValue = 0.25f,
        animationSpec = infiniteRepeatable(tween(800), RepeatMode.Reverse),
        label = "dot",
    )
    val now by produceState(System.currentTimeMillis()) {
        while (true) {
            delay(15_000)
            value = System.currentTimeMillis()
        }
    }
    HeroCard(HeroColors.live, watermark = Icons.Rounded.LocationOn) {
        run {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(10.dp).alpha(dotAlpha).background(Color(0xFFFF5A4E), CircleShape))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.drv_recording_drive), style = MaterialTheme.typography.titleMedium, color = onHero)
            }
            BigNumber(kmNumber(trip.distanceMeters), distanceUnit(), color = onHero)
            Text(
                stringResource(R.string.drv_recording_since, formatTime(trip.startTime), formatDuration(now - trip.startTime)),
                style = MaterialTheme.typography.bodyMedium,
                color = onHero.copy(alpha = 0.8f),
            )
            if (cars.size > 1) {
                ActiveCarPicker(stringResource(R.string.drv_car_in), cars, car, onPick = onPickCar, color = onHero, modifier = Modifier.offset(x = (-8).dp))
            }
            // The live dash: big speedometer, trip meter and speed trace.
            val garage: com.dannylombardo.gpstracker.ui.garage.GarageViewModel = androidx.lifecycle.viewmodel.compose.viewModel()
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PrimaryButton(
                    stringResource(R.string.drv_live_dash),
                    onClick = { garage.open(com.dannylombardo.gpstracker.ui.garage.GaragePage.Live) },
                    icon = Icons.Rounded.Speed,
                    container = onHero.copy(alpha = 0.2f),
                    content = onHero,
                    modifier = Modifier.weight(1f),
                )
                PrimaryButton(
                    stringResource(R.string.drv_end_drive),
                    onClick = onEndDrive,
                    icon = Icons.Rounded.Stop,
                    container = onHero,
                    content = HeroColors.live.last(),
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

/** Starting a drive by hand (and which car it goes to). The auto-detect switch lives in Settings. */
@Composable
private fun TrackingCard(
    canAutoTrack: Boolean,
    cars: List<Car>,
    activeCar: Car?,
    onPickCar: (Long) -> Unit,
    onStartDrive: () -> Unit,
) {
    GlassCard(Modifier.animateContentSize()) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            if (cars.size > 1) {
                ActiveCarPicker(stringResource(R.string.drv_drives_go_to), cars, activeCar, onPick = onPickCar, modifier = Modifier.offset(x = (-8).dp))
            }
            TintedButton(
                stringResource(R.string.drv_start_drive_now),
                onClick = onStartDrive,
                icon = Icons.Rounded.PlayArrow,
                enabled = canAutoTrack,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun BluetoothTipCard(onChanged: () -> Unit, onDismiss: () -> Unit) {
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        onChanged()
    }
    GlassCard(contentPadding = PaddingValues(20.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(stringResource(R.string.drv_bt_tip_title), style = MaterialTheme.typography.titleLarge)
            Text(
                stringResource(R.string.drv_bt_tip_text),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PrimaryButton(
                    stringResource(R.string.drv_allow),
                    onClick = { request.launch(Permissions.bluetoothPermissions) },
                    modifier = Modifier.weight(1f),
                )
                TintedButton(stringResource(R.string.drv_not_now), onClick = onDismiss, modifier = Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun BatteryTipCard(onDismiss: () -> Unit) {
    val context = LocalContext.current
    GlassCard(contentPadding = PaddingValues(20.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(stringResource(R.string.drv_battery_tip_title), style = MaterialTheme.typography.titleLarge)
            Text(
                stringResource(R.string.drv_battery_tip_text),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                // The answer is picked up when the app resumes (MainViewModel.refresh).
                PrimaryButton(
                    stringResource(R.string.drv_allow),
                    onClick = { BatteryOptimization.openExemptionScreen(context) },
                    modifier = Modifier.weight(1f),
                )
                TintedButton(stringResource(R.string.drv_not_now), onClick = onDismiss, modifier = Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun SetupCard(permissions: PermissionState, onChanged: () -> Unit) {
    val context = LocalContext.current
    val requestMany = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        onChanged()
    }
    val requestOne = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        onChanged()
    }
    val step = when {
        !permissions.location -> 1
        !permissions.activityRecognition -> 2
        else -> 3
    }

    GlassCard(contentPadding = PaddingValues(20.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(stringResource(R.string.drv_setup_title), style = MaterialTheme.typography.titleLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                repeat(3) { index ->
                    Box(
                        Modifier
                            .weight(1f)
                            .height(4.dp)
                            .background(
                                if (index < step) MaterialTheme.colorScheme.primary else MaterialTheme.apple.fill,
                                CircleShape,
                            ),
                    )
                }
            }
            val (explanation, action) = when (step) {
                1 -> stringResource(R.string.drv_setup_step1) to {
                    requestMany.launch(
                        arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
                    )
                }
                2 -> stringResource(R.string.drv_setup_step2) to {
                    val wanted = buildList {
                        add(Manifest.permission.ACTIVITY_RECOGNITION)
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            add(Manifest.permission.POST_NOTIFICATIONS)
                        }
                        // Optional: lets a drive start the moment the car's Bluetooth connects.
                        addAll(Permissions.bluetoothPermissions)
                    }
                    requestMany.launch(wanted.toTypedArray())
                }
                else -> stringResource(R.string.drv_setup_step3) to {
                    requestOne.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
                }
            }
            Text(explanation, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PrimaryButton(stringResource(R.string.drv_allow), onClick = action, modifier = Modifier.weight(1f))
                TintedButton(
                    stringResource(R.string.drv_open_settings),
                    onClick = {
                        context.startActivity(
                            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)),
                        )
                    },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}
