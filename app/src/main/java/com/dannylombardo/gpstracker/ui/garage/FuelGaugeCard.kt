package com.dannylombardo.gpstracker.ui.garage

import com.dannylombardo.gpstracker.R
import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.LocalGasStation
import androidx.compose.material3.Icon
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import com.dannylombardo.gpstracker.garage.CarSpec
import com.dannylombardo.gpstracker.garage.FuelPlan
import com.dannylombardo.gpstracker.ui.GlassCard
import com.dannylombardo.gpstracker.ui.PrimaryButton
import com.dannylombardo.gpstracker.ui.formatConsumption
import com.dannylombardo.gpstracker.ui.formatLitres
import com.dannylombardo.gpstracker.ui.theme.apple
import com.dannylombardo.gpstracker.ui.theme.tabular

private const val PREFS = "fuel_gauge"

private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

/**
 * The Garage's virtual fuel gauge: how full the tank probably is and how far that goes,
 * worked out from the last full fill-up, the tank's size and the car's real L/100km since.
 *
 * The tank size comes from the car's spec sheet. When it isn't there, the card asks for it
 * once (per car); "Not now" puts the question away, and it can still be set on the spec
 * sheet. Until there's a full fill-up and a measured L/100km there's nothing to show.
 */
@Composable
internal fun FuelGaugeCard(garage: CarGarage, onSaveSpec: (CarSpec) -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val range = garage.range
    val consumption = garage.economy.averageLitresPer100Km
    if (range != null) {
        val low = range.tankShare < FuelPlan.LOW_TANK_SHARE
        val color = if (low) MaterialTheme.apple.red else MaterialTheme.apple.orange
        GlassCard(modifier = modifier) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.LocalGasStation, contentDescription = null, tint = color, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(gs(R.string.gar_fuel_gauge), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Text(FuelPlan.gaugeLabel(range.tankShare), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(formatKmWhole(range.kmLeft), style = MaterialTheme.typography.displaySmall.tabular())
                Text(gs(R.string.gar_to_empty), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.size(8.dp))
            ProgressBar(range.tankShare, color)
            Spacer(Modifier.size(8.dp))
            Row(Modifier.fillMaxWidth()) {
                Text("E", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                Text("F", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(
                gs(R.string.gar_about_left, formatLitres(range.litresLeft)) + (consumption?.let { gs(R.string.gar_at_your, formatConsumption(it)) } ?: "") +
                    gs(R.string.gar_an_estimate_from_your_last_full_tank) +
                    if (low) gs(R.string.gar_time_to_fill_up) else "",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        return
    }
    // No estimate yet. If only the tank size is missing, ask for it, once per car.
    val key = "asked_${garage.car.id}"
    var asked by remember(garage.car.id) { mutableStateOf(prefs(context).getBoolean(key, false)) }
    val tankKnown = (garage.spec?.fuelTankLitres ?: 0.0) > 0
    if (tankKnown || asked || consumption == null || garage.economy.distanceSinceLastFullMeters == null) return
    var text by remember(garage.car.id) { mutableStateOf("") }
    val litres = FuelPlan.parseTankLitres(text)
    val putAway = {
        prefs(context).edit { putBoolean(key, true) }
        asked = true
    }
    GlassCard(modifier = modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(gs(R.string.gar_how_big_is_s_tank, garage.car.name), style = MaterialTheme.typography.titleMedium)
            Text(
                gs(R.string.gar_with_the_tank_size_driven_can_show),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text(gs(R.string.gar_tank_size_in_litres)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth(),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                PrimaryButton(
                    gs(R.string.gar_save),
                    enabled = litres != null,
                    onClick = {
                        litres?.let { onSaveSpec((garage.spec ?: CarSpec(carId = garage.car.id)).copy(fuelTankLitres = it)) }
                        putAway()
                    },
                )
                TextButton(onClick = putAway) { Text(gs(R.string.gar_not_now)) }
            }
        }
    }
}
