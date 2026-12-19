package com.dannylombardo.gpstracker.ui

import com.dannylombardo.gpstracker.R
import androidx.compose.ui.res.stringResource
import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dannylombardo.gpstracker.data.CarRepository
import com.dannylombardo.gpstracker.data.SetupChecklist
import com.dannylombardo.gpstracker.data.SetupChecklist.Item
import com.dannylombardo.gpstracker.tracking.BatteryOptimization
import com.dannylombardo.gpstracker.ui.theme.apple

private const val PREFS = "setup_checklist"
private const val KEY_DISMISSED = "dismissed"

private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

/**
 * The first-week checklist on the Drives tab ([SetupChecklist]): progress, and each thing
 * left to do opens where it's done. Draws nothing once it's all done or dismissed.
 */
@Composable
internal fun SetupChecklistCard(viewModel: MainViewModel, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var dismissed by remember { mutableStateOf(prefs(context).getBoolean(KEY_DISMISSED, false)) }
    if (dismissed) return
    val cars by viewModel.cars.collectAsStateWithLifecycle()
    val devices by viewModel.pickedCarDevices.collectAsStateWithLifecycle()
    val fuelUps by viewModel.fuelUps.collectAsStateWithLifecycle()
    val trips by viewModel.trips.collectAsStateWithLifecycle()
    // The battery setting changes outside the app, so look again each time we come back.
    var resumes by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { resumes++ }
    val batteryExempt = remember(resumes) { BatteryOptimization.isIgnoring(context) }
    val state = SetupChecklist.State(
        carNamed = SetupChecklist.carNamed(cars.map { it.name }, CarRepository.DEFAULT_NAME),
        batteryExempt = batteryExempt,
        bluetoothPicked = devices.isNotEmpty(),
        hasFillUp = fuelUps.isNotEmpty(),
        hasSortedDrive = trips.any { it.tripPurpose != null },
    )
    if (!SetupChecklist.shouldShow(state, dismissed)) return
    val done = SetupChecklist.done(state)
    GlassCard(modifier = modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.drv_setup_finish), style = MaterialTheme.typography.titleMedium)
                Text(
                    SetupChecklist.progressLabel(state),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            TextButton(onClick = {
                prefs(context).edit { putBoolean(KEY_DISMISSED, true) }
                dismissed = true
            }) { Text(stringResource(R.string.drv_dismiss)) }
        }
        LinearProgressIndicator(
            progress = { done.size.toFloat() / Item.entries.size },
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 6.dp).clip(CircleShape),
            trackColor = MaterialTheme.apple.fill,
        )
        Item.entries.forEach { item ->
            ChecklistRow(item, isDone = item in done) {
                when (item) {
                    Item.CAR -> viewModel.openCars()
                    Item.BATTERY -> BatteryOptimization.openExemptionScreen(context)
                    // Car Bluetooth is picked in Settings, under drive detection.
                    Item.BLUETOOTH -> viewModel.openSettings()
                    Item.FILL_UP -> viewModel.openFuelUp()
                    Item.SORT_DRIVE -> QuickRequests.sortDrives.value = true
                }
            }
        }
    }
}

@Composable
private fun ChecklistRow(item: Item, isDone: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.small)
            .clickable(enabled = !isDone, onClick = onClick)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            if (isDone) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
            contentDescription = if (isDone) stringResource(R.string.drv_done) else stringResource(R.string.drv_to_do),
            tint = if (isDone) MaterialTheme.apple.green else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(22.dp),
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                item.title,
                style = MaterialTheme.typography.bodyLarge,
                textDecoration = if (isDone) TextDecoration.LineThrough else null,
                color = if (isDone) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
            )
            if (!isDone) {
                Text(item.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (!isDone) {
            Icon(
                Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
