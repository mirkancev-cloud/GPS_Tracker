package com.dannylombardo.gpstracker.ui.garage

import com.dannylombardo.gpstracker.R
import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.dannylombardo.gpstracker.data.Car
import com.dannylombardo.gpstracker.data.CarRepository
import com.dannylombardo.gpstracker.data.FuelUp
import com.dannylombardo.gpstracker.data.FuelUpRepository
import com.dannylombardo.gpstracker.data.Trip
import com.dannylombardo.gpstracker.data.TripRepository
import com.dannylombardo.gpstracker.data.Units
import com.dannylombardo.gpstracker.garage.AccountingExport
import com.dannylombardo.gpstracker.garage.AppImport
import com.dannylombardo.gpstracker.garage.GarageRepository
import com.dannylombardo.gpstracker.garage.Logbook
import com.dannylombardo.gpstracker.garage.OpenExport
import com.dannylombardo.gpstracker.ui.Capsule
import com.dannylombardo.gpstracker.ui.CarChoiceChips
import com.dannylombardo.gpstracker.ui.GroupedRow
import com.dannylombardo.gpstracker.ui.GroupedSection
import com.dannylombardo.gpstracker.ui.PrimaryButton
import com.dannylombardo.gpstracker.ui.RowDivider
import com.dannylombardo.gpstracker.ui.theme.apple
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

/** A CSV file bigger than this isn't an app export; refuse it rather than fill memory. */
private const val MAX_IMPORT_BYTES = 10 * 1024 * 1024

/** A file picked for import, with what's already in the app to compare against. */
private class Picked(val table: AppImport.Table, val hadSections: Boolean, val trips: List<Trip>, val fuelUps: List<FuelUp>, val cars: List<Car>, val activeCarId: Long)

/**
 * The Data page's ways in and out besides the app's own backup: import from another app's
 * CSV, a full export in open formats, and the year's business drives laid out for
 * QuickBooks or Wave. Self-contained: it reads and writes the files itself.
 */
@Composable
internal fun DataTransferSections() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val zone = ZoneId.systemDefault()
    var picked by remember { mutableStateOf<Picked?>(null) }
    var working by remember { mutableStateOf(false) }
    val stamp = LocalDate.now().toString()
    var accountingYear by remember { mutableStateOf(LocalDate.now().year) }

    fun toast(text: String) = Toast.makeText(context, text, Toast.LENGTH_LONG).show()

    /** Runs a file job off the main thread and says how it went. */
    fun job(work: suspend () -> String) {
        if (working) return
        working = true
        scope.launch {
            val message = try {
                withContext(Dispatchers.IO) { work() }
            } catch (e: Exception) {
                e.message ?: gs(R.string.gar_something_went_wrong)
            }
            working = false
            toast(message)
        }
    }

    val openCsv = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                val result = runCatching { withContext(Dispatchers.IO) { load(context, uri) } }
                result.onSuccess { picked = it }.onFailure { toast(it.message ?: gs(R.string.gar_couldnt_read_that_file)) }
            }
        }
    }
    val saveZip = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) {
            job {
                val out = context.contentResolver.openOutputStream(uri, "wt") ?: error(gs(R.string.gar_couldnt_open_the_file))
                val (tables, routes) = out.use { OpenExport.write(context, it, zone) }
                gs(R.string.gar_saved_tables_and_routes, tables, routes)
            }
        }
    }

    suspend fun accounting(uri: Uri, quickBooks: Boolean): String {
        val trips = TripRepository.get(context).observeFinishedTrips().first()
        val cars = CarRepository.get(context).observeAll().first()
        val garage = GarageRepository.get(context)
        val insights = garage.insights.first().associateBy { it.tripId }
        val places = garage.places.first()
        val year = Logbook.year(accountingYear, trips, cars, zone)
        // A saved place's name when the drive began or ended at one; otherwise left to the tool's default.
        fun placeAt(lat: Double?, lon: Double?): String? {
            if (lat == null || lon == null) return null
            return places.firstOrNull { com.dannylombardo.gpstracker.garage.DriveAnalysis.metersBetween(it.latitude, it.longitude, lat, lon) <= 250 }?.name
        }
        val placeOf: (Trip) -> Pair<String?, String?> = { t ->
            if (t.isManual) t.fromPlace to t.toPlace else insights[t.id].let { placeAt(it?.startLat, it?.startLon) to placeAt(it?.endLat, it?.endLon) }
        }
        val text = if (quickBooks) {
            AccountingExport.quickBooks(year, cars, zone, miles = Logbook.inMiles(Locale.getDefault().country, Units.system), placeOf = placeOf)
        } else {
            AccountingExport.wave(year, zone, placeOf)
        }
        context.contentResolver.openOutputStream(uri, "wt")?.use { it.write(text.toByteArray(Charsets.UTF_8)) } ?: error(gs(R.string.gar_couldnt_open_the_file))
        return gq(R.plurals.gar_saved_business_drives, year.businessTrips.size, year.businessTrips.size)
    }
    val saveQuickBooks = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri -> uri?.let { job { accounting(it, quickBooks = true) } } }
    val saveWave = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri -> uri?.let { job { accounting(it, quickBooks = false) } } }

    Column(verticalArrangement = Arrangement.spacedBy(22.dp)) {
        GroupedSection(
            header = gs(R.string.gar_import_from_another_app),
            footer = gs(R.string.gar_reads_the_csv_export_from_mileiq_driversnote) +
                gs(R.string.gar_you_see_what_will_be_added_before),
        ) {
            GroupedRow(
                gs(R.string.gar_choose_a_csv_file),
                icon = Icons.Rounded.UploadFile,
                iconColor = MaterialTheme.apple.indigo,
                showChevron = true,
                onClick = { openCsv.launch(arrayOf("text/*", "application/csv", "application/vnd.ms-excel", "application/octet-stream")) },
            )
        }
        GroupedSection(
            header = gs(R.string.gar_bookkeeping),
            footer = gs(R.string.gar_the_years_business_drives_quickbooks_the_tri) +
                gs(R.string.gar_wave_date_description_amount_for_its_transac) +
                gs(R.string.gar_both_are_best_effort_so_check_the),
        ) {
            Row(Modifier.padding(start = 16.dp, top = 10.dp, end = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val thisYear = LocalDate.now().year
                listOf(thisYear, thisYear - 1).forEach { y -> Capsule(y.toString(), selected = accountingYear == y, onClick = { accountingYear = y }) }
            }
            GroupedRow(gs(R.string.gar_quickbooks_mileage), icon = Icons.Rounded.ReceiptLong, iconColor = MaterialTheme.apple.green, showChevron = true, onClick = { saveQuickBooks.launch("quickbooks-mileage-$accountingYear.csv") })
            RowDivider()
            GroupedRow(gs(R.string.gar_wave_expenses), icon = Icons.Rounded.ReceiptLong, iconColor = MaterialTheme.apple.blue, showChevron = true, onClick = { saveWave.launch("wave-mileage-$accountingYear.csv") })
        }
        GroupedSection(
            header = gs(R.string.gar_everything_in_open_formats),
            footer = gs(R.string.gar_one_zip_every_table_as_a_csv) +
                gs(R.string.gar_receipt_photos_arent_included_the_backup_has),
        ) {
            GroupedRow(
                gs(R.string.gar_export_everything),
                icon = Icons.Rounded.FolderZip,
                iconColor = MaterialTheme.apple.orange,
                subtitle = if (working) gs(R.string.gar_working) else null,
                showChevron = true,
                onClick = { saveZip.launch("driven-export-$stamp.zip") },
            )
        }
    }

    picked?.let { file ->
        ImportSheet(
            file,
            zone,
            onDismiss = { picked = null },
            onImport = { drives, fillUps, carId ->
                picked = null
                job {
                    val trips = TripRepository.get(context)
                    val fuel = FuelUpRepository.get(context)
                    drives.forEach { trips.saveManualTrip(AppImport.toTrip(it, carId)) }
                    fillUps.forEach { fuel.save(AppImport.toFuelUp(it, carId)) }
                    when {
                        drives.isNotEmpty() -> gq(R.plurals.gar_imported_drives, drives.size, drives.size)
                        else -> gq(R.plurals.gar_imported_fill_ups, fillUps.size, fillUps.size)
                    }
                }
            },
        )
    }
}

private suspend fun load(context: Context, uri: Uri): Picked {
    val bytes = context.contentResolver.openInputStream(uri)?.use { input ->
        val out = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(64 * 1024)
        while (true) {
            val n = input.read(buffer)
            if (n < 0) break
            out.write(buffer, 0, n)
            if (out.size() > MAX_IMPORT_BYTES) error(gs(R.string.gar_that_file_is_too_big_to_be))
        }
        out.toByteArray()
    } ?: error(gs(R.string.gar_couldnt_open_the_file))
    val rows = AppImport.parseCsv(bytes.toString(Charsets.UTF_8))
    val table = AppImport.table(rows)?.takeIf { it.rows.isNotEmpty() } ?: error(gs(R.string.gar_no_rows_found_is_it_a_csv))
    val cars = CarRepository.get(context)
    return Picked(
        table = table,
        hadSections = rows.any { it.first().startsWith("##") },
        trips = TripRepository.get(context).observeFinishedTrips().first(),
        fuelUps = FuelUpRepository.get(context).observeAll().first(),
        cars = cars.observeAll().first(),
        activeCarId = cars.activeCarId(),
    )
}

/** The preview: whose file it is, its units and columns, and exactly what importing will add. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ImportSheet(
    file: Picked,
    zone: ZoneId,
    onDismiss: () -> Unit,
    onImport: (List<AppImport.Drive>, List<AppImport.FillUp>, Long) -> Unit,
) {
    var options by remember(file) { mutableStateOf(AppImport.guess(file.table, AppImport.detect(file.table, file.hadSections))) }
    var carId by remember(file) { mutableStateOf(file.activeCarId) }
    val read = remember(options) { AppImport.read(file.table, options, zone) }
    val drives = remember(read) { AppImport.newDrives(read.drives, file.trips) }
    val fillUps = remember(read) { AppImport.newFillUps(read.fillUps, file.fuelUps) }
    val isDrives = options.source.kind == AppImport.Kind.DRIVES
    val missing = AppImport.missing(options)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(gs(R.string.gar_import), style = MaterialTheme.typography.titleLarge)
            Text(gs(R.string.gar_this_file_is_from), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AppImport.Source.entries.forEach { source ->
                    Capsule(source.label, selected = options.source == source, onClick = { options = AppImport.guess(file.table, source) })
                }
            }
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (isDrives) {
                    Capsule(gs(R.string.gar_kilometres), selected = !options.distanceInMiles, onClick = { options = options.copy(distanceInMiles = false) })
                    Capsule(gs(R.string.gar_miles), selected = options.distanceInMiles, onClick = { options = options.copy(distanceInMiles = true) })
                } else {
                    Capsule(gs(R.string.gar_litres), selected = !options.volumeInUsGallons, onClick = { options = options.copy(volumeInUsGallons = false) })
                    Capsule(gs(R.string.gar_us_gallons), selected = options.volumeInUsGallons, onClick = { options = options.copy(volumeInUsGallons = true) })
                }
                Capsule(gs(R.string.gar_day_first_31_12), selected = options.dayFirst, onClick = { options = options.copy(dayFirst = true) })
                Capsule(gs(R.string.gar_month_first_12_31), selected = !options.dayFirst, onClick = { options = options.copy(dayFirst = false) })
            }

            GroupedSection(header = gs(R.string.gar_columns), footer = gs(R.string.gar_matched_by_their_titles_change_any_that)) {
                AppImport.Field.entries.filter { it.kind == options.source.kind }.forEachIndexed { index, field ->
                    if (index > 0) RowDivider(inset = 16.dp)
                    ColumnPicker(
                        field = field,
                        header = file.table.header,
                        selected = options.columns[field],
                        onSelect = { column -> options = options.copy(columns = if (column == null) options.columns - field else options.columns + (field to column)) },
                    )
                }
            }

            val found = if (isDrives) drives else fillUps
            val noun = if (isDrives) gs(R.string.gar_drives) else gs(R.string.gar_fill_ups)
            Text(
                when {
                    missing.isNotEmpty() -> gs(R.string.gar_pick_the_column_for, missing.joinToString(", ") { it.label.lowercase() })
                    else -> buildString {
                        append(gs(R.string.gar_to_import, found.first.size, noun))
                        if (found.second > 0) append(gs(R.string.gar_already_here_skipped, found.second))
                        if (read.unreadable > 0) append(gs(R.string.gar_rows_couldnt_be_read, read.unreadable))
                        append(".")
                        if (isDrives) append(gs(R.string.gar_they_come_in_as_trips_added_by))
                    }
                },
                style = MaterialTheme.typography.bodyLarge,
            )
            if (file.cars.size > 1) {
                Text(gs(R.string.gar_add_them_to), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                CarChoiceChips(file.cars, carId, onSelect = { carId = it })
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PrimaryButton(
                    if (found.first.isEmpty()) gs(R.string.gar_nothing_to_import) else gs(R.string.gar_import_2, found.first.size, noun),
                    enabled = missing.isEmpty() && found.first.isNotEmpty(),
                    onClick = { onImport(if (isDrives) drives.first else emptyList(), if (isDrives) emptyList() else fillUps.first, carId) },
                )
                TextButton(onClick = onDismiss) { Text(gs(R.string.gar_cancel)) }
            }
        }
    }
}

/** One field and the file column it's read from, with a menu of the file's column titles. */
@Composable
private fun ColumnPicker(field: AppImport.Field, header: List<String>, selected: Int?, onSelect: (Int?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        GroupedRow(
            field.label + if (field.required) gs(R.string.gar_needed) else "",
            value = selected?.let { header.getOrNull(it) } ?: gs(R.string.gar_not_in_this_file),
            onClick = { open = true },
        )
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            if (!field.required) {
                DropdownMenuItem(
                    text = { Text(gs(R.string.gar_not_in_this_file)) },
                    onClick = {
                        open = false
                        onSelect(null)
                    },
                )
            }
            header.forEachIndexed { index, title ->
                DropdownMenuItem(
                    text = { Text(title.ifBlank { gs(R.string.gar_column, index + 1) }) },
                    onClick = {
                        open = false
                        onSelect(index)
                    },
                )
            }
        }
    }
}
