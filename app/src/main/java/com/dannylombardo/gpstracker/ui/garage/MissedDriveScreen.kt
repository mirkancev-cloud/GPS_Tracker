package com.dannylombardo.gpstracker.ui.garage

import com.dannylombardo.gpstracker.R
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.dannylombardo.gpstracker.tracking.BatteryOptimization
import com.dannylombardo.gpstracker.tracking.DetectionLog
import com.dannylombardo.gpstracker.tracking.DetectionLogStore
import com.dannylombardo.gpstracker.tracking.Permissions
import com.dannylombardo.gpstracker.ui.GlassCard
import com.dannylombardo.gpstracker.ui.GroupedRow
import com.dannylombardo.gpstracker.ui.GroupedSection
import com.dannylombardo.gpstracker.ui.PrimaryButton
import com.dannylombardo.gpstracker.ui.RowDivider
import com.dannylombardo.gpstracker.ui.formatShortDate
import com.dannylombardo.gpstracker.ui.formatTime
import com.dannylombardo.gpstracker.ui.localDateOf

/**
 * "Why was my drive missed?": the most likely reason in plain words, a button that fixes
 * it when there is one, and the recent detection events the answer is based on.
 */
@Composable
internal fun MissedDriveScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var state by remember { mutableStateOf(DetectionLogStore.phoneState(context)) }
    var log by remember { mutableStateOf(DetectionLogStore.load(context)) }
    // Coming back from a system settings screen may have fixed it.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        state = DetectionLogStore.phoneState(context)
        log = DetectionLogStore.load(context)
    }
    val askBluetooth = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        state = DetectionLogStore.phoneState(context)
    }
    val diagnosis = DetectionLog.diagnose(log, state, System.currentTimeMillis())

    GarageList(title = gs(R.string.gar_missed_a_drive), subtitle = gs(R.string.gar_what_stopped_it_and_how_to_fix), onBack = onBack) {
        item {
            GlassCard(contentPadding = PaddingValues(20.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(diagnosis.title, style = MaterialTheme.typography.titleLarge)
                    Text(diagnosis.text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    diagnosis.fix.label?.let { label ->
                        PrimaryButton(
                            label,
                            onClick = {
                                when (diagnosis.fix) {
                                    DetectionLog.Fix.BATTERY -> BatteryOptimization.openExemptionScreen(context)
                                    DetectionLog.Fix.BLUETOOTH -> askBluetooth.launch(Permissions.bluetoothPermissions)
                                    DetectionLog.Fix.PERMISSIONS -> context.startActivity(
                                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)),
                                    )
                                    // The switch is on the Settings page this one was opened from.
                                    DetectionLog.Fix.TURN_ON -> onBack()
                                    DetectionLog.Fix.NONE -> Unit
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
        item {
            GroupedSection(
                header = gs(R.string.gar_recent_detection),
                footer = gs(R.string.gar_kept_only_on_this_phone_newest_first),
            ) {
                val recent = log.takeLast(15).reversed()
                if (recent.isEmpty()) GroupedRow(gs(R.string.gar_nothing_yet), subtitle = gs(R.string.gar_events_appear_here_after_the_phone_notices))
                recent.forEachIndexed { index, entry ->
                    if (index > 0) RowDivider(16.dp)
                    GroupedRow(
                        DetectionLog.describe(entry),
                        subtitle = "${formatShortDate(localDateOf(entry.timeMillis))}, ${formatTime(entry.timeMillis)}",
                    )
                }
            }
        }
    }
}
