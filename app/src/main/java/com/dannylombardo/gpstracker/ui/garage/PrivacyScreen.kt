package com.dannylombardo.gpstracker.ui.garage

import com.dannylombardo.gpstracker.R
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

    GarageList(title = gs(R.string.gar_privacy), subtitle = gs(R.string.gar_what_driven_keeps_and_where), onBack = onBack) {
        item {
            GroupedSection(
                header = gs(R.string.gar_where_your_data_lives),
                footer = if (autoBackup.isOn) {
                    gs(R.string.gar_automatic_backups_are_saved_to_backup_files, autoBackup.folderName ?: gs(R.string.gar_the_folder_you_picked_inline))
                } else {
                    gs(R.string.gar_backups_exist_only_if_you_save_one)
                },
            ) {
                GroupedRow(
                    gs(R.string.gar_only_on_this_phone),
                    icon = Icons.Rounded.Lock,
                    iconColor = MaterialTheme.apple.green,
                    subtitle = gs(R.string.gar_no_account_and_no_server_nobody_else),
                )
            }
        }
        item {
            GroupedSection(header = gs(R.string.gar_whats_stored)) {
                PrivacyFacts.stored(counts).forEachIndexed { index, item ->
                    if (index > 0) RowDivider(16.dp)
                    GroupedRow(item.title, subtitle = "${item.amount}\n${item.detail}")
                }
            }
        }
        item {
            GroupedSection(header = gs(R.string.gar_permissions_in_use), footer = gs(R.string.gar_change_any_of_these_in_the_phones)) {
                PrivacyFacts.permissions(granted).forEachIndexed { index, use ->
                    if (index > 0) RowDivider()
                    GroupedRow(
                        use.name,
                        icon = if (use.allowed) Icons.Rounded.CheckCircle else Icons.Rounded.RemoveCircleOutline,
                        iconColor = if (use.allowed) MaterialTheme.apple.green else MaterialTheme.apple.secondaryLabel,
                        subtitle = (if (use.allowed) gs(R.string.gar_allowed) else gs(R.string.gar_not_allowed)) + use.why,
                    )
                }
            }
        }
        item {
            GroupedSection(header = gs(R.string.gar_what_leaves_the_phone)) {
                PrivacyFacts.leavesThePhone.forEachIndexed { index, line ->
                    if (index > 0) RowDivider(16.dp)
                    GroupedRow(line)
                }
            }
        }
        item {
            GroupedSection(footer = gs(R.string.gar_removes_every_drive_fill_up_car_place)) {
                GroupedRow(
                    gs(R.string.gar_delete_everything),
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
            title = { Text(gs(R.string.gar_delete_everything_2)) },
            text = {
                Column {
                    Text(
                        gs(R.string.gar_every_drive_and_route_fill_up_car) +
                            gs(R.string.gar_automatic_backup_will_be_turned_off_and) +
                            gs(R.string.gar_backup_files_you_already_saved_including_the) +
                            gs(R.string.gar_not_deleted_remove_those_yourself_if_you) +
                            gs(R.string.gar_type_to_confirm, PrivacyFacts.CONFIRM_WORD),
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
                ) { Text(gs(R.string.gar_delete_everything), color = if (PrivacyFacts.confirmMatches(typed)) MaterialTheme.apple.red else MaterialTheme.apple.secondaryLabel) }
            },
            dismissButton = { TextButton(onClick = { confirming = false }) { Text(gs(R.string.gar_cancel)) } },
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
