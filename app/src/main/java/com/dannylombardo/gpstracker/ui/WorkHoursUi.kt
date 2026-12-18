package com.dannylombardo.gpstracker.ui

import android.app.TimePickerDialog
import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Work
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.dannylombardo.gpstracker.tracking.WorkHours
import com.dannylombardo.gpstracker.tracking.WorkHoursAutopilot
import com.dannylombardo.gpstracker.tracking.WorkHoursRule
import com.dannylombardo.gpstracker.ui.theme.apple
import java.time.DayOfWeek

/**
 * Settings for the work-hours autopilot: a switch, the work days and the start and end time.
 * Keeps its own state and saves every change straight away.
 */
@Composable
internal fun WorkHoursSection() {
    val context = LocalContext.current
    var hours by remember { mutableStateOf(WorkHoursAutopilot.load(context)) }
    fun change(next: WorkHours) {
        hours = next
        WorkHoursAutopilot.save(context, next)
    }
    fun pickTime(current: Int, onPicked: (Int) -> Unit) {
        TimePickerDialog(context, { _, hour, minute -> onPicked(hour * 60 + minute) }, current / 60, current % 60, DateFormat.is24HourFormat(context)).show()
    }

    GroupedSection(
        header = "Work hours",
        footer = if (hours.enabled) {
            "Drives that start in these hours are marked Business for the tax logbook, others Personal. " +
                "Drives you marked yourself are never changed, and you can change any drive on its page."
        } else {
            "Turn on to have drives during your work hours marked Business by themselves."
        },
    ) {
        GroupedRow(
            "Mark work drives as Business",
            icon = Icons.Rounded.Work,
            iconColor = MaterialTheme.apple.indigo,
            subtitle = if (hours.enabled) {
                "${WorkHoursRule.describeDays(hours.days)}, ${WorkHoursRule.formatMinute(hours.startMinute)} to ${WorkHoursRule.formatMinute(hours.endMinute)}"
            } else {
                "Off"
            },
            onClick = { change(hours.copy(enabled = !hours.enabled)) },
            trailing = { AppSwitch(checked = hours.enabled, onCheckedChange = { change(hours.copy(enabled = it)) }) },
        )
        if (hours.enabled) {
            RowDivider(16.dp)
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                DayOfWeek.entries.forEach { day ->
                    val on = day in hours.days
                    Box(
                        Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(if (on) MaterialTheme.colorScheme.primary else MaterialTheme.apple.fill)
                            .clickable { change(hours.copy(days = if (on) hours.days - day else hours.days + day)) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            day.name.take(1) + day.name.substring(1, 2).lowercase(),
                            style = MaterialTheme.typography.labelLarge,
                            color = if (on) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            RowDivider(16.dp)
            GroupedRow(
                "Starts",
                value = WorkHoursRule.formatMinute(hours.startMinute),
                showChevron = true,
                onClick = { pickTime(hours.startMinute) { change(hours.copy(startMinute = it)) } },
            )
            RowDivider(16.dp)
            GroupedRow(
                "Ends",
                value = WorkHoursRule.formatMinute(hours.endMinute),
                subtitle = if (hours.endMinute < hours.startMinute) "The next morning" else null,
                showChevron = true,
                onClick = { pickTime(hours.endMinute) { change(hours.copy(endMinute = it)) } },
            )
        }
    }
}
