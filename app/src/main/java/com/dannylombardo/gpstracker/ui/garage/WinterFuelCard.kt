package com.dannylombardo.gpstracker.ui.garage

import com.dannylombardo.gpstracker.R
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.dp
import com.dannylombardo.gpstracker.garage.WinterFuel
import com.dannylombardo.gpstracker.ui.GlassCard
import com.dannylombardo.gpstracker.ui.formatConsumption
import com.dannylombardo.gpstracker.ui.formatMoney
import java.time.ZoneId
import kotlin.math.roundToInt

/**
 * On the Fuel plan page, once the car has full tanks in both seasons: how much thirstier it
 * really is in winter, what that costs a month, and why. Shows nothing until then.
 */
@Composable
internal fun WinterFuelCard(g: CarGarage) {
    val penalty = remember(g.economy.intervals) {
        WinterFuel.penalty(g.economy.intervals, g.economy.averagePricePerLitre, ZoneId.systemDefault())
    } ?: return
    GlassCard {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(gs(R.string.gar_winter_fuel_penalty), style = MaterialTheme.typography.titleMedium)
            if (penalty.percentMore <= 0) {
                Text(
                    gs(R.string.gar_uses_about_the_same_in_winter_as, g.car.name, formatConsumption(penalty.winterLitresPer100Km), formatConsumption(penalty.summerLitresPer100Km)),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                return@Column
            }
            Text(
                gs(R.string.gar_from_december_to_march_uses, g.car.name, formatConsumption(penalty.winterLitresPer100Km)) +
                    gs(R.string.gar_against_from_june_to_september_more, formatConsumption(penalty.summerLitresPer100Km), penalty.percentMore),
                style = MaterialTheme.typography.bodyMedium,
            )
            val litres = penalty.extraLitresPerMonth.roundToInt()
            Text(
                gs(R.string.gar_over_the_km_you_drive_in_a, penalty.winterKmPerMonth.roundToInt(), litres) +
                    (penalty.extraCostPerMonth?.let { gs(R.string.gar_or_a_month_at_your_usual_price, formatMoney(it)) } ?: "") + ".",
                style = MaterialTheme.typography.bodyMedium,
            )
            WinterFuel.reasons.forEach { reason ->
                Text("• $reason", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
