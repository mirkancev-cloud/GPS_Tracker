package com.dannylombardo.gpstracker.ui

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.dannylombardo.gpstracker.garage.FuelSplit
import com.dannylombardo.gpstracker.ui.theme.tabular

/**
 * "Split the fuel" on a drive's page: how many were in the car, what each owes for this
 * drive's fuel, and a button to send them the sum.
 */
@Composable
internal fun SplitCostCard(tripId: Long, distanceMeters: Double, litresPer100Km: Double, pricePerLitre: Double) {
    val context = LocalContext.current
    var people by rememberSaveable(tripId) { mutableIntStateOf(FuelSplit.MIN_PEOPLE) }
    val cost = FuelSplit.driveCost(distanceMeters, litresPer100Km, pricePerLitre)
    GlassCard {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Split the fuel", style = MaterialTheme.typography.titleMedium)
            Text(
                "About ${formatMoney(cost)} of fuel: ${formatKm(distanceMeters)} at ${formatConsumption(litresPer100Km)} " +
                    "and ${formatPricePerLitre(pricePerLitre)}, your last price.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                FilledTonalIconButton(onClick = { people-- }, enabled = people > FuelSplit.MIN_PEOPLE) {
                    Icon(Icons.Rounded.Remove, contentDescription = "Fewer people")
                }
                Text(
                    "$people people",
                    style = MaterialTheme.typography.titleMedium.tabular(),
                    modifier = Modifier.padding(horizontal = 12.dp),
                )
                FilledTonalIconButton(onClick = { people++ }, enabled = people < FuelSplit.MAX_PEOPLE) {
                    Icon(Icons.Rounded.Add, contentDescription = "More people")
                }
                Spacer(Modifier.weight(1f))
                Column(horizontalAlignment = Alignment.End) {
                    Text(formatMoney(FuelSplit.share(cost, people)), style = MaterialTheme.typography.titleLarge.tabular())
                    Text("each", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            TintedButton(
                "Share",
                icon = Icons.Rounded.Share,
                onClick = {
                    val text = FuelSplit.message(distanceMeters, cost, people, ::formatMoney)
                    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
                    context.startActivity(Intent.createChooser(send, "Split the fuel"))
                },
            )
        }
    }
}

