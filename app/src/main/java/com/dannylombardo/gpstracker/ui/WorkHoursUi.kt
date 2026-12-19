package com.dannylombardo.gpstracker.ui

import com.dannylombardo.gpstracker.tracking.ContextWords
import com.dannylombardo.gpstracker.R
import androidx.compose.ui.res.stringResource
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
        header = stringResource(R.string.drv_work_header),
        footer = if (hours.enabled) {
            stringResource(R.string.drv_work_footer_on)
        } else {
            stringResource(R.string.drv_work_footer_off)
        },
    ) {
        GroupedRow(
            stringResource(R.string.drv_work_switch),
            icon = Icons.Rounded.Work,
            iconColor = MaterialTheme.apple.indigo,
            subtitle = if (hours.enabled) {
                    stringResource(R.string.drv_work_summary, WorkHoursRule.describeDays(hours.days, ContextWords(context)), WorkHoursRule.formatMinute(hours.startMinute), WorkHoursRule.formatMinute(hours.endMinute))
            } else {
                    stringResource(R.string.drv_off)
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
                                // "Mo" in English, "lu" in French.
                                day.getDisplayName(java.time.format.TextStyle.SHORT, ContextWords(context).locale).take(2),
                            style = MaterialTheme.typography.labelLarge,
                            color = if (on) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            RowDivider(16.dp)
            GroupedRow(
                stringResource(R.string.drv_work_starts),
                value = WorkHoursRule.formatMinute(hours.startMinute),
                showChevron = true,
                onClick = { pickTime(hours.startMinute) { change(hours.copy(startMinute = it)) } },
            )
            RowDivider(16.dp)
            GroupedRow(
                stringResource(R.string.drv_work_ends),
                value = WorkHoursRule.formatMinute(hours.endMinute),
                subtitle = if (hours.endMinute < hours.startMinute) stringResource(R.string.drv_work_next_morning) else null,
                showChevron = true,
                onClick = { pickTime(hours.endMinute) { change(hours.copy(endMinute = it)) } },
            )
        }
    }
}
