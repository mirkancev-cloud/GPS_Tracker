package com.dannylombardo.gpstracker.ui

import com.dannylombardo.gpstracker.R
import androidx.compose.ui.res.stringResource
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
            }) { Text(stringResource(R.string.drv_snow_cancel)) }
        } else {
            TintedButton(stringResource(R.string.drv_snow_reminder), icon = Icons.Rounded.AcUnit, modifier = Modifier.fillMaxWidth(), onClick = { picking = true }, color = MaterialTheme.apple.blue)
        }
    }
    if (!picking) return
    val state = rememberTimePickerState(initialHour = 19, initialMinute = 0)
    val operationAt = SnowRemoval.operationAt(today.plusDays(dayOffset.toLong()), state.hour * 60 + state.minute, zone)
    val valid = SnowRemoval.isValid(operationAt, System.currentTimeMillis())
    AlertDialog(
        onDismissRequest = { picking = false },
        title = { Text(stringResource(R.string.drv_snow_when)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    stringResource(R.string.drv_snow_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(stringResource(R.string.drv_today), stringResource(R.string.drv_tomorrow), stringResource(R.string.drv_snow_in_2_days)).forEachIndexed { i, label -> Capsule(label, selected = dayOffset == i, onClick = { dayOffset = i }) }
                }
                TimePicker(state)
                Text(stringResource(R.string.drv_snow_remind_me), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SnowRemoval.LEADS.forEach { m -> Capsule(if (m >= 60) stringResource(R.string.drv_snow_hours_before, m / 60) else stringResource(R.string.drv_snow_minutes_before, m), selected = lead == m, onClick = { lead = m }) }
                }
                if (!valid) {
                    Text(stringResource(R.string.drv_snow_passed), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.apple.red, modifier = Modifier.padding(top = 2.dp))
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
            ) { Text(stringResource(R.string.drv_snow_set)) }
        },
        dismissButton = { TextButton(onClick = { picking = false }) { Text(stringResource(R.string.drv_cancel)) } },
    )
}
