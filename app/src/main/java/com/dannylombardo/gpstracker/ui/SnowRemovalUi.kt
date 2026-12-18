package com.dannylombardo.gpstracker.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.dannylombardo.gpstracker.garage.Parking
import com.dannylombardo.gpstracker.garage.SnowRemoval
import com.dannylombardo.gpstracker.garage.SnowRemovalReminder
import com.dannylombardo.gpstracker.ui.theme.apple
import java.time.LocalDate
import java.time.ZoneId

/**
 * On the "Parked here" card: set a reminder to move the car before snow removal. The time
 * is typed from the street signs or the city's notice (the app doesn't look it up), and
 * the reminder drops itself if the car moves first.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SnowRemovalRow(spot: Parking.Spot, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val zone = ZoneId.systemDefault()
    val today = LocalDate.now(zone)
    // A reminder left over from an earlier parking spot isn't this one's.
    var plan by remember(spot.tripId) { mutableStateOf(SnowRemovalReminder.plan(context)?.takeIf { it.tripId == spot.tripId }) }
    var picking by remember { mutableStateOf(false) }
    var dayOffset by remember { mutableIntStateOf(0) }
    var lead by remember { mutableIntStateOf(SnowRemoval.DEFAULT_LEAD) }
    Column(modifier) {
        val set = plan
        if (set != null) {
            Text(SnowRemoval.summary(set, zone, today), style = MaterialTheme.typography.bodyMedium)
            TextButton(onClick = {
                SnowRemovalReminder.clear(context)
                plan = null
            }) { Text("Cancel reminder") }
        } else {
            TintedButton("Snow removal reminder", icon = Icons.Rounded.AcUnit, modifier = Modifier.fillMaxWidth(), onClick = { picking = true }, color = MaterialTheme.apple.blue)
        }
    }
    if (!picking) return
    val state = rememberTimePickerState(initialHour = 19, initialMinute = 0)
    val operationAt = SnowRemoval.operationAt(today.plusDays(dayOffset.toLong()), state.hour * 60 + state.minute, zone)
    val valid = SnowRemoval.isValid(operationAt, System.currentTimeMillis())
    AlertDialog(
        onDismissRequest = { picking = false },
        title = { Text("When does snow removal start?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Take the time from the orange signs on the street or the city's notice. Driven doesn't look it up.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Today", "Tomorrow", "In 2 days").forEachIndexed { i, label -> Capsule(label, selected = dayOffset == i, onClick = { dayOffset = i }) }
                }
                TimePicker(state)
                Text("Remind me", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SnowRemoval.LEADS.forEach { m -> Capsule(if (m >= 60) "${m / 60} h before" else "$m min before", selected = lead == m, onClick = { lead = m }) }
                }
                if (!valid) {
                    Text("That time has already passed.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.apple.red, modifier = Modifier.padding(top = 2.dp))
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = valid,
                onClick = {
                    val made = SnowRemoval.Plan(spot.tripId, operationAt, lead)
                    SnowRemovalReminder.set(context, made)
                    plan = made
                    picking = false
                },
            ) { Text("Set reminder") }
        },
        dismissButton = { TextButton(onClick = { picking = false }) { Text("Cancel") } },
    )
}
