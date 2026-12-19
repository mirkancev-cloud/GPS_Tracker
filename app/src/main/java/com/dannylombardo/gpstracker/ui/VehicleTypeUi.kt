package com.dannylombardo.gpstracker.ui

import com.dannylombardo.gpstracker.R
import androidx.compose.ui.res.stringResource
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Snowmobile
import androidx.compose.material.icons.rounded.Terrain
import androidx.compose.material.icons.rounded.TwoWheeler
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dannylombardo.gpstracker.garage.VehicleType
import com.dannylombardo.gpstracker.garage.VehicleTypes

/** The icon for a kind of vehicle. */
internal val VehicleType.icon: ImageVector
    get() = when (this) {
        VehicleType.CAR -> Icons.Rounded.DirectionsCar
        VehicleType.MOTORCYCLE -> Icons.Rounded.TwoWheeler
        VehicleType.SNOWMOBILE -> Icons.Rounded.Snowmobile
        VehicleType.ATV -> Icons.Rounded.Terrain
    }

/** What kind of vehicle [carId] is, kept up to date while it's on screen. */
@Composable
internal fun rememberVehicleType(carId: Long?): VehicleType {
    val context = LocalContext.current
    val types by remember { VehicleTypes.all(context) }.collectAsStateWithLifecycle()
    return carId?.let { types?.get(it) } ?: VehicleType.CAR
}

/** The "what kind of vehicle is it?" choices, for a car's ⋮ menu on the Cars page. */
@Composable
internal fun VehicleTypeMenuItems(carId: Long, onPicked: () -> Unit) {
    val context = LocalContext.current
    val current = rememberVehicleType(carId)
    HorizontalDivider()
    VehicleType.entries.forEach { type ->
        DropdownMenuItem(
            text = { Text(type.label) },
            leadingIcon = { Icon(type.icon, contentDescription = null) },
            trailingIcon = { if (type == current) Icon(Icons.Rounded.Check, contentDescription = stringResource(R.string.fuel_picked)) },
            onClick = {
                VehicleTypes.set(context, carId, type)
                onPicked()
            },
        )
    }
}
