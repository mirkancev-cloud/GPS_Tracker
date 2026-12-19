package com.dannylombardo.gpstracker.ui.garage

import com.dannylombardo.gpstracker.R
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.dannylombardo.gpstracker.data.Car
import com.dannylombardo.gpstracker.data.OdometerReading
import com.dannylombardo.gpstracker.ui.CarChoiceChips
import com.dannylombardo.gpstracker.ui.GlassCard
import com.dannylombardo.gpstracker.ui.GroupedRow
import com.dannylombardo.gpstracker.ui.PrimaryButton
import com.dannylombardo.gpstracker.ui.TintedButton
import com.dannylombardo.gpstracker.ui.formatShortDate
import com.dannylombardo.gpstracker.ui.localDateOf
import com.dannylombardo.gpstracker.ui.showDateTimePicker
import com.dannylombardo.gpstracker.ui.theme.apple
import java.text.NumberFormat

/** Accepts "45 210", "45,210" or "45210.5" as kilometres. */
private fun parseKm(text: String): Double? =
    text.filter { it.isDigit() || it == '.' }.toDoubleOrNull()?.takeIf { it > 0 }

/**
 * The Garage's New Year question: what does the odometer say? One answer covers the end of
 * the old year and the start of [year] in the business logbook.
 */
@Composable
internal fun OdometerPromptCard(car: Car, year: Int, onSave: (Double) -> Unit, onLater: () -> Unit) {
    var text by remember(car.id, year) { mutableStateOf("") }
    // Typed in the picked units, saved in kilometres.
    val km = parseKm(text)?.let { com.dannylombardo.gpstracker.data.Units.metersFrom(it) / 1000 }
    GlassCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconTile(Icons.Rounded.Speed, MaterialTheme.apple.indigo)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(gs(R.string.gar_odometer_for, year), style = MaterialTheme.typography.titleMedium)
                Text(
                    gs(R.string.gar_what_does_s_odometer_say_it_closes, car.name, year - 1, year),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        OutlinedTextField(
            value = text,
            onValueChange = { text = it.take(9) },
            label = { Text(gs(R.string.gar_odometer)) },
            suffix = { Text(com.dannylombardo.gpstracker.data.Units.distanceUnit()) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
        )
        Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PrimaryButton(gs(R.string.gar_save), onClick = { km?.let(onSave) }, enabled = km != null)
            TintedButton(gs(R.string.gar_not_now), onClick = onLater)
        }
    }
}

/** Every odometer reading, newest first, with a way to add one for any date and remove mistakes. */
@Composable
internal fun OdometerReadingsDialog(
    cars: List<Car>,
    readings: List<OdometerReading>,
    defaultCarId: Long?,
    onAdd: (carId: Long, time: Long, km: Double) -> Unit,
    onDelete: (Long) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    var carId by remember { mutableStateOf(defaultCarId ?: cars.firstOrNull()?.id) }
    var time by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var text by remember { mutableStateOf("") }
    // Typed in the picked units, saved in kilometres.
    val km = parseKm(text)?.let { com.dannylombardo.gpstracker.data.Units.metersFrom(it) / 1000 }
    val names = cars.associate { it.id to it.name }
    val number = remember { NumberFormat.getIntegerInstance() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(gs(R.string.gar_odometer_readings)) },
        text = {
            Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    gs(R.string.gar_the_logbook_uses_the_reading_closest_to),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (cars.size > 1) CarChoiceChips(cars, selectedId = carId, onSelect = { carId = it })
                GroupedRow(
                    gs(R.string.gar_date),
                    value = formatShortDate(localDateOf(time)),
                    showChevron = true,
                    onClick = { showDateTimePicker(context, time) { time = it } },
                )
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.take(9) },
                    label = { Text(gs(R.string.gar_odometer)) },
                    suffix = { Text(com.dannylombardo.gpstracker.data.Units.distanceUnit()) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                )
                TintedButton(
                    gs(R.string.gar_add_reading),
                    enabled = km != null && carId != null,
                    onClick = {
                        val car = carId
                        if (km != null && car != null) {
                            onAdd(car, time, km)
                            text = ""
                        }
                    },
                )
                readings.forEach { r ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(com.dannylombardo.gpstracker.data.Units.distanceText(r.km * 1000, decimals = 0), style = MaterialTheme.typography.bodyLarge)
                            Text(
                                listOfNotNull(names[r.carId].takeIf { cars.size > 1 }, formatShortDate(localDateOf(r.time))).joinToString(" · "),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(onClick = { onDelete(r.id) }) {
                            Icon(Icons.Outlined.Delete, contentDescription = gs(R.string.gar_delete_reading), tint = MaterialTheme.apple.red)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(gs(R.string.gar_done)) } },
    )
}
