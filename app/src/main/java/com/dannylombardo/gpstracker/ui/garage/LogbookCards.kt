package com.dannylombardo.gpstracker.ui.garage

import com.dannylombardo.gpstracker.R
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
        header = gs(R.string.gar_logbook_check_for, report.year),
        footer = if (report.isComplete) {
            gs(R.string.gar_every_drive_has_a_purpose_every_business)
        } else {
            gs(R.string.gar_tap_a_row_to_fix_the_first)
        },
    ) {
        GroupedRow(
            gs(R.string.gar_of_drives_have_a_purpose, report.percentWithPurpose),
            icon = if (report.withPurpose == report.drives) Icons.Rounded.CheckCircle else Icons.Rounded.Flag,
            iconColor = if (report.withPurpose == report.drives) MaterialTheme.apple.green else MaterialTheme.apple.orange,
            subtitle = if (report.drives == 0) gs(R.string.gar_no_drives_yet_this_year) else gs(R.string.gar_of_marked_business_or_personal, report.withPurpose, report.drives),
            showChevron = report.firstUnmarkedTripId != null,
            onClick = report.firstUnmarkedTripId?.let { id -> { onOpenTrip(id) } },
        )
        if (report.businessMissingReason > 0) {
            RowDivider()
            GroupedRow(
                if (report.businessMissingReason == 1) gs(R.string.gar_1_business_drive_has_no_reason) else gs(R.string.gar_business_drives_have_no_reason, report.businessMissingReason),
                icon = Icons.Rounded.Work,
                iconColor = MaterialTheme.apple.orange,
                subtitle = gs(R.string.gar_the_tax_office_expects_the_reason_for),
                showChevron = true,
                onClick = report.firstMissingReasonTripId?.let { id -> { onOpenTrip(id) } },
            )
        }
        if (report.carsMissingOdometer.isNotEmpty()) {
            RowDivider()
            GroupedRow(
                gs(R.string.gar_odometer_readings_missing),
                icon = Icons.Rounded.Speed,
                iconColor = MaterialTheme.apple.orange,
                subtitle = gs(R.string.gar_add_the_reading_from_the_start_and, report.carsMissingOdometer.joinToString(", ")),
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
            Text(gs(R.string.gar_a_regular_business_route), style = MaterialTheme.typography.titleLarge)
            val past = suggestion.unmarkedTripIds.size
            Text(
                gs(R.string.gar_youve_marked_the_drive_from_to_as, from, to, suggestion.businessCount) +
                    gs(R.string.gar_mark_it_business_by_itself_from_now) +
                    (if (past > 0) gq(R.plurals.gar_and_earlier_unmarked_on_route, past, past) else "") +
                    gs(R.string.gar_you_can_still_change_any_drive_on),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PrimaryButton(gs(R.string.gar_yes_always), onClick = onAccept, modifier = Modifier.weight(1f))
                TintedButton(gs(R.string.gar_no_thanks), onClick = onDecline, modifier = Modifier.weight(1f))
            }
        }
    }
}
