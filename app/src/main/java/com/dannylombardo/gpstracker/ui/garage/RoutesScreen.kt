package com.dannylombardo.gpstracker.ui.garage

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

    GarageList(title = "Your routes", subtitle = "Usual and shortest times", onBack = onBack) {
        item {
            GroupedSection(
                header = "Time to leave",
                footer = when {
                    habit == null -> "Once you leave on the same route at about the same time a few times, a reminder can tell you when it's that time."
                    else -> "You usually leave for ${vm.placeNameAt(habit.route.endLat, habit.route.endLon, "this route's destination")} around " +
                        "${LeaveReminder.formatMinute(habit.minuteOfDay)}. The reminder comes ${LeaveReminder.LEAD_MINUTES} minutes before, on the days you usually go."
                },
            ) {
                GroupedRow(
                    "Remind me when it's time to leave",
                    icon = Icons.Rounded.Notifications,
                    iconColor = MaterialTheme.apple.orange,
                    subtitle = if (remind) "On" else "Off",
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
                header = "Routes driven 3 times or more",
                footer = "Times are door to door. Traffic and lights make the difference; nothing here is a target.",
            ) {
                if (routes.isEmpty()) {
                    GroupedRow("No regular routes yet", subtitle = "They appear after three drives between the same two places.")
                }
                routes.forEachIndexed { index, route ->
                    if (index > 0) RowDivider()
                    GroupedRow(
                        vm.placeNameAt(route.startLat, route.startLon, "Start") + " to " + vm.placeNameAt(route.endLat, route.endLon, "destination"),
                        icon = Icons.Rounded.Route,
                        iconColor = MaterialTheme.apple.blue,
                        subtitle = "${route.count} drives · usual ${formatDuration(route.usualMillis)} · shortest ${formatDuration(route.shortest.durationMillis)}",
                        showChevron = true,
                        // Opens the most recent drive on the route.
                        onClick = { onOpenTrip(route.legs.maxBy { it.startTime }.tripId) },
                    )
                }
            }
        }
    }
}
