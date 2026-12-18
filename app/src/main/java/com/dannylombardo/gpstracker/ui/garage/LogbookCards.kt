package com.dannylombardo.gpstracker.ui.garage

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Work
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.dannylombardo.gpstracker.garage.BusinessRoutes
import com.dannylombardo.gpstracker.garage.LogbookCompleteness
import com.dannylombardo.gpstracker.ui.GlassCard
import com.dannylombardo.gpstracker.ui.GroupedRow
import com.dannylombardo.gpstracker.ui.GroupedSection
import com.dannylombardo.gpstracker.ui.PrimaryButton
import com.dannylombardo.gpstracker.ui.RowDivider
import com.dannylombardo.gpstracker.ui.TintedButton
import com.dannylombardo.gpstracker.ui.theme.apple

/**
 * Before exporting: how complete this year's logbook is, with a row for each gap that
 * jumps straight to the first thing to fix.
 */
@Composable
internal fun LogbookCompletenessSection(
    report: LogbookCompleteness.Report,
    onOpenTrip: (Long) -> Unit,
    onOpenOdometer: () -> Unit,
) {
    GroupedSection(
        header = "Logbook check for ${report.year}",
        footer = if (report.isComplete) {
            "Every drive has a purpose, every business drive a reason, and the odometer readings are in."
        } else {
            "Tap a row to fix the first one. Unmarked drives count as personal in the export."
        },
    ) {
        GroupedRow(
            "${report.percentWithPurpose}% of drives have a purpose",
            icon = if (report.withPurpose == report.drives) Icons.Rounded.CheckCircle else Icons.Rounded.Flag,
            iconColor = if (report.withPurpose == report.drives) MaterialTheme.apple.green else MaterialTheme.apple.orange,
            subtitle = if (report.drives == 0) "No drives yet this year" else "${report.withPurpose} of ${report.drives} marked Business or Personal",
            showChevron = report.firstUnmarkedTripId != null,
            onClick = report.firstUnmarkedTripId?.let { id -> { onOpenTrip(id) } },
        )
        if (report.businessMissingReason > 0) {
            RowDivider()
            GroupedRow(
                if (report.businessMissingReason == 1) "1 business drive has no reason" else "${report.businessMissingReason} business drives have no reason",
                icon = Icons.Rounded.Work,
                iconColor = MaterialTheme.apple.orange,
                subtitle = "The tax office expects the reason for each business drive",
                showChevron = true,
                onClick = report.firstMissingReasonTripId?.let { id -> { onOpenTrip(id) } },
            )
        }
        if (report.carsMissingOdometer.isNotEmpty()) {
            RowDivider()
            GroupedRow(
                "Odometer readings missing",
                icon = Icons.Rounded.Speed,
                iconColor = MaterialTheme.apple.orange,
                subtitle = "${report.carsMissingOdometer.joinToString(", ")}: add the reading from the start and the end of the year",
                showChevron = true,
                onClick = onOpenOdometer,
            )
        }
    }
}

/** The one-time offer to mark a regular business route by itself from now on. */
@Composable
internal fun BusinessRouteCard(
    suggestion: BusinessRoutes.Suggestion,
    from: String,
    to: String,
    onAccept: () -> Unit,
    onDecline: () -> Unit,
) {
    GlassCard(contentPadding = PaddingValues(20.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("A regular business route?", style = MaterialTheme.typography.titleLarge)
            val past = suggestion.unmarkedTripIds.size
            Text(
                "You've marked the drive from $from to $to as Business ${suggestion.businessCount} times. " +
                    "Mark it Business by itself from now on" +
                    (if (past > 0) ", and the $past earlier unmarked ${if (past == 1) "drive" else "drives"} on this route too" else "") +
                    "? You can still change any drive on its page.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PrimaryButton("Yes, always", onClick = onAccept, modifier = Modifier.weight(1f))
                TintedButton("No thanks", onClick = onDecline, modifier = Modifier.weight(1f))
            }
        }
    }
}
