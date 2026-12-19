package com.dannylombardo.gpstracker.ui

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
        header = "Optional extras",
        footer = "All off unless you turn them on. Calendar events are read on this phone only and never stored. " +
            "Speed limits come from OpenStreetMap, can be wrong or missing, and aren't official; the route's coordinates are sent to look them up. " +
            "Automation lets apps like Tasker start or stop a drive and mark the last one, only with your secret token; they can't read your drives.",
    ) {
        GroupedRow(
            "Business suggestions from my calendar",
            icon = Icons.Rounded.Event,
            iconColor = MaterialTheme.apple.red,
            subtitle = if (calendar) "A drive near a calendar event offers its title as the reason" else "Off",
            onClick = { setCalendar(!calendar) },
            trailing = { AppSwitch(checked = calendar, onCheckedChange = ::setCalendar) },
        )
        RowDivider()
        GroupedRow(
            "Speed-limit check",
            icon = Icons.Rounded.Speed,
            iconColor = MaterialTheme.apple.orange,
            subtitle = if (limits) "Each drive's page shows time over the mapped limits" else "Off",
            onClick = { setLimits(!limits) },
            trailing = { AppSwitch(checked = limits, onCheckedChange = ::setLimits) },
        )
        RowDivider()
        GroupedRow(
            "Automation (Tasker, Assistant)",
            icon = Icons.Rounded.SettingsRemote,
            iconColor = MaterialTheme.apple.indigo,
            subtitle = if (automation) "Other apps can start and stop drives; see the README for the intents" else "Off",
            onClick = { setAutomation(!automation) },
            trailing = { AppSwitch(checked = automation, onCheckedChange = ::setAutomation) },
        )
        if (automation) {
            var token by remember { mutableStateOf(Automation.token(context)) }
            var rejected by remember { mutableStateOf(Automation.rejectedCount(context)) }
            val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
            RowDivider()
            GroupedRow(
                "Secret token: $token",
                subtitle = "Every command must include this as the extra \"token\". Tap to copy." +
                    if (rejected > 0) " $rejected command${if (rejected == 1) "" else "s"} with a wrong or missing token ${if (rejected == 1) "was" else "were"} ignored." else "",
                onClick = { clipboard.setText(androidx.compose.ui.text.AnnotatedString(token)) },
            )
            RowDivider()
            GroupedRow(
                "Make a new token",
                subtitle = "Automations using the old one stop working until you update them",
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
            Text("A business drive?", style = MaterialTheme.typography.titleMedium)
            Text(
                "Your calendar had \"$reason\" around this drive. Mark it Business with that as the reason?",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PrimaryButton("Mark Business", onClick = { onAccept(reason) }, modifier = Modifier.weight(1f))
                TintedButton(
                    "No",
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
        header = "Speed limits",
        footer = "An estimate from OpenStreetMap, not an official record. Mapped limits can be wrong, out of date or missing, " +
            "and a small margin is allowed for GPS error. It doesn't affect the drive's score.",
    ) {
        val r = result
        if (r != null) {
            GroupedRow(
                SpeedLimits.describe(r),
                subtitle = if (r.knownMillis > 0) "Limits were mapped for ${r.knownPercent}% of the drive" else null,
            )
        } else {
            GroupedRow(
                when {
                    busy -> "Checking…"
                    failed -> "Couldn't reach OpenStreetMap"
                    else -> "Check this drive"
                },
                subtitle = if (failed) "It will be tried again later, or tap to retry now" else "Looks up the posted limits along the route",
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
