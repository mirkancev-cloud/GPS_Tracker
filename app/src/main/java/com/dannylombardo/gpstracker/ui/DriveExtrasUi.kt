package com.dannylombardo.gpstracker.ui

import com.dannylombardo.gpstracker.tracking.ContextWords
import com.dannylombardo.gpstracker.R
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.SettingsRemote
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.dannylombardo.gpstracker.data.Trip
import com.dannylombardo.gpstracker.data.TripPurpose
import com.dannylombardo.gpstracker.garage.CalendarReader
import com.dannylombardo.gpstracker.garage.CalendarSuggestions
import com.dannylombardo.gpstracker.tracking.Automation
import com.dannylombardo.gpstracker.tracking.SpeedLimitChecks
import com.dannylombardo.gpstracker.tracking.SpeedLimits
import com.dannylombardo.gpstracker.ui.theme.apple
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Settings switches for the three optional extras, all off by default: calendar suggestions, speed limits, automation. */
@Composable
internal fun DriveExtrasSection() {
    val context = LocalContext.current
    var calendar by remember { mutableStateOf(CalendarReader.isEnabled(context) && CalendarReader.hasPermission(context)) }
    var limits by remember { mutableStateOf(SpeedLimitChecks.isEnabled(context)) }
    var automation by remember { mutableStateOf(Automation.isEnabled(context)) }
    // Calendar access is asked for only here, when the switch is turned on.
    val askCalendar = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        CalendarReader.setEnabled(context, granted)
        calendar = granted
    }
    fun setCalendar(on: Boolean) {
        if (on && !CalendarReader.hasPermission(context)) {
            askCalendar.launch(Manifest.permission.READ_CALENDAR)
        } else {
            CalendarReader.setEnabled(context, on)
            calendar = on
        }
    }
    fun setLimits(on: Boolean) {
        SpeedLimitChecks.setEnabled(context, on)
        limits = on
    }
    fun setAutomation(on: Boolean) {
        Automation.setEnabled(context, on)
        automation = on
    }

    GroupedSection(
        header = stringResource(R.string.drv_extras_header),
        footer = stringResource(R.string.drv_extras_footer),
    ) {
        GroupedRow(
            stringResource(R.string.drv_extras_calendar),
            icon = Icons.Rounded.Event,
            iconColor = MaterialTheme.apple.red,
            subtitle = if (calendar) stringResource(R.string.drv_extras_calendar_on) else stringResource(R.string.drv_off),
            onClick = { setCalendar(!calendar) },
            trailing = { AppSwitch(checked = calendar, onCheckedChange = ::setCalendar) },
        )
        RowDivider()
        GroupedRow(
            stringResource(R.string.drv_extras_limits),
            icon = Icons.Rounded.Speed,
            iconColor = MaterialTheme.apple.orange,
            subtitle = if (limits) stringResource(R.string.drv_extras_limits_on) else stringResource(R.string.drv_off),
            onClick = { setLimits(!limits) },
            trailing = { AppSwitch(checked = limits, onCheckedChange = ::setLimits) },
        )
        RowDivider()
        GroupedRow(
            stringResource(R.string.drv_extras_automation),
            icon = Icons.Rounded.SettingsRemote,
            iconColor = MaterialTheme.apple.indigo,
            subtitle = if (automation) stringResource(R.string.drv_extras_automation_on) else stringResource(R.string.drv_off),
            onClick = { setAutomation(!automation) },
            trailing = { AppSwitch(checked = automation, onCheckedChange = ::setAutomation) },
        )
        if (automation) {
            var token by remember { mutableStateOf(Automation.token(context)) }
            var rejected by remember { mutableStateOf(Automation.rejectedCount(context)) }
            val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
            RowDivider()
            GroupedRow(
                stringResource(R.string.drv_extras_token, token),
                subtitle = stringResource(R.string.drv_extras_token_hint) +
                    if (rejected > 0) " " + pluralStringResource(R.plurals.drv_extras_token_rejected, rejected, rejected) else "",
                onClick = { clipboard.setText(androidx.compose.ui.text.AnnotatedString(token)) },
            )
            RowDivider()
            GroupedRow(
                stringResource(R.string.drv_extras_new_token),
                subtitle = stringResource(R.string.drv_extras_new_token_hint),
                titleColor = MaterialTheme.apple.red,
                onClick = {
                    token = Automation.resetToken(context)
                    rejected = 0
                },
            )
        }
    }
}

/**
 * On a drive's page, when calendar suggestions are on and the drive has no business reason
 * yet: offers the title of a calendar event the drive was probably for.
 */
@Composable
internal fun CalendarSuggestionCard(trip: Trip, onAccept: (String) -> Unit) {
    val context = LocalContext.current
    val end = trip.endTime ?: return
    if (trip.tripPurpose == TripPurpose.BUSINESS && !trip.purposeNote.isNullOrBlank()) return
    var hidden by remember(trip.id) { mutableStateOf(CalendarReader.isDeclined(context, trip.id)) }
    val event by produceState<CalendarSuggestions.Event?>(null, trip.id) {
        value = withContext(Dispatchers.IO) {
            val around = CalendarSuggestions.NEAR_MS
            CalendarSuggestions.suggest(trip.startTime, end, CalendarReader.eventsBetween(context, trip.startTime - around, end + around))
        }
    }
    val found = event ?: return
    if (hidden) return
    val reason = CalendarSuggestions.reason(found)
    GlassCard {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(stringResource(R.string.drv_calendar_title), style = MaterialTheme.typography.titleMedium)
            Text(
                stringResource(R.string.drv_calendar_text, reason),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PrimaryButton(stringResource(R.string.drv_calendar_mark), onClick = { onAccept(reason) }, modifier = Modifier.weight(1f))
                TintedButton(
                    stringResource(R.string.drv_no),
                    onClick = {
                        CalendarReader.decline(context, trip.id)
                        hidden = true
                    },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

/** On a drive's page, when the speed-limit check is on: the estimated time over the mapped limits. */
@Composable
internal fun SpeedLimitCard(trip: Trip) {
    val context = LocalContext.current
    if (!remember { SpeedLimitChecks.isEnabled(context) }) return
    val scope = rememberCoroutineScope()
    var result by remember(trip.id) { mutableStateOf(SpeedLimitChecks.resultFor(context, trip.id)) }
    var busy by remember(trip.id) { mutableStateOf(false) }
    var failed by remember(trip.id) { mutableStateOf(false) }
    GroupedSection(
        header = stringResource(R.string.drv_limits_header),
        footer = stringResource(R.string.drv_limits_footer),
    ) {
        val r = result
        if (r != null) {
            GroupedRow(
                SpeedLimits.describe(r, ContextWords(context)),
                subtitle = if (r.knownMillis > 0) stringResource(R.string.drv_limits_known, r.knownPercent) else null,
            )
        } else {
            GroupedRow(
                when {
                    busy -> stringResource(R.string.drv_limits_checking)
                    failed -> stringResource(R.string.drv_limits_failed)
                    else -> stringResource(R.string.drv_limits_check)
                },
                subtitle = if (failed) stringResource(R.string.drv_limits_retry) else stringResource(R.string.drv_limits_looks_up),
                showChevron = !busy,
                onClick = if (busy) {
                    null
                } else {
                    {
                        busy = true
                        failed = false
                        scope.launch {
                            val found = runCatching { SpeedLimitChecks.check(context, trip.id) }.getOrNull()
                            result = found
                            failed = found == null
                            busy = false
                        }
                    }
                },
            )
        }
    }
}
