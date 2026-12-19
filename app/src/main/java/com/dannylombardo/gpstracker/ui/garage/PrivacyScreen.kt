package com.dannylombardo.gpstracker.ui.garage

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dannylombardo.gpstracker.garage.PrivacyData
import com.dannylombardo.gpstracker.garage.PrivacyFacts
import com.dannylombardo.gpstracker.tracking.BatteryOptimization
import com.dannylombardo.gpstracker.tracking.Permissions
import com.dannylombardo.gpstracker.ui.GroupedRow
import com.dannylombardo.gpstracker.ui.GroupedSection
import com.dannylombardo.gpstracker.ui.RowDivider
import com.dannylombardo.gpstracker.ui.theme.apple

/**
 * Says plainly what Driven keeps and where, which permissions it uses and why, and offers
 * "Delete everything" behind a typed confirmation.
 */
@Composable
internal fun PrivacyScreen(vm: GarageViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val autoBackup by vm.autoBackup.collectAsStateWithLifecycle()
    var counts by remember { mutableStateOf(PrivacyFacts.Counts()) }
    var granted by remember { mutableStateOf(readGranted(context)) }
    var confirming by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { counts = PrivacyData.counts(context) }
    // Permissions can change in system settings while this page is open.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { granted = readGranted(context) }

    GarageList(title = "Privacy", subtitle = "What Driven keeps, and where", onBack = onBack) {
        item {
            GroupedSection(
                header = "Where your data lives",
                footer = if (autoBackup.isOn) {
                    "Automatic backups are saved to \"${autoBackup.folderName ?: "the folder you picked"}\". Backup files are yours: Driven never deletes the ones you saved yourself."
                } else {
                    "Backups exist only if you save one, in the place you choose."
                },
            ) {
                GroupedRow(
                    "Only on this phone",
                    icon = Icons.Rounded.Lock,
                    iconColor = MaterialTheme.apple.green,
                    subtitle = "No account and no server. Nobody else can see your drives.",
                )
            }
        }
        item {
            GroupedSection(header = "What's stored") {
                PrivacyFacts.stored(counts).forEachIndexed { index, item ->
                    if (index > 0) RowDivider(16.dp)
                    GroupedRow(item.title, subtitle = "${item.amount}\n${item.detail}")
                }
            }
        }
        item {
            GroupedSection(header = "Permissions in use", footer = "Change any of these in the phone's settings for Driven.") {
                PrivacyFacts.permissions(granted).forEachIndexed { index, use ->
                    if (index > 0) RowDivider()
                    GroupedRow(
                        use.name,
                        icon = if (use.allowed) Icons.Rounded.CheckCircle else Icons.Rounded.RemoveCircleOutline,
                        iconColor = if (use.allowed) MaterialTheme.apple.green else MaterialTheme.apple.secondaryLabel,
                        subtitle = (if (use.allowed) "Allowed. " else "Not allowed. ") + use.why,
                    )
                }
            }
        }
        item {
            GroupedSection(header = "What leaves the phone") {
                PrivacyFacts.leavesThePhone.forEachIndexed { index, line ->
                    if (index > 0) RowDivider(16.dp)
                    GroupedRow(line)
                }
            }
        }
        item {
            GroupedSection(footer = "Removes every drive, fill-up, car, place and setting from this phone and turns off automatic backup.") {
                GroupedRow(
                    "Delete everything",
                    icon = Icons.Outlined.Delete,
                    iconColor = MaterialTheme.apple.red,
                    titleColor = MaterialTheme.apple.red,
                    onClick = { confirming = true },
                )
            }
        }
    }

    if (confirming) {
        var typed by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { confirming = false },
            title = { Text("Delete everything?") },
            text = {
                Column {
                    Text(
                        "Every drive and route, fill-up, car, place and setting on this phone will be deleted, " +
                            "automatic backup will be turned off, and the app will close. This can't be undone.\n\n" +
                            "Backup files you already saved (including the ones in your automatic backup folder) are " +
                            "not deleted; remove those yourself if you want them gone too.\n\n" +
                            "Type ${PrivacyFacts.CONFIRM_WORD} to confirm.",
                    )
                    OutlinedTextField(
                        value = typed,
                        onValueChange = { typed = it },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = PrivacyFacts.confirmMatches(typed),
                    onClick = {
                        confirming = false
                        vm.deleteEverything()
                    },
                ) { Text("Delete everything", color = if (PrivacyFacts.confirmMatches(typed)) MaterialTheme.apple.red else MaterialTheme.apple.secondaryLabel) }
            },
            dismissButton = { TextButton(onClick = { confirming = false }) { Text("Cancel") } },
        )
    }
}

private fun readGranted(context: android.content.Context) = PrivacyFacts.Granted(
    location = Permissions.hasLocation(context),
    backgroundLocation = Permissions.hasBackgroundLocation(context),
    activityRecognition = Permissions.hasActivityRecognition(context),
    notifications = Permissions.hasNotifications(context),
    bluetooth = Permissions.hasBluetooth(context),
    batteryUnrestricted = BatteryOptimization.isIgnoring(context),
    calendar = com.dannylombardo.gpstracker.garage.CalendarReader.hasPermission(context),
    motionSensorInUse = com.dannylombardo.gpstracker.tracking.CrashAlert.settings(context).isReady,
)
