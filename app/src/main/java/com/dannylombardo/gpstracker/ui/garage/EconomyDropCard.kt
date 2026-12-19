package com.dannylombardo.gpstracker.ui.garage

import com.dannylombardo.gpstracker.R
import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import com.dannylombardo.gpstracker.garage.EconomyDrop
import com.dannylombardo.gpstracker.ui.GlassCard
import com.dannylombardo.gpstracker.ui.TintedButton
import com.dannylombardo.gpstracker.ui.formatConsumption
import com.dannylombardo.gpstracker.ui.theme.apple
import java.time.ZoneId

private const val FILE = "economy_drop"

private fun dismissedFor(context: Context, carId: Long): Long =
    context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getLong("dismissed_$carId", -1)

/**
 * Shown on a car in the Garage when its last two tanks were clearly thirstier than usual
 * (see [EconomyDrop]), with cheap things to check. Dismissing hides it until the next full
 * tank is still bad.
 */
@Composable
internal fun EconomyDropCard(g: CarGarage) {
    val context = LocalContext.current
    var dismissed by remember(g.car.id) { mutableStateOf(dismissedFor(context, g.car.id)) }
    val alert = remember(g.economy.intervals) { EconomyDrop.check(g.economy.intervals, ZoneId.systemDefault()) }
    if (alert == null || alert.latestFuelUpId == dismissed) return
    GlassCard(contentPadding = PaddingValues(20.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(gs(R.string.gar_is_using_more_fuel, g.car.name), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.apple.orange)
            Text(
                gs(R.string.gar_the_last_two_tanks_averaged_about_more, formatConsumption(alert.recentLitresPer100Km), alert.percentWorse) +
                    (if (alert.sameSeason) gs(R.string.gar_this_cars_usual_for_this_time_of) else gs(R.string.gar_this_cars_usual)) +
                    gs(R.string.gar_cheap_things_to_check_first, formatConsumption(alert.usualLitresPer100Km)),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            EconomyDrop.likelyCauses.forEach { cause ->
                Text("• $cause", style = MaterialTheme.typography.bodyMedium)
            }
            TintedButton(
                gs(R.string.gar_dismiss),
                onClick = {
                    context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit { putLong("dismissed_${g.car.id}", alert.latestFuelUpId) }
                    dismissed = alert.latestFuelUpId
                },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
