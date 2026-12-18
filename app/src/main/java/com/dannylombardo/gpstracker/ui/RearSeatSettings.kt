package com.dannylombardo.gpstracker.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AirlineSeatReclineNormal
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.dannylombardo.gpstracker.tracking.RearSeatCheck
import com.dannylombardo.gpstracker.ui.theme.apple

/** The Settings switch for the rear-seat reminder. Off by default. */
@Composable
internal fun RearSeatSettings() {
    val context = LocalContext.current
    var on by remember(context) { mutableStateOf(RearSeatCheck.isOn(context)) }
    val set = { value: Boolean ->
        on = value
        RearSeatCheck.setOn(context, value)
    }
    GroupedSection(
        footer = "A notification when a drive ends: check the back seat for a child, a pet or anything left behind. " +
            "It's only a reminder. It can arrive a few minutes after you park, or not at all if the phone is off or the drive wasn't recorded, so never rely on it.",
    ) {
        GroupedRow(
            "Rear-seat check",
            icon = Icons.Rounded.AirlineSeatReclineNormal,
            iconColor = MaterialTheme.apple.red,
            onClick = { set(!on) },
            trailing = { AppSwitch(checked = on, onCheckedChange = set) },
        )
    }
}
