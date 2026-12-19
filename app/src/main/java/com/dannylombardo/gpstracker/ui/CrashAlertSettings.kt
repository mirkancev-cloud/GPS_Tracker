package com.dannylombardo.gpstracker.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.dannylombardo.gpstracker.tracking.CrashAlert
import com.dannylombardo.gpstracker.ui.theme.apple

/**
 * Settings for crash alert: off by default, and it only watches once a contact's number is
 * typed in. The number is typed, not picked, so the app needs no access to contacts.
 */
@Composable
internal fun CrashAlertSection() {
    val context = LocalContext.current
    var settings by remember { mutableStateOf(CrashAlert.settings(context)) }
    fun change(next: CrashAlert.Settings) {
        settings = next
        CrashAlert.save(context, next)
    }
    GroupedSection(
        header = "Crash alert",
        footer = "After a hard impact at speed followed by a standstill, a loud ${CrashAlert.COUNTDOWN_SECONDS}-second countdown starts. " +
            "If you don't tap \"I'm OK\", a message with your last known location opens for you to send to your contact. " +
            "Driven never sends a message, places a call or contacts 911 by itself. It can miss crashes and can go off by mistake: " +
            "it is not an emergency service. It starts with the next drive after you turn it on.",
    ) {
        GroupedRow(
            "Crash alert",
            icon = Icons.Rounded.Warning,
            iconColor = MaterialTheme.apple.red,
            subtitle = when {
                !settings.enabled -> "Off"
                settings.number == null -> "Add your contact's number below to start"
                else -> "On during recorded drives"
            },
            onClick = { change(settings.copy(enabled = !settings.enabled)) },
            trailing = { AppSwitch(checked = settings.enabled, onCheckedChange = { change(settings.copy(enabled = it)) }) },
        )
        if (settings.enabled) {
            RowDivider(16.dp)
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = settings.contactName,
                    onValueChange = { change(settings.copy(contactName = it.take(40))) },
                    label = { Text("Contact's name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = settings.contactNumber,
                    onValueChange = { change(settings.copy(contactNumber = it.take(24))) },
                    label = { Text("Contact's phone number") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            RowDivider(16.dp)
            GroupedRow(
                "Open the dial screen instead of a message",
                subtitle = if (settings.callInstead) "The contact's number is typed in for you to call" else "A text message is filled in for you to send",
                onClick = { change(settings.copy(callInstead = !settings.callInstead)) },
                trailing = { AppSwitch(checked = settings.callInstead, onCheckedChange = { change(settings.copy(callInstead = it)) }) },
            )
            RowDivider(16.dp)
            GroupedRow(
                "Test the alert",
                subtitle = "Sounds the alarm and shows the countdown. Nothing is opened or sent.",
                showChevron = true,
                onClick = { CrashAlert.start(context, null, null, isTest = true) },
            )
        }
    }
}
