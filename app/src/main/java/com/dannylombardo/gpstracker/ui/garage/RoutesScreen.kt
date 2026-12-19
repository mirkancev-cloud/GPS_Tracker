package com.dannylombardo.gpstracker.ui.garage

import com.dannylombardo.gpstracker.R
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dannylombardo.gpstracker.garage.LeaveReminder
import com.dannylombardo.gpstracker.garage.LeaveReminderAlarm
import com.dannylombardo.gpstracker.ui.AppSwitch
import com.dannylombardo.gpstracker.ui.GroupedRow
import com.dannylombardo.gpstracker.ui.GroupedSection
import com.dannylombardo.gpstracker.ui.RowDivider
import com.dannylombardo.gpstracker.ui.formatDuration
import com.dannylombardo.gpstracker.ui.theme.apple
import java.time.ZoneId

/**
 * "Your routes": every route driven three times or more with its usual and shortest
 * door-to-door time, and the optional time-to-leave reminder for the most regular one.
 */
@Composable
internal fun RoutesScreen(vm: GarageViewModel, onBack: () -> Unit, onOpenTrip: (Long) -> Unit) {
    val context = LocalContext.current
    val routes by vm.routes.collectAsStateWithLifecycle()
    var remind by remember { mutableStateOf(LeaveReminderAlarm.isEnabled(context)) }
    val habit = remember(routes) { LeaveReminder.habit(routes, ZoneId.systemDefault()) }

    GarageList(title = gs(R.string.gar_your_routes), subtitle = gs(R.string.gar_usual_and_shortest_times), onBack = onBack) {
        item {
            GroupedSection(
                header = gs(R.string.gar_time_to_leave),
                footer = when {
                    habit == null -> gs(R.string.gar_once_you_leave_on_the_same_route)
                    else -> gs(R.string.gar_you_usually_leave_for_around, vm.placeNameAt(habit.route.endLat, habit.route.endLon, gs(R.string.gar_this_routes_destination))) +
                        gs(R.string.gar_the_reminder_comes_minutes_before_on_the, LeaveReminder.formatMinute(habit.minuteOfDay), LeaveReminder.LEAD_MINUTES)
                },
            ) {
                GroupedRow(
                    gs(R.string.gar_remind_me_when_its_time_to_leave),
                    icon = Icons.Rounded.Notifications,
                    iconColor = MaterialTheme.apple.orange,
                    subtitle = if (remind) gs(R.string.gar_on) else gs(R.string.gar_off),
                    onClick = {
                        remind = !remind
                        LeaveReminderAlarm.setEnabled(context, remind)
                    },
                    trailing = {
                        AppSwitch(checked = remind, onCheckedChange = {
                            remind = it
                            LeaveReminderAlarm.setEnabled(context, it)
                        })
                    },
                )
            }
        }
        item {
            GroupedSection(
                header = gs(R.string.gar_routes_driven_3_times_or_more),
                footer = gs(R.string.gar_times_are_door_to_door_traffic_and),
            ) {
                if (routes.isEmpty()) {
                    GroupedRow(gs(R.string.gar_no_regular_routes_yet), subtitle = gs(R.string.gar_they_appear_after_three_drives_between_the))
                }
                routes.forEachIndexed { index, route ->
                    if (index > 0) RowDivider()
                    GroupedRow(
                        vm.placeNameAt(route.startLat, route.startLon, gs(R.string.gar_start)) + gs(R.string.gar_to_2) + vm.placeNameAt(route.endLat, route.endLon, gs(R.string.gar_destination)),
                        icon = Icons.Rounded.Route,
                        iconColor = MaterialTheme.apple.blue,
                        subtitle = gs(R.string.gar_drives_usual_shortest, route.count, formatDuration(route.usualMillis), formatDuration(route.shortest.durationMillis)),
                        showChevron = true,
                        // Opens the most recent drive on the route.
                        onClick = { onOpenTrip(route.legs.maxBy { it.startTime }.tripId) },
                    )
                }
            }
        }
    }
}
