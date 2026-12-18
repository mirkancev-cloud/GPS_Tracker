package com.dannylombardo.gpstracker.ui.garage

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
            Text("Winter fuel penalty", style = MaterialTheme.typography.titleMedium)
            if (penalty.percentMore <= 0) {
                Text(
                    "${g.car.name} uses about the same in winter (${formatConsumption(penalty.winterLitresPer100Km)}) as in summer (${formatConsumption(penalty.summerLitresPer100Km)}).",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                return@Column
            }
            Text(
                "From December to March ${g.car.name} uses ${formatConsumption(penalty.winterLitresPer100Km)}, " +
                    "against ${formatConsumption(penalty.summerLitresPer100Km)} from June to September: ${penalty.percentMore}% more.",
                style = MaterialTheme.typography.bodyMedium,
            )
            val litres = penalty.extraLitresPerMonth.roundToInt()
            Text(
                "Over the ${penalty.winterKmPerMonth.roundToInt()} km you drive in a winter month, that's about $litres L extra" +
                    (penalty.extraCostPerMonth?.let { ", or ${formatMoney(it)} a month at your usual price" } ?: "") + ".",
                style = MaterialTheme.typography.bodyMedium,
            )
            WinterFuel.reasons.forEach { reason ->
                Text("• $reason", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
