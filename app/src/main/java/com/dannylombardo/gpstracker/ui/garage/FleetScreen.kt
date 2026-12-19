package com.dannylombardo.gpstracker.ui.garage

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dannylombardo.gpstracker.R
import com.dannylombardo.gpstracker.garage.FleetLogbook
import com.dannylombardo.gpstracker.ui.GroupedRow
import com.dannylombardo.gpstracker.ui.GroupedSection
import com.dannylombardo.gpstracker.ui.RowDivider
import com.dannylombardo.gpstracker.ui.TintedButton
import com.dannylombardo.gpstracker.ui.formatMoney
import com.dannylombardo.gpstracker.ui.formatShortDate
import com.dannylombardo.gpstracker.ui.theme.apple
import java.time.LocalDate

/** The sentence for a file that was refused on import. */
internal fun fleetProblemText(problem: FleetLogbook.Problem): String = gs(
    when (problem) {
        FleetLogbook.Problem.NOT_A_LOGBOOK -> R.string.gar_fleet_bad_not_a_logbook
        FleetLogbook.Problem.NEWER_VERSION -> R.string.gar_fleet_bad_newer
        FleetLogbook.Problem.INCOMPLETE -> R.string.gar_fleet_bad_incomplete
        FleetLogbook.Problem.BAD_DATES -> R.string.gar_fleet_bad_dates
        FleetLogbook.Problem.BAD_NUMBERS -> R.string.gar_fleet_bad_numbers
        FleetLogbook.Problem.DRIVE_OUTSIDE_PERIOD -> R.string.gar_fleet_bad_outside
        FleetLogbook.Problem.TOO_BIG -> R.string.gar_fleet_bad_too_big
        FleetLogbook.Problem.CHANGED_SINCE_SIGNING -> R.string.gar_fleet_bad_changed
    },
)

/** The combined exports' headings in the phone's language. */
internal fun fleetLabels() = FleetLogbook.Labels(
    title = gs(R.string.gar_fleet_l_title),
    driver = gs(R.string.gar_fleet_l_driver),
    date = gs(R.string.gar_fleet_l_date),
    start = gs(R.string.gar_fleet_l_start),
    end = gs(R.string.gar_fleet_l_end),
    vehicle = gs(R.string.gar_fleet_l_vehicle),
    from = gs(R.string.gar_fleet_l_from),
    to = gs(R.string.gar_fleet_l_to),
    reason = gs(R.string.gar_fleet_l_reason),
    km = gs(R.string.gar_fleet_l_km),
    tolls = gs(R.string.gar_fleet_l_tolls),
    parking = gs(R.string.gar_fleet_l_parking),
    drives = gs(R.string.gar_fleet_l_drives),
    perDriver = gs(R.string.gar_fleet_per_driver),
    perVehicle = gs(R.string.gar_fleet_per_vehicle),
    drivers = gs(R.string.gar_fleet_l_drivers),
    note = gs(R.string.gar_fleet_l_note),
)

private fun flagText(flag: FleetLogbook.Flag): String = when (flag) {
    is FleetLogbook.Flag.Overlap -> gs(R.string.gar_fleet_flag_overlap, flag.vehicle, flag.first.first, flag.second.first, formatShortDate(flag.second.second.start.toLocalDate()))
    is FleetLogbook.Flag.PeriodGap -> gs(R.string.gar_fleet_flag_gap, flag.driver, formatShortDate(flag.from), formatShortDate(flag.until.minusDays(1)))
    is FleetLogbook.Flag.NoOdometer -> gs(R.string.gar_fleet_flag_odometer, flag.driver, flag.vehicle)
    is FleetLogbook.Flag.NoReason -> gq(R.plurals.gar_fleet_flag_reason, flag.count, flag.count, flag.driver)
}

/**
 * The Fleet page. Top: a driver shares their own signed-off business logbook as a file.
 * Below: an owner imports the files their drivers sent, sees totals per driver and per
 * vehicle and what needs checking, and saves one combined spreadsheet or PDF. Imported
 * files stay apart from the owner's own drives and each can be deleted.
 */
@Composable
internal fun FleetScreen(vm: GarageViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val files by vm.fleet.collectAsStateWithLifecycle()
    var name by remember { mutableStateOf(vm.fleetDriverName()) }
    var confirmed by remember { mutableStateOf(false) }
    val year = LocalDate.now().year
    val import = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(vm::importFleetFile) }
    val csv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri -> uri?.let(vm::exportFleetCsv) }
    val pdf = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri -> uri?.let(vm::exportFleetPdf) }
    val summary = remember(files) { FleetLogbook.summarise(files) }

    GarageList(title = gs(R.string.gar_fleet), subtitle = gs(R.string.gar_fleet_subtitle), onBack = onBack) {
        item {
            GroupedSection(header = gs(R.string.gar_fleet_share_header), footer = gs(R.string.gar_fleet_share_footer)) {
                InputRow(gs(R.string.gar_fleet_your_name), name, { name = it.take(40) }, gs(R.string.gar_fleet_name_hint))
                GroupedRow(
                    gs(R.string.gar_fleet_confirm),
                    onClick = { confirmed = !confirmed },
                    trailing = { Checkbox(checked = confirmed, onCheckedChange = { confirmed = it }) },
                )
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(year, year - 1).forEach { y ->
                    TintedButton(
                        gs(R.string.gar_fleet_share_year, y),
                        enabled = confirmed && name.isNotBlank(),
                        onClick = {
                            vm.shareOwnFleetFile(name, y) { uri ->
                                val send = Intent(Intent.ACTION_SEND).setType("application/json").putExtra(Intent.EXTRA_STREAM, uri)
                                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                context.startActivity(Intent.createChooser(send, gs(R.string.gar_fleet_share_chooser)))
                            }
                        },
                    )
                }
            }
        }
        item {
            GroupedSection(header = gs(R.string.gar_fleet_imported_header), footer = gs(R.string.gar_fleet_imported_footer)) {
                files.forEach { f ->
                    GroupedRow(
                        f.driver,
                        subtitle = gs(
                            R.string.gar_fleet_file_line,
                            formatShortDate(f.from), formatShortDate(f.until.minusDays(1)), formatKmWhole(f.businessKm).removeSuffix(" km"),
                            f.signedBy, shortDate(f.signedAt),
                        ),
                        trailing = {
                            IconButton(onClick = { vm.deleteFleetFile(f.checksum) }) {
                                Icon(Icons.Outlined.Delete, contentDescription = gs(R.string.gar_fleet_delete_file), tint = MaterialTheme.apple.red)
                            }
                        },
                    )
                    RowDivider(16.dp)
                }
                if (files.isEmpty()) {
                    GroupedRow(gs(R.string.gar_fleet_none))
                    RowDivider(16.dp)
                }
                GroupedRow(gs(R.string.gar_fleet_import), showChevron = true, onClick = { import.launch(arrayOf("application/json", "application/octet-stream", "text/plain", "*/*")) })
            }
        }
        if (files.isEmpty()) return@GarageList
        item {
            GroupedSection(header = gs(R.string.gar_fleet_per_driver)) {
                summary.drivers.forEachIndexed { i, d ->
                    if (i > 0) RowDivider(16.dp)
                    GroupedRow(
                        d.driver,
                        subtitle = gq(R.plurals.gar_fleet_drives_km, d.drives, d.drives, formatKmWhole(d.km).removeSuffix(" km")) +
                            if (d.tolls > 0 || d.parking > 0) "\n" + gs(R.string.gar_fleet_tolls_parking, formatMoney(d.tolls), formatMoney(d.parking)) else "",
                    )
                }
            }
        }
        item {
            GroupedSection(header = gs(R.string.gar_fleet_per_vehicle)) {
                summary.vehicles.forEachIndexed { i, v ->
                    if (i > 0) RowDivider(16.dp)
                    GroupedRow(
                        v.vehicle.ifEmpty { "–" },
                        subtitle = gq(R.plurals.gar_fleet_drives_km, v.drives, v.drives, formatKmWhole(v.businessKm).removeSuffix(" km")) + "\n" + v.drivers.joinToString(", "),
                    )
                }
            }
        }
        item {
            GroupedSection(header = gs(R.string.gar_fleet_check_header)) {
                if (summary.flags.isEmpty()) GroupedRow(gs(R.string.gar_fleet_all_good))
                summary.flags.take(40).forEachIndexed { i, flag ->
                    if (i > 0) RowDivider(16.dp)
                    GroupedRow(flagText(flag))
                }
            }
        }
        item {
            GroupedSection(header = gs(R.string.gar_fleet_export_header)) {
                GroupedRow(gs(R.string.gar_fleet_export_csv), showChevron = true, onClick = { csv.launch("fleet-logbook-${LocalDate.now()}.csv") })
                RowDivider(16.dp)
                GroupedRow(gs(R.string.gar_fleet_export_pdf), showChevron = true, onClick = { pdf.launch("fleet-logbook-${LocalDate.now()}.pdf") })
            }
        }
    }
}
