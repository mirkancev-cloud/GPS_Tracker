package com.dannylombardo.gpstracker.ui

import com.dannylombardo.gpstracker.R
import androidx.compose.ui.res.stringResource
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
        header = stringResource(R.string.drv_crash_channel),
        footer = stringResource(R.string.drv_crash_settings_footer, CrashAlert.COUNTDOWN_SECONDS),
    ) {
        GroupedRow(
            stringResource(R.string.drv_crash_channel),
            icon = Icons.Rounded.Warning,
            iconColor = MaterialTheme.apple.red,
            subtitle = when {
                !settings.enabled -> stringResource(R.string.drv_off)
                settings.number == null -> stringResource(R.string.drv_crash_add_number)
                else -> stringResource(R.string.drv_crash_on)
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
                    label = { Text(stringResource(R.string.drv_crash_contact_name)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = settings.contactNumber,
                    onValueChange = { change(settings.copy(contactNumber = it.take(24))) },
                    label = { Text(stringResource(R.string.drv_crash_contact_number)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            RowDivider(16.dp)
            GroupedRow(
                stringResource(R.string.drv_crash_dial_instead),
                subtitle = if (settings.callInstead) stringResource(R.string.drv_crash_dial_hint) else stringResource(R.string.drv_crash_message_hint),
                onClick = { change(settings.copy(callInstead = !settings.callInstead)) },
                trailing = { AppSwitch(checked = settings.callInstead, onCheckedChange = { change(settings.copy(callInstead = it)) }) },
            )
            RowDivider(16.dp)
            GroupedRow(
                stringResource(R.string.drv_crash_test),
                subtitle = stringResource(R.string.drv_crash_test_hint),
                showChevron = true,
                onClick = { CrashAlert.start(context, null, null, isTest = true) },
            )
        }
    }
}
