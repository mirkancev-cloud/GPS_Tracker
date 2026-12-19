package com.dannylombardo.gpstracker.ui.garage

import com.dannylombardo.gpstracker.R
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Eco
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.LocalGasStation
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.Work
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dannylombardo.gpstracker.garage.AutoBackup
import com.dannylombardo.gpstracker.garage.AutoBackupPlan
import com.dannylombardo.gpstracker.garage.AccountantPack
import com.dannylombardo.gpstracker.garage.PdfReport
import com.dannylombardo.gpstracker.garage.PlaceKind
import com.dannylombardo.gpstracker.garage.Places
import com.dannylombardo.gpstracker.garage.Records
import com.dannylombardo.gpstracker.ui.GlassCard
import com.dannylombardo.gpstracker.ui.GroupedRow
import com.dannylombardo.gpstracker.ui.GroupedSection
import com.dannylombardo.gpstracker.ui.RowDivider
import com.dannylombardo.gpstracker.ui.SectionTitle
import com.dannylombardo.gpstracker.ui.SegmentedControl
import com.dannylombardo.gpstracker.ui.formatDuration
import com.dannylombardo.gpstracker.ui.formatShortDate
import com.dannylombardo.gpstracker.ui.formatTime
import com.dannylombardo.gpstracker.ui.localDateOf
import com.dannylombardo.gpstracker.ui.formatSpeed
import com.dannylombardo.gpstracker.ui.kmNumber
import com.dannylombardo.gpstracker.ui.theme.apple
import java.time.LocalDate
import java.time.YearMonth

/** Personal bests and badges. */
@Composable
internal fun RecordsScreen(vm: GarageViewModel, onBack: () -> Unit, onOpenTrip: (Long) -> Unit) {
    val bests by vm.bests.collectAsStateWithLifecycle()
    val badges by vm.badges.collectAsStateWithLifecycle()
    val b = bests
    ReviewOnNewRecord(b)
    GarageList(title = gs(R.string.gar_hall_of_fame), subtitle = gs(R.string.gar_records_and_badges), onBack = onBack) {
        if (b != null) {
            item {
                GlassCard {
                    Row {
                        Figure(gs(R.string.gar_total), "${kmNumber(b.totalMeters)} km", Modifier.weight(1f))
                        Figure(gs(R.string.gar_drives_2), b.driveCount.toString(), Modifier.weight(1f))
                        Figure(gs(R.string.gar_seat_time), formatDuration(b.totalMillis, zero = "0 min"), Modifier.weight(1f))
                    }
                }
            }
            item {
                GroupedSection(
                    header = gs(R.string.gar_personal_bests),
                    footer = gs(R.string.gar_0_100_and_80_120_times_are),
                ) {
                    RecordRow(Icons.Rounded.Speed, MaterialTheme.apple.red, gs(R.string.gar_top_speed), b.topSpeed?.let { formatSpeed(it.value) }, b.topSpeed, onOpenTrip)
                    RowDivider()
                    RecordRow(Icons.Rounded.Timer, MaterialTheme.colorScheme.primary, "0-100 km/h", b.best0to100?.let { formatSeconds(it.value) }, b.best0to100, onOpenTrip)
                    RowDivider()
                    RecordRow(Icons.Rounded.Timer, MaterialTheme.apple.indigo, "80-120 km/h", b.best80to120?.let { formatSeconds(it.value) }, b.best80to120, onOpenTrip)
                    RowDivider()
                    RecordRow(Icons.Rounded.Route, MaterialTheme.apple.blue, gs(R.string.gar_longest_drive), b.longestDrive?.let { "${kmNumber(it.value)} km" }, b.longestDrive, onOpenTrip)
                    RowDivider()
                    RecordRow(Icons.Rounded.DirectionsCar, MaterialTheme.apple.teal, gs(R.string.gar_longest_time), b.longestTime?.let { formatDuration(it.value) }, b.longestTime, onOpenTrip)
                    RowDivider()
                    RecordRow(Icons.Rounded.LocalFireDepartment, MaterialTheme.apple.orange, gs(R.string.gar_most_in_a_day), b.mostKmInADay?.let { "${kmNumber(it.value)} km" }, b.mostKmInADay, onOpenTrip)
                    RowDivider()
                    RecordRow(Icons.Rounded.Eco, MaterialTheme.apple.green, gs(R.string.gar_smoothest_drive), b.bestScore?.let { "${it.value} / 100" }, b.bestScore, onOpenTrip)
                    RowDivider()
                    GroupedRow(
                        title = gs(R.string.gar_daily_streak),
                        icon = Icons.Rounded.Flag,
                        iconColor = MaterialTheme.apple.yellow,
                        subtitle = gq(R.plurals.gar_best_ever_days, b.longestStreakDays, b.longestStreakDays),
                        value = gq(R.plurals.gar_days, b.currentStreakDays, b.currentStreakDays),
                    )
                }
            }
        }
        item { SectionTitle(gs(R.string.gar_badges), trailing = gs(R.string.gar_of_2, badges.count { it.unlocked }, badges.size)) }
        items(badges.chunked(2)) { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                pair.forEach { BadgeCard(it, Modifier.weight(1f)) }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun RecordRow(
    icon: ImageVector,
    color: androidx.compose.ui.graphics.Color,
    title: String,
    value: String?,
    record: Records.Record<*>?,
    onOpenTrip: (Long) -> Unit,
) {
    GroupedRow(
        title = title,
        icon = icon,
        iconColor = color,
        subtitle = record?.let { shortDate(it.time) } ?: gs(R.string.gar_not_yet),
        value = value ?: "–",
        showChevron = record?.tripId != null,
        onClick = record?.tripId?.let { id -> { onOpenTrip(id) } },
    )
}

@Composable
internal fun BadgeCard(badge: Records.Badge, modifier: Modifier) {
    val color = when (badge.icon) {
        Records.BadgeIcon.SPEED, Records.BadgeIcon.FIRE -> MaterialTheme.apple.red
        Records.BadgeIcon.MOON -> MaterialTheme.apple.indigo
        Records.BadgeIcon.SUN, Records.BadgeIcon.TROPHY -> MaterialTheme.apple.yellow
        Records.BadgeIcon.LEAF -> MaterialTheme.apple.green
        Records.BadgeIcon.FUEL, Records.BadgeIcon.WRENCH -> MaterialTheme.apple.orange
        Records.BadgeIcon.GLOBE, Records.BadgeIcon.TIMER -> MaterialTheme.apple.teal
        else -> MaterialTheme.apple.blue
    }
    val icon = when (badge.icon) {
        Records.BadgeIcon.FLAG -> Icons.Rounded.Flag
        Records.BadgeIcon.ROAD -> Icons.Rounded.Route
        Records.BadgeIcon.SPEED -> Icons.Rounded.Speed
        Records.BadgeIcon.MOON -> Icons.Rounded.Bedtime
        Records.BadgeIcon.SUN -> Icons.Rounded.WbSunny
        Records.BadgeIcon.LEAF -> Icons.Rounded.Eco
        Records.BadgeIcon.FIRE -> Icons.Rounded.LocalFireDepartment
        Records.BadgeIcon.FUEL -> Icons.Rounded.LocalGasStation
        Records.BadgeIcon.WRENCH -> Icons.Rounded.Build
        Records.BadgeIcon.TROPHY -> Icons.Rounded.EmojiEvents
        Records.BadgeIcon.TIMER -> Icons.Rounded.Timer
        Records.BadgeIcon.GLOBE -> Icons.Rounded.Public
    }
    GlassCard(modifier = modifier) {
        Column(Modifier.alpha(if (badge.unlocked) 1f else 0.55f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            ProgressRing(badge.progress, color, size = 54.dp, thickness = 5.dp) {
                androidx.compose.material3.Icon(icon, contentDescription = null, tint = color, modifier = Modifier.padding(2.dp))
            }
            Text(badge.title, style = MaterialTheme.typography.titleSmall)
            Text(badge.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (!badge.unlocked) {
                Text("${(badge.progress * 100).toInt()}%", style = MaterialTheme.typography.labelMedium, color = color)
            }
        }
    }
}

/** Regular spots, worked out from where drives start and end, and the commute between home and work. */
@Composable
internal fun PlacesScreen(vm: GarageViewModel, onBack: () -> Unit) {
    val places by vm.places.collectAsStateWithLifecycle()
    var naming by remember { mutableStateOf<Places.Place?>(null) }
    val p = places
    GarageList(title = gs(R.string.gar_places), subtitle = gs(R.string.gar_where_you_go_most), onBack = onBack) {
        if (p == null || p.places.isEmpty()) {
            item {
                GlassCard {
                    Text(
                        gs(R.string.gar_places_show_up_once_youve_started_or, Places.MIN_VISITS) +
                            gs(R.string.gar_theyre_worked_out_on_your_phone_from),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            return@GarageList
        }
        p.toWork?.let { c -> item { CommuteCard(gs(R.string.gar_to_work), p.home?.name ?: gs(R.string.gar_home), p.work?.name ?: gs(R.string.gar_work), c) } }
        p.toHome?.let { c -> item { CommuteCard(gs(R.string.gar_back_home), p.work?.name ?: gs(R.string.gar_work), p.home?.name ?: gs(R.string.gar_home), c) } }
        if (p.toWork == null && p.toHome == null) {
            item {
                GlassCard {
                    Text(
                        gs(R.string.gar_mark_one_spot_as_home_and_one),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        item { SectionTitle(gs(R.string.gar_regular_spots), trailing = "${p.places.size}") }
        item {
            GroupedSection(footer = gs(R.string.gar_tap_a_place_to_name_it_the)) {
                p.places.forEachIndexed { i, place ->
                    if (i > 0) RowDivider()
                    GroupedRow(
                        title = place.name,
                        icon = when (place.kind) {
                            PlaceKind.HOME -> Icons.Rounded.Home
                            PlaceKind.WORK -> Icons.Rounded.Work
                            PlaceKind.OTHER -> Icons.Rounded.Place
                        },
                        iconColor = when (place.kind) {
                            PlaceKind.HOME -> MaterialTheme.apple.green
                            PlaceKind.WORK -> MaterialTheme.apple.blue
                            PlaceKind.OTHER -> MaterialTheme.apple.teal
                        },
                        subtitle = gs(R.string.gar_visits_last, place.visits, shortDate(place.lastVisit)),
                        showChevron = true,
                        onClick = { naming = place },
                    )
                }
            }
        }
    }
    naming?.let { place ->
        var name by remember(place) { mutableStateOf(if (place.savedId != null) place.name else if (place.kind == PlaceKind.OTHER) "" else place.name) }
        var kind by remember(place) { mutableStateOf(place.kind) }
        AlertDialog(
            onDismissRequest = { naming = null },
            title = { Text(gs(R.string.gar_name_this_place)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SegmentedControl(
                        options = listOf(gs(R.string.gar_home), gs(R.string.gar_work), gs(R.string.gar_other)),
                        selected = kind.ordinal,
                        onSelect = {
                            kind = PlaceKind.entries[it]
                            if (name.isBlank() || name == gs(R.string.gar_home) || name == gs(R.string.gar_work)) {
                                name = when (kind) {
                                    PlaceKind.HOME -> gs(R.string.gar_home)
                                    PlaceKind.WORK -> gs(R.string.gar_work)
                                    PlaceKind.OTHER -> ""
                                }
                            }
                        },
                    )
                    OutlinedTextField(name, { name = it }, label = { Text(gs(R.string.gar_name)) }, singleLine = true)
                    Text(
                        String.format(java.util.Locale.US, "%.4f, %.4f", place.latitude, place.longitude),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    vm.namePlace(place, name.trim(), kind)
                    naming = null
                }) { Text(gs(R.string.gar_save)) }
            },
            dismissButton = {
                Row {
                    if (place.savedId != null) {
                        TextButton(onClick = {
                            vm.forgetPlaceName(place)
                            naming = null
                        }) { Text(gs(R.string.gar_forget_name), color = MaterialTheme.apple.red) }
                    }
                    TextButton(onClick = { naming = null }) { Text(gs(R.string.gar_cancel)) }
                }
            },
        )
    }
}

@Composable
private fun CommuteCard(title: String, from: String, to: String, c: Places.Commute) {
    GlassCard {
        GaugeLabel(title)
        Text("$from → $to", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(10.dp))
        Row {
            Figure(gs(R.string.gar_average), formatDuration(c.averageMillis), Modifier.weight(1f))
            Figure(gs(R.string.gar_fastest), formatDuration(c.fastestMillis), Modifier.weight(1f), color = MaterialTheme.apple.green)
            Figure(gs(R.string.gar_slowest), formatDuration(c.slowestMillis), Modifier.weight(1f), color = MaterialTheme.apple.red)
        }
        Spacer(Modifier.height(10.dp))
        Text(
            buildString {
                append(gs(R.string.gar_trips_km_each, c.trips, kmNumber(c.averageMeters)))
                if (c.bestDepartureHour != null && c.bestDepartureMillis != null) {
                    append(gs(R.string.gar_leaving_around_00_is_quickest, c.bestDepartureHour, formatDuration(c.bestDepartureMillis)))
                }
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * Automatic weekly backup: off until a folder is picked; then the folder, when the last
 * automatic backup was saved (or why it wasn't), a "Back up now", and a way to turn it off.
 */
@Composable
private fun AutoBackupSection(
    status: AutoBackup.Status,
    onPickFolder: () -> Unit,
    onBackUpNow: () -> Unit,
    onTurnOff: () -> Unit,
) {
    GroupedSection(
        header = gs(R.string.gar_automatic_weekly_backup),
        footer = if (status.isOn) {
            gs(R.string.gar_once_a_week_a_dated_backup_is, AutoBackupPlan.KEEP) +
                gs(R.string.gar_and_older_ones_deleted_files_you_save)
        } else {
            gs(R.string.gar_pick_a_folder_once_and_a_backup) +
                gs(R.string.gar_a_google_drive_folder_keeps_a_copy)
        },
    ) {
        if (!status.isOn) {
            GroupedRow(
                gs(R.string.gar_turn_on),
                icon = Icons.Rounded.Schedule,
                iconColor = MaterialTheme.apple.indigo,
                subtitle = gs(R.string.gar_pick_a_folder_for_weekly_backups),
                showChevron = true,
                onClick = onPickFolder,
            )
        } else {
            GroupedRow(
                gs(R.string.gar_folder),
                icon = Icons.Rounded.Folder,
                iconColor = MaterialTheme.apple.blue,
                subtitle = status.folderName ?: gs(R.string.gar_the_folder_you_picked),
                showChevron = true,
                onClick = onPickFolder,
            )
            RowDivider()
            val problem = status.problem
            GroupedRow(
                gs(R.string.gar_last_automatic_backup),
                icon = if (problem != null) Icons.Rounded.Warning else Icons.Rounded.History,
                iconColor = if (problem != null) MaterialTheme.apple.red else MaterialTheme.apple.green,
                subtitle = problem ?: status.lastBackupAt?.let { "${formatShortDate(localDateOf(it))}, ${formatTime(it)}" } ?: gs(R.string.gar_not_yet),
            )
            RowDivider()
            GroupedRow(gs(R.string.gar_back_up_now), icon = Icons.Rounded.Backup, iconColor = MaterialTheme.apple.indigo, showChevron = true, onClick = onBackUpNow)
            RowDivider()
            GroupedRow(gs(R.string.gar_turn_off_automatic_backup), titleColor = MaterialTheme.apple.red, onClick = onTurnOff)
        }
    }
}

/** CSV and PDF exports, and backup and restore to a file. */
@Composable
internal fun DataScreen(vm: GarageViewModel, onBack: () -> Unit, onOpenTrip: (Long) -> Unit = {}) {
    val busy by vm.busy.collectAsStateWithLifecycle()
    val completeness by vm.logbookCompleteness.collectAsStateWithLifecycle()
    val routeSuggestion by vm.businessRouteSuggestion.collectAsStateWithLifecycle()
    var pdfRange by remember { mutableStateOf(0) }
    var confirmRestore by remember { mutableStateOf<android.net.Uri?>(null) }
    val today = LocalDate.now()
    val ranges = listOf(
        PdfReport.Range(gs(R.string.gar_this_month_2), YearMonth.now().atDay(1), today.plusDays(1)),
        PdfReport.Range(gs(R.string.gar_last_month), YearMonth.now().minusMonths(1).atDay(1), YearMonth.now().atDay(1)),
        PdfReport.Range(gs(R.string.gar_this_year), LocalDate.of(today.year, 1, 1), today.plusDays(1)),
        PdfReport.Range(gs(R.string.gar_last_year), LocalDate.of(today.year - 1, 1, 1), LocalDate.of(today.year, 1, 1)),
    )
    val csv = "text/csv"
    val drives = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(csv)) { uri -> uri?.let { vm.exportCsv(GarageViewModel.CsvKind.DRIVES, it) } }
    val fills = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(csv)) { uri -> uri?.let { vm.exportCsv(GarageViewModel.CsvKind.FILL_UPS, it) } }
    val jobs = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(csv)) { uri -> uri?.let { vm.exportCsv(GarageViewModel.CsvKind.MAINTENANCE, it) } }
    var logbookYear by remember { mutableStateOf(today.year) }
    val logbook = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(csv)) { uri -> uri?.let { vm.exportLogbook(logbookYear, it) } }
    val resale = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri -> uri?.let(vm::exportResaleReport) }
    var logbookPaywall by remember { mutableStateOf(false) }
    if (logbookPaywall) com.dannylombardo.gpstracker.ui.ProScreen(com.dannylombardo.gpstracker.pro.ProFeature.FULL_LOGBOOK, onClose = { logbookPaywall = false })
    var packYear by remember { mutableStateOf(today.year) }
    val pack = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri -> uri?.let { vm.exportAccountantPack(packYear, it) } }
    val pdf = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri -> uri?.let { vm.exportPdf(ranges[pdfRange], it) } }
    val backup = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri -> uri?.let(vm::backup) }
    val restore = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let { confirmRestore = it } }
    val autoBackup by vm.autoBackup.collectAsStateWithLifecycle()
    val pickAutoFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri -> uri?.let(vm::chooseAutoBackupFolder) }
    val stamp = today.toString()
    val odometerReadings by vm.odometerReadings.collectAsStateWithLifecycle()
    val dataCars by vm.cars.collectAsStateWithLifecycle()
    var showOdometer by remember { mutableStateOf(false) }
    val shownCarId by vm.carId.collectAsStateWithLifecycle()
    if (showOdometer) {
        OdometerReadingsDialog(
            cars = dataCars,
            readings = odometerReadings,
            defaultCarId = shownCarId,
            onAdd = { carId, time, km -> vm.addOdometerReading(carId, time, km) },
            onDelete = { vm.deleteOdometerReading(it) },
            onDismiss = { showOdometer = false },
        )
    }

    GarageList(title = gs(R.string.gar_your_data), subtitle = gs(R.string.gar_export_and_backup), onBack = onBack) {
        if (busy != null) {
            item {
                GlassCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.width(22.dp).height(22.dp), strokeWidth = 2.5.dp)
                        Spacer(Modifier.width(12.dp))
                        Text("$busy…", style = MaterialTheme.typography.titleSmall)
                    }
                }
            }
        }
        routeSuggestion?.let { suggestion ->
            item {
                BusinessRouteCard(
                    suggestion = suggestion,
                    from = vm.placeNameAt(suggestion.route.startLat, suggestion.route.startLon, gs(R.string.gar_the_same_start)),
                    to = vm.placeNameAt(suggestion.route.endLat, suggestion.route.endLon, gs(R.string.gar_the_same_destination)),
                    onAccept = { vm.acceptBusinessRoute(suggestion) },
                    onDecline = { vm.declineBusinessRoute(suggestion) },
                )
            }
        }
        completeness?.let { report ->
            item { LogbookCompletenessSection(report, onOpenTrip = onOpenTrip, onOpenOdometer = { showOdometer = true }) }
        }
        item {
            GroupedSection(
                header = gs(R.string.gar_business_logbook),
                footer = gs(R.string.gar_every_drive_you_marked_business_date_where),
            ) {
                if (!com.dannylombardo.gpstracker.pro.Pro.entitlement(androidx.compose.ui.platform.LocalContext.current).allows(com.dannylombardo.gpstracker.pro.ProFeature.FULL_LOGBOOK)) {
                    GroupedRow(
                        gs(R.string.gar_on_the_free_plan_the_logbook_covers, com.dannylombardo.gpstracker.pro.ProConfig.FREE_LOGBOOK_DAYS),
                        subtitle = gs(R.string.gar_see_what_pro_adds),
                        showChevron = true,
                        onClick = { logbookPaywall = true },
                    )
                    RowDivider()
                }
                listOf(today.year, today.year - 1).forEachIndexed { index, year ->
                    if (index > 0) RowDivider()
                    GroupedRow(
                        gs(R.string.gar_logbook, year),
                        icon = Icons.Rounded.TableChart,
                        iconColor = MaterialTheme.apple.indigo,
                        subtitle = gs(R.string.gar_business_drives_and_km_for, year),
                        showChevron = true,
                        onClick = { logbookYear = year; logbook.launch("business-logbook-$year.csv") },
                    )
                }
                RowDivider()
                GroupedRow(
                    gs(R.string.gar_odometer_readings),
                    icon = Icons.Rounded.Speed,
                    iconColor = MaterialTheme.apple.teal,
                    subtitle = gs(R.string.gar_start_and_end_of_the_year_for),
                    value = odometerReadings.size.takeIf { it > 0 }?.toString(),
                    showChevron = true,
                    onClick = { showOdometer = true },
                )
            }
        }
        item {
            GroupedSection(
                header = gs(R.string.gar_selling_the_car),
                footer = gs(R.string.gar_a_pdf_for_a_buyer_the_car),
            ) {
                GroupedRow(
                    gs(R.string.gar_history_report),
                    icon = Icons.Rounded.PictureAsPdf,
                    iconColor = MaterialTheme.apple.blue,
                    subtitle = gs(R.string.gar_for_the_car_shown_in_the_garage),
                    showChevron = true,
                    onClick = { resale.launch("vehicle-history-$stamp.pdf") },
                )
            }
        }
        item {
            GroupedSection(
                header = gs(R.string.gar_accountant_pack),
                footer = gs(R.string.gar_one_zip_with_the_business_logbook_the),
            ) {
                listOf(today.year, today.year - 1).forEachIndexed { index, year ->
                    if (index > 0) RowDivider()
                    GroupedRow(
                        gs(R.string.gar_pack_for, year),
                        icon = Icons.Rounded.Folder,
                        iconColor = MaterialTheme.apple.green,
                        subtitle = gs(R.string.gar_logbook_fill_ups_maintenance_receipts),
                        showChevron = true,
                        onClick = { packYear = year; pack.launch(AccountantPack.fileName(year)) },
                    )
                }
            }
        }
        // Import from other apps, bookkeeping layouts and the full open-format export.
        item { DataTransferSections() }
        item {
            GroupedSection(header = gs(R.string.gar_spreadsheets), footer = gs(R.string.gar_opens_in_excel_google_sheets_or_numbers)) {
                GroupedRow(gs(R.string.gar_drives_2), icon = Icons.Rounded.TableChart, iconColor = MaterialTheme.apple.blue, subtitle = gs(R.string.gar_date_car_driver_km_time_speeds_score), showChevron = true, onClick = { drives.launch("drives-$stamp.csv") })
                RowDivider()
                GroupedRow(gs(R.string.gar_fill_ups_2), icon = Icons.Rounded.TableChart, iconColor = MaterialTheme.apple.orange, subtitle = gs(R.string.gar_litres_prices_l_100km_cost_per_km), showChevron = true, onClick = { fills.launch("fill-ups-$stamp.csv") })
                RowDivider()
                GroupedRow(gs(R.string.gar_maintenance), icon = Icons.Rounded.TableChart, iconColor = MaterialTheme.apple.green, subtitle = gs(R.string.gar_jobs_costs_and_odometer_readings), showChevron = true, onClick = { jobs.launch("maintenance-$stamp.csv") })
            }
        }
        item {
            GroupedSection(header = gs(R.string.gar_pdf_report), footer = gs(R.string.gar_totals_running_cost_per_km_and_every)) {
                Column(Modifier.padding(12.dp)) {
                    SegmentedControl(
                        options = ranges.map { it.title.replace("This ", "This ").replace("Last ", "Last ") },
                        selected = pdfRange,
                        onSelect = { pdfRange = it },
                    )
                }
                RowDivider(16.dp)
                GroupedRow(
                    gs(R.string.gar_make_report),
                    icon = Icons.Rounded.PictureAsPdf,
                    iconColor = MaterialTheme.apple.red,
                    subtitle = ranges[pdfRange].title,
                    showChevron = true,
                    onClick = { pdf.launch("driving-report-${ranges[pdfRange].title.lowercase().replace(' ', '-')}-$stamp.pdf") },
                )
            }
        }
        item { InsuranceReportSection(ranges[pdfRange], stamp) }
        item {
            GroupedSection(
                header = gs(R.string.gar_backup),
                footer = gs(R.string.gar_one_file_with_every_drive_and_route) +
                    gs(R.string.gar_then_restore_it_on_a_new_phone),
            ) {
                GroupedRow(gs(R.string.gar_save_a_backup_file), icon = Icons.Rounded.Backup, iconColor = MaterialTheme.apple.indigo, showChevron = true, onClick = { backup.launch("driven-backup-$stamp.json") })
                RowDivider()
                GroupedRow(gs(R.string.gar_restore_from_a_backup), icon = Icons.Rounded.Restore, iconColor = MaterialTheme.apple.red, showChevron = true, onClick = { restore.launch(arrayOf("application/json", "application/octet-stream", "text/plain", "*/*")) })
            }
        }
        item {
            AutoBackupSection(
                status = autoBackup,
                onPickFolder = { pickAutoFolder.launch(null) },
                onBackUpNow = vm::autoBackupNow,
                onTurnOff = vm::turnOffAutoBackup,
            )
        }
    }

    confirmRestore?.let { uri ->
        AlertDialog(
            onDismissRequest = { confirmRestore = null },
            title = { Text(gs(R.string.gar_replace_everything)) },
            text = { Text(gs(R.string.gar_all_drives_fill_ups_cars_and_garage)) },
            confirmButton = {
                TextButton(onClick = {
                    vm.restore(uri)
                    confirmRestore = null
                }) { Text(gs(R.string.gar_restore), color = MaterialTheme.apple.red) }
            },
            dismissButton = { TextButton(onClick = { confirmRestore = null }) { Text(gs(R.string.gar_cancel)) } },
        )
    }
}
