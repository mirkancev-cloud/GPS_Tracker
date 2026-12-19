package com.dannylombardo.gpstracker.ui.garage

import com.dannylombardo.gpstracker.R
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.dannylombardo.gpstracker.garage.OnThisDay
import com.dannylombardo.gpstracker.garage.PdfReport
import com.dannylombardo.gpstracker.garage.SpecCard
import com.dannylombardo.gpstracker.garage.SpecExtras
import com.dannylombardo.gpstracker.garage.SpecExtrasPrefs
import com.dannylombardo.gpstracker.ui.GlassCard
import com.dannylombardo.gpstracker.ui.GroupedRow
import com.dannylombardo.gpstracker.ui.GroupedSection
import com.dannylombardo.gpstracker.ui.PrimaryButton
import com.dannylombardo.gpstracker.ui.RowDivider
import com.dannylombardo.gpstracker.ui.TintedButton
import com.dannylombardo.gpstracker.ui.theme.apple
import com.dannylombardo.gpstracker.ui.theme.tabular
import java.time.LocalDate
import java.time.ZoneId

/*
 * Wave 3's Garage pieces: the "on this day" card, the car spec card and the
 * insurance-ready report row. Each hooks into its screen with one line.
 */

/** "One year ago today: 48 km to Cottage", on days that have such a drive. Tapping opens it. */
internal fun LazyListScope.onThisDayItem(vm: GarageViewModel, onOpenTrip: (Long) -> Unit) {
    item(key = "on-this-day") {
        val trips by vm.allTrips.collectAsStateWithLifecycle()
        val labels by vm.driveLabels.collectAsStateWithLifecycle()
        val today = LocalDate.now()
        // Hidden with × until the app is next opened, so it never nags within a day.
        var hidden by rememberSaveable(today.toString()) { mutableStateOf(false) }
        val memory = remember(trips, labels, today) {
            OnThisDay.pick(trips, today, ZoneId.systemDefault()) { OnThisDay.destination(it, labels[it.id]) }
        }
        if (memory == null || hidden) return@item
        GlassCard(onClick = { onOpenTrip(memory.tripId) }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconTile(Icons.Rounded.History, MaterialTheme.apple.indigo)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(memory.headline, style = MaterialTheme.typography.titleMedium)
                    Text(
                        gs(R.string.gar_tap_to_see_the_drive, memory.detail),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = { hidden = true }) {
                    Icon(Icons.Rounded.Close, contentDescription = gs(R.string.gar_hide), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

/** The row that opens the car's spec card: everything a parts counter asks for, offline. */
internal fun LazyListScope.specCardItem(g: CarGarage) {
    item(key = "spec-card") {
        val context = LocalContext.current
        var open by remember { mutableStateOf(false) }
        var extras by remember(g.car.id) { mutableStateOf(SpecExtrasPrefs.load(context, g.car.id)) }
        GlassCard(onClick = { open = true }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconTile(Icons.Rounded.Badge, MaterialTheme.apple.teal)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(gs(R.string.gar_car_card), style = MaterialTheme.typography.titleMedium)
                    Text(
                        if (extras.isEmpty && g.spec?.plate.isNullOrBlank()) gs(R.string.gar_plate_vin_tire_size_oil_and_wipers) else gs(R.string.gar_plate_vin_tires_oil_and_wipers_ready),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        if (open) {
            SpecCardDialog(
                g = g,
                extras = extras,
                onSave = {
                    SpecExtrasPrefs.save(context, g.car.id, it)
                    extras = it
                },
                onClose = { open = false },
            )
        }
    }
}

@Composable
private fun SpecCardDialog(g: CarGarage, extras: SpecExtras, onSave: (SpecExtras) -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    // Opens on the form the first time, when there's nothing to show yet.
    var editing by remember { mutableStateOf(extras.isEmpty) }
    var draft by remember(extras) { mutableStateOf(extras) }
    Dialog(onDismissRequest = onClose) {
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(if (editing) gs(R.string.gar_edit_car_card) else gs(R.string.gar_car_card), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                    IconButton(onClick = onClose) {
                        Icon(Icons.Rounded.Close, contentDescription = gs(R.string.gar_close), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                if (editing) {
                    val vinProblem = SpecCard.vinProblem(draft.vin)
                    GroupedSection(footer = vinProblem ?: gs(R.string.gar_make_model_plate_engine_and_tank_size)) {
                        InputRow(gs(R.string.gar_vin), draft.vin, { draft = draft.copy(vin = it.uppercase().take(17)) }, gs(R.string.gar_17_characters))
                        RowDivider(16.dp)
                        InputRow(gs(R.string.gar_tire_size), draft.tireSize, { draft = draft.copy(tireSize = it) }, "225/45 R17")
                        RowDivider(16.dp)
                        InputRow(gs(R.string.gar_oil_grade), draft.oilGrade, { draft = draft.copy(oilGrade = it) }, "0W-20")
                        RowDivider(16.dp)
                        InputRow(gs(R.string.gar_oil_capacity), draft.oilCapacityLitres, { draft = draft.copy(oilCapacityLitres = it) }, "4.2", unit = "L", number = true)
                        RowDivider(16.dp)
                        InputRow(gs(R.string.gar_driver_wiper), draft.wiperDriver, { draft = draft.copy(wiperDriver = it) }, "26\"")
                        RowDivider(16.dp)
                        InputRow(gs(R.string.gar_passenger_wiper), draft.wiperPassenger, { draft = draft.copy(wiperPassenger = it) }, "18\"")
                        RowDivider(16.dp)
                        InputRow(gs(R.string.gar_rear_wiper), draft.wiperRear, { draft = draft.copy(wiperRear = it) }, gs(R.string.gar_optional))
                    }
                    PrimaryButton(
                        gs(R.string.gar_save),
                        onClick = {
                            onSave(draft)
                            editing = false
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    val rows = SpecCard.rows(g.car.name, g.spec, extras)
                    GroupedSection {
                        rows.forEachIndexed { i, (label, value) ->
                            if (i > 0) RowDivider(16.dp)
                            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                                GaugeLabel(label, Modifier.width(88.dp))
                                Text(value, style = MaterialTheme.typography.titleMedium.tabular())
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        TintedButton(gs(R.string.gar_edit), onClick = { editing = true }, modifier = Modifier.weight(1f))
                        TintedButton(
                            gs(R.string.gar_share_as_text),
                            icon = Icons.Rounded.IosShare,
                            onClick = {
                                val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, SpecCard.text(g.car.name, g.spec, extras))
                                context.startActivity(Intent.createChooser(send, gs(R.string.gar_share_car_card)))
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                Spacer(Modifier.height(2.dp))
            }
        }
    }
}

/** The insurance-ready report: a one-page summary for the period picked above it, with no routes or addresses. */
@Composable
internal fun InsuranceReportSection(range: PdfReport.Range, stamp: String) {
    val vm: InsightsViewModel = viewModel()
    val pdf = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri -> uri?.let { vm.exportInsuranceReport(range, it) } }
    GroupedSection(
        header = gs(R.string.gar_insurance_ready_summary),
        footer = gs(R.string.gar_one_page_for_the_period_picked_above),
    ) {
        GroupedRow(
            gs(R.string.gar_make_summary),
            icon = Icons.Rounded.VerifiedUser,
            iconColor = MaterialTheme.apple.green,
            subtitle = range.title,
            showChevron = true,
            onClick = { pdf.launch("driving-summary-${range.title.lowercase().replace(' ', '-')}-$stamp.pdf") },
        )
    }
}
