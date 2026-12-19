package com.dannylombardo.gpstracker.ui.garage

import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dannylombardo.gpstracker.R
import com.dannylombardo.gpstracker.obd.DtcMeanings
import com.dannylombardo.gpstracker.obd.ObdException
import com.dannylombardo.gpstracker.obd.ObdFailure
import com.dannylombardo.gpstracker.obd.ObdHistory
import com.dannylombardo.gpstracker.obd.ObdReading
import com.dannylombardo.gpstracker.obd.ObdStore
import com.dannylombardo.gpstracker.tracking.CarBluetoothDevices
import com.dannylombardo.gpstracker.tracking.Permissions
import com.dannylombardo.gpstracker.ui.AppSwitch
import com.dannylombardo.gpstracker.ui.GlassCard
import com.dannylombardo.gpstracker.ui.GroupedRow
import com.dannylombardo.gpstracker.ui.GroupedSection
import com.dannylombardo.gpstracker.ui.PrimaryButton
import com.dannylombardo.gpstracker.ui.RowDivider
import com.dannylombardo.gpstracker.ui.formatShortDate
import com.dannylombardo.gpstracker.ui.formatTime
import com.dannylombardo.gpstracker.ui.localDateOf
import com.dannylombardo.gpstracker.ui.theme.apple
import kotlinx.coroutines.launch

/** The words for a code: its table meaning, or the family it belongs to. */
@Composable
private fun meaningText(code: String, table: Map<String, String>): String {
    val meaning = DtcMeanings.meaning(code, table)
    return meaning.text ?: stringResource(
        when (meaning.kind) {
            DtcMeanings.Kind.FUEL_AND_AIR -> R.string.obd_kind_fuel_air
            DtcMeanings.Kind.IGNITION -> R.string.obd_kind_ignition
            DtcMeanings.Kind.EMISSIONS -> R.string.obd_kind_emissions
            DtcMeanings.Kind.SPEED_AND_IDLE -> R.string.obd_kind_speed_idle
            DtcMeanings.Kind.COMPUTER -> R.string.obd_kind_computer
            DtcMeanings.Kind.TRANSMISSION -> R.string.obd_kind_transmission
            DtcMeanings.Kind.GENERIC_OTHER -> R.string.obd_kind_generic_other
            DtcMeanings.Kind.MANUFACTURER -> R.string.obd_kind_manufacturer
            DtcMeanings.Kind.BODY -> R.string.obd_kind_body
            DtcMeanings.Kind.CHASSIS -> R.string.obd_kind_chassis
            DtcMeanings.Kind.NETWORK -> R.string.obd_kind_network
            DtcMeanings.Kind.LISTED, DtcMeanings.Kind.UNKNOWN -> R.string.obd_kind_unknown
        },
    )
}

/**
 * Reading check-engine codes with a Bluetooth ELM327 adapter: off until switched on, then
 * pick the paired adapter, read, and see each code with a short meaning and the car's history.
 * It only reads; nothing here clears codes or writes to the car.
 */
@Composable
internal fun ObdScreen(vm: GarageViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val garage by vm.garage.collectAsStateWithLifecycle()
    val car = garage?.car
    var enabled by remember { mutableStateOf(ObdStore.isEnabled(context)) }
    var allowed by remember { mutableStateOf(Permissions.hasBluetooth(context)) }
    var devices by remember { mutableStateOf(CarBluetoothDevices.paired(context)) }
    var adapter by remember { mutableStateOf(ObdStore.adapterAddress(context)) }
    var history by remember { mutableStateOf(ObdStore.history(context)) }
    var latest by remember { mutableStateOf<ObdReading?>(null) }
    var newCodes by remember { mutableStateOf(emptyList<String>()) }
    var reportedCount by remember { mutableStateOf<Int?>(null) }
    var busy by remember { mutableStateOf(false) }
    var failure by remember { mutableStateOf<Int?>(null) }
    val table = remember { ObdStore.table(context) }
    fun refresh() {
        allowed = Permissions.hasBluetooth(context)
        devices = CarBluetoothDevices.paired(context)
    }
    // Coming back from the phone's Bluetooth settings, the adapter may now be paired.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { refresh() }
    // Asked for only here, when the user wants to use an adapter. The app already has this permission declared.
    val askBluetooth = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { refresh() }

    fun read() {
        val address = adapter ?: return
        val carId = car?.id ?: return
        busy = true
        failure = null
        scope.launch {
            try {
                val report = ObdStore.read(context, address)
                val reading = ObdReading(carId, System.currentTimeMillis(), report.milOn, report.stored, report.pending)
                newCodes = ObdHistory.newSince(ObdHistory.forCar(history, carId).firstOrNull(), reading)
                history = ObdStore.addReading(context, reading)
                latest = reading
                reportedCount = report.codeCount
            } catch (e: ObdException) {
                failure = if (e.failure == ObdFailure.NO_CAR) R.string.obd_failed_no_car else R.string.obd_failed_no_adapter
            } catch (e: Exception) {
                failure = R.string.obd_failed_connect
            } finally {
                busy = false
            }
        }
    }

    GarageList(title = stringResource(R.string.obd_title), subtitle = stringResource(R.string.obd_subtitle), onBack = onBack) {
        item {
            GroupedSection(footer = stringResource(R.string.obd_about)) {
                GroupedRow(
                    stringResource(R.string.obd_switch),
                    icon = Icons.Rounded.Warning,
                    iconColor = MaterialTheme.apple.orange,
                    subtitle = stringResource(if (enabled) R.string.obd_on else R.string.obd_off),
                    onClick = {
                        enabled = !enabled
                        ObdStore.setEnabled(context, enabled)
                    },
                    trailing = {
                        AppSwitch(checked = enabled, onCheckedChange = {
                            enabled = it
                            ObdStore.setEnabled(context, it)
                        })
                    },
                )
            }
        }
        if (!enabled) return@GarageList
        item {
            GroupedSection(header = stringResource(R.string.obd_adapter_header), footer = stringResource(R.string.obd_adapter_footer)) {
                when {
                    !allowed -> GroupedRow(
                        stringResource(R.string.obd_allow_bluetooth),
                        icon = Icons.Rounded.Bluetooth,
                        iconColor = MaterialTheme.apple.blue,
                        subtitle = stringResource(R.string.obd_allow_bluetooth_hint),
                        showChevron = true,
                        onClick = { askBluetooth.launch(Permissions.bluetoothPermissions) },
                    )
                    devices.isEmpty() -> GroupedRow(stringResource(R.string.obd_no_paired), subtitle = stringResource(R.string.obd_no_paired_hint))
                    else -> devices.forEachIndexed { index, device ->
                        if (index > 0) RowDivider()
                        val picked = device.address == adapter
                        GroupedRow(
                            device.name,
                            icon = if (picked) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                            iconColor = if (picked) MaterialTheme.apple.green else MaterialTheme.apple.secondaryLabel,
                            onClick = {
                                adapter = device.address
                                ObdStore.setAdapterAddress(context, device.address)
                            },
                        )
                    }
                }
                RowDivider()
                GroupedRow(
                    stringResource(R.string.obd_bluetooth_settings),
                    showChevron = true,
                    onClick = { runCatching { context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) } },
                )
            }
        }
        item {
            GlassCard(contentPadding = PaddingValues(20.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    car?.let { Text(stringResource(R.string.obd_for_car, it.name), style = MaterialTheme.typography.titleMedium) }
                    PrimaryButton(
                        stringResource(if (busy) R.string.obd_reading else R.string.obd_read_now),
                        onClick = ::read,
                        enabled = !busy && allowed && car != null && devices.any { it.address == adapter },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (devices.none { it.address == adapter }) {
                        Text(stringResource(R.string.obd_pick_adapter_first), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    failure?.let { Text(stringResource(it), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.apple.red) }
                }
            }
        }
        latest?.let { reading ->
            item {
                GroupedSection(header = stringResource(R.string.obd_result_header)) {
                    GroupedRow(
                        stringResource(
                            when (reading.milOn) {
                                true -> R.string.obd_light_on
                                false -> R.string.obd_light_off
                                null -> R.string.obd_light_unknown
                            },
                        ),
                        icon = Icons.Rounded.Warning,
                        iconColor = if (reading.milOn == true) MaterialTheme.apple.orange else MaterialTheme.apple.green,
                        subtitle = reportedCount?.let { pluralStringResource(R.plurals.obd_codes_count, it, it) },
                    )
                    if (reading.stored.isEmpty() && reading.pending.isEmpty()) {
                        RowDivider()
                        GroupedRow(stringResource(R.string.obd_no_codes), subtitle = stringResource(R.string.obd_no_codes_hint))
                    }
                    val rows = reading.stored.map { it to R.string.obd_stored_tag } + reading.pending.filter { it !in reading.stored }.map { it to R.string.obd_pending_tag }
                    rows.forEach { (code, tag) ->
                        RowDivider()
                        GroupedRow(
                            code,
                            subtitle = listOfNotNull(
                                meaningText(code, table),
                                stringResource(tag),
                                if (code in newCodes) stringResource(R.string.obd_new_tag) else null,
                            ).joinToString("\n"),
                        )
                    }
                }
            }
        }
        car?.let { shown ->
            item {
                val readings = ObdHistory.forCar(history, shown.id)
                GroupedSection(
                    header = stringResource(R.string.obd_history_header, shown.name),
                    footer = stringResource(R.string.obd_history_footer, ObdHistory.MAX_PER_CAR),
                ) {
                    if (readings.isEmpty()) GroupedRow(stringResource(R.string.obd_history_empty))
                    readings.take(15).forEachIndexed { index, reading ->
                        if (index > 0) RowDivider(16.dp)
                        val codes = (reading.stored + reading.pending).distinct()
                        GroupedRow(
                            "${formatShortDate(localDateOf(reading.timeMillis))}, ${formatTime(reading.timeMillis)}",
                            subtitle = listOfNotNull(
                                if (codes.isEmpty()) stringResource(R.string.obd_history_clean) else codes.joinToString(", "),
                                if (reading.milOn == true) stringResource(R.string.obd_history_light_on) else null,
                            ).joinToString(" · "),
                        )
                    }
                }
            }
        }
    }
}
