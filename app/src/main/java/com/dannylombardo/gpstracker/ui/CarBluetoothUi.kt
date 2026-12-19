package com.dannylombardo.gpstracker.ui

import com.dannylombardo.gpstracker.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.UnfoldMore
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.dannylombardo.gpstracker.data.Car
import com.dannylombardo.gpstracker.tracking.PairedDevice

/**
 * stringResource(R.string.fuel_bt_title): the phone's paired Bluetooth devices, each with a switch. Once any is
 * picked, only those start or end drives, and each one's drives go to the car chosen for it.
 * Car stereos are listed first; other devices (headphones, watches) are behind a row, in case
 * a car calls itself something else.
 */
@Composable
internal fun PickYourCarsSection(
    devices: List<PairedDevice>,
    picked: Map<String, Long?>,
    cars: List<Car>,
    activeCar: Car?,
    onPick: (address: String, picked: Boolean) -> Unit,
    onCarFor: (address: String, carId: Long) -> Unit,
) {
    var showOthers by remember { mutableStateOf(false) }
    val carStereos = devices.filter { it.isCarStereo || it.address in picked }
    val others = devices.filter { !it.isCarStereo && it.address !in picked }
    val shown = if (showOthers) carStereos + others else carStereos

    GroupedSection(
        header = stringResource(R.string.fuel_bt_title),
        footer = when {
            devices.isEmpty() -> stringResource(R.string.fuel_bt_none)
            picked.isEmpty() -> stringResource(R.string.fuel_bt_nothing_picked)
            else -> stringResource(R.string.fuel_bt_picked)
        },
    ) {
        shown.forEachIndexed { index, device ->
            if (index > 0) RowDivider()
            val isPicked = device.address in picked
            val car = picked[device.address]?.let { id -> cars.firstOrNull { it.id == id } } ?: activeCar
            GroupedRow(
                device.name,
                icon = if (device.isCarStereo) Icons.Rounded.DirectionsCar else Icons.Rounded.Headphones,
                iconColor = if (isPicked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                subtitle = when {
                    isPicked -> null
                    device.isCarStereo -> stringResource(R.string.fuel_bt_stereo)
                    else -> stringResource(R.string.fuel_bt_other)
                },
                trailing = { AppSwitch(checked = isPicked, onCheckedChange = { onPick(device.address, it) }) },
            )
            if (isPicked && cars.isNotEmpty()) {
                Row(Modifier.padding(start = 64.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    ActiveCarPicker(
                        label = stringResource(R.string.fuel_bt_goes_to),
                        cars = cars,
                        active = car,
                        onPick = { onCarFor(device.address, it) },
                    )
                }
            }
        }
        if (others.isNotEmpty() && !showOthers) {
            if (shown.isNotEmpty()) RowDivider()
            GroupedRow(
                stringResource(R.string.fuel_bt_show_others, others.size),
                icon = Icons.Rounded.UnfoldMore,
                iconColor = MaterialTheme.colorScheme.outline,
                onClick = { showOthers = true },
            )
        }
    }
}
