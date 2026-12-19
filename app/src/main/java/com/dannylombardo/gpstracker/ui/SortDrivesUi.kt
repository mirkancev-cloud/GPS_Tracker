package com.dannylombardo.gpstracker.ui

import com.dannylombardo.gpstracker.R
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.WorkOutline
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dannylombardo.gpstracker.data.SortReminder
import com.dannylombardo.gpstracker.data.Trip
import com.dannylombardo.gpstracker.data.TripPurpose
import com.dannylombardo.gpstracker.data.TripRepository
import com.dannylombardo.gpstracker.garage.SortReminderAlarm
import com.dannylombardo.gpstracker.ui.theme.apple
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/**
 * The quick "business or personal?" list the evening reminder opens: this week's drives
 * that aren't marked yet, one tap each. A drive leaves the list the moment it's marked;
 * the reason for a business drive can be added later on its own page.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SortDrivesSheet(viewModel: MainViewModel) {
    val open by QuickRequests.sortDrives.collectAsStateWithLifecycle()
    if (!open) return
    val context = LocalContext.current
    val all by remember { TripRepository.get(context).observeFinishedTrips() }.collectAsStateWithLifecycle(initialValue = null)
    val zone = ZoneId.systemDefault()
    val unsorted = all?.let { SortReminder.unsortedSince(it, LocalDate.now(zone).minusDays(SortReminder.LIST_DAYS - 1), zone) }
    val labels = LocalDriveLabels.current
    val close = {
        QuickRequests.sortDrives.value = false
        SortReminderAlarm.dismiss(context)
    }
    ModalBottomSheet(onDismissRequest = close, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.drv_sort_title), style = MaterialTheme.typography.titleLarge)
            when {
                unsorted == null -> Unit
                unsorted.isEmpty() -> {
                    Text(
                        stringResource(R.string.drv_sort_all_done),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    PrimaryButton(stringResource(R.string.drv_done), onClick = close, modifier = Modifier.fillMaxWidth())
                }
                else -> {
                    Text(
                        pluralStringResource(R.plurals.drv_sort_waiting, unsorted.size, unsorted.size),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(unsorted, key = { it.id }) { trip ->
                            SortRow(
                                trip,
                                label = labels[trip.id],
                                onPick = { viewModel.setPurpose(trip.id, it, null) },
                                onOpen = {
                                    close()
                                    viewModel.openTrip(trip.id)
                                },
                                modifier = Modifier.animateItem(),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SortRow(trip: Trip, label: String?, onPick: (TripPurpose) -> Unit, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    GlassCard(modifier = modifier, onClick = onOpen) {
        Text(
            label ?: manualRouteLabel(trip) ?: "${formatTime(trip.startTime)} – ${formatTime(trip.endTime ?: trip.startTime)}",
            style = MaterialTheme.typography.titleSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            "${formatDayHeading(localDateOf(trip.startTime))} · ${formatTime(trip.startTime)} · ${formatKm(trip.distanceMeters)}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            PrimaryButton(TripPurpose.BUSINESS.label, onClick = { onPick(TripPurpose.BUSINESS) }, modifier = Modifier.weight(1f))
            TintedButton(TripPurpose.PERSONAL.label, onClick = { onPick(TripPurpose.PERSONAL) }, modifier = Modifier.weight(1f))
        }
    }
}

/** Settings rows for the evening reminder: on or off, and what time it comes. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SortReminderSettings() {
    val context = LocalContext.current
    var on by remember(context) { mutableStateOf(SortReminderAlarm.isEnabled(context)) }
    var minutes by remember(context) { mutableIntStateOf(SortReminderAlarm.minutes(context)) }
    var picking by remember { mutableStateOf(false) }
    val toggle = { value: Boolean ->
        on = value
        SortReminderAlarm.setEnabled(context, value)
    }
    GroupedSection(
        footer = stringResource(R.string.drv_sort_reminder_footer),
    ) {
        GroupedRow(
            stringResource(R.string.drv_sort_reminder),
            icon = Icons.Rounded.WorkOutline,
            iconColor = MaterialTheme.apple.orange,
            onClick = { toggle(!on) },
            trailing = { AppSwitch(checked = on, onCheckedChange = toggle) },
        )
        if (on) {
            RowDivider()
            GroupedRow(
                stringResource(R.string.drv_sort_remind_at),
                icon = Icons.Rounded.Schedule,
                iconColor = MaterialTheme.apple.blue,
                onClick = { picking = true },
                trailing = {
                    Text(
                        LocalTime.of(minutes / 60, minutes % 60).format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                },
            )
        }
    }
    if (picking) {
        val state = rememberTimePickerState(initialHour = minutes / 60, initialMinute = minutes % 60)
        AlertDialog(
            onDismissRequest = { picking = false },
            confirmButton = {
                TextButton(onClick = {
                    picking = false
                    minutes = state.hour * 60 + state.minute
                    SortReminderAlarm.setMinutes(context, minutes)
                }) { Text(stringResource(R.string.drv_set)) }
            },
            dismissButton = { TextButton(onClick = { picking = false }) { Text(stringResource(R.string.drv_cancel)) } },
            text = { TimePicker(state) },
        )
    }
}
