package com.dannylombardo.gpstracker.ui

import com.dannylombardo.gpstracker.plural
import com.dannylombardo.gpstracker.txt
import com.dannylombardo.gpstracker.ui.theme.themeText
import com.dannylombardo.gpstracker.R
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.DirectionsCar
import com.dannylombardo.gpstracker.tracking.BatteryOptimization
import com.dannylombardo.gpstracker.tracking.Permissions
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.BrightnessAuto
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Share
import android.content.Intent
import com.dannylombardo.gpstracker.CrashLog
import com.dannylombardo.gpstracker.garage.WeeklyDigestAlarm
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Garage
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.NearMe
import androidx.compose.material.icons.rounded.Palette
import com.dannylombardo.gpstracker.ui.theme.LayoutPreset
import com.dannylombardo.gpstracker.ui.theme.DesignSet
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dannylombardo.gpstracker.data.DriveBin
import com.dannylombardo.gpstracker.ui.theme.ThemeMode
import com.dannylombardo.gpstracker.ui.theme.dynamicColorSupported
import com.dannylombardo.gpstracker.ui.theme.apple

/** Appearance, gas station spotting, cars and Recently deleted, in Android settings-style groups. */
@Composable
internal fun SettingsScreen(viewModel: MainViewModel, onBack: () -> Unit) {
    val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
    val wallpaperColors by viewModel.wallpaperColors.collectAsStateWithLifecycle()
    val appearance by viewModel.appearance.collectAsStateWithLifecycle()
    val countUp by viewModel.countUp.collectAsStateWithLifecycle()
    val stationSpotting by viewModel.stationSpotting.collectAsStateWithLifecycle()
    val carBluetooth by viewModel.carBluetooth.collectAsStateWithLifecycle()
    val autoTrack by viewModel.autoTrack.collectAsStateWithLifecycle()
    val pairedDevices by viewModel.pairedDevices.collectAsStateWithLifecycle()
    val pickedCarDevices by viewModel.pickedCarDevices.collectAsStateWithLifecycle()
    val activeCar by viewModel.activeCar.collectAsStateWithLifecycle()
    val cars by viewModel.cars.collectAsStateWithLifecycle()
    val binnedTrips by viewModel.binnedTrips.collectAsStateWithLifecycle()
    val binnedFuelUps by viewModel.binnedFuelUps.collectAsStateWithLifecycle()
    val permissions by viewModel.permissions.collectAsStateWithLifecycle()
    val askBluetooth = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        viewModel.refresh()
    }
    val scroll = rememberScrollState()
    val context = LocalContext.current
    val version = remember(context) {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull()
    }

    PageScaffold(title = txt(R.string.app_settings), scrolled = scroll.value > 0, showTitle = scroll.value > 120, onBack = onBack) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(scroll)
                .padding(padding)
                .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(28.dp),
        ) {
            LargeTitle(txt(R.string.app_settings))

            LanguageSection()

            GroupedSection(
                header = txt(R.string.app_set_appearance),
                footer = when (themeMode) {
                    ThemeMode.System -> txt(R.string.app_set_theme_system)
                    ThemeMode.Light -> txt(R.string.app_set_theme_light)
                    ThemeMode.Dark -> txt(R.string.app_set_theme_dark)
                },
            ) {
                Column(Modifier.padding(12.dp)) {
                    SegmentedControl(
                        options = listOf(txt(R.string.app_set_automatic), txt(R.string.app_set_light), txt(R.string.app_set_dark)),
                        selected = themeMode.ordinal,
                        onSelect = { viewModel.setThemeMode(ThemeMode.entries[it]) },
                        icons = listOf(Icons.Rounded.BrightnessAuto, Icons.Rounded.LightMode, Icons.Rounded.DarkMode),
                    )
                }
                RowDivider(inset = 16.dp)
                GroupedRow(
                    txt(R.string.app_set_look_feel),
                    icon = Icons.Rounded.Palette,
                    iconColor = MaterialTheme.colorScheme.primary,
                    subtitle = listOf(
                        if (wallpaperColors && dynamicColorSupported) txt(R.string.app_set_wallpaper_colours) else themeText(appearance.colors.label),
                        LayoutPreset.matching(appearance.layout)?.label?.let(::themeText) ?: txt(R.string.app_set_custom_layout),
                        DesignSet.matching(appearance.designs)?.label?.let { txt(R.string.app_set_designs_of, themeText(it)) } ?: txt(R.string.app_set_mixed_designs),
                    ).joinToString(" · "),
                    showChevron = true,
                    onClick = { viewModel.openAppearance(0) },
                )
                RowDivider(inset = 16.dp)
                GroupedRow(
                    txt(R.string.app_set_count_up),
                    icon = Icons.Rounded.Speed,
                    iconColor = MaterialTheme.apple.orange,
                    subtitle = if (countUp) txt(R.string.app_set_count_up_on) else txt(R.string.app_set_count_up_off),
                    onClick = { viewModel.setCountUp(!countUp) },
                    trailing = { AppSwitch(checked = countUp, onCheckedChange = viewModel::setCountUp) },
                )
            }

            var appIcon by remember(context) { mutableStateOf(AppIcon.current(context)) }
            GroupedSection(
                header = txt(R.string.app_set_app_icon),
                footer = txt(R.string.app_set_app_icon_note),
            ) {
                AppIconPicker(
                    selected = appIcon,
                    onSelect = {
                        AppIcon.apply(context, it)
                        appIcon = it
                    },
                )
            }

            GroupedSection(
                header = txt(R.string.app_set_tracking),
                footer = when {
                    !carBluetooth -> txt(R.string.app_set_track_motion)
                    !permissions.bluetooth -> txt(R.string.app_set_track_need_nearby)
                    else -> txt(R.string.app_set_track_bluetooth)
                },
            ) {
                val autoOn = autoTrack && permissions.canAutoTrack
                GroupedRow(
                    txt(R.string.app_set_auto_detect),
                    onClick = if (!permissions.canAutoTrack) viewModel::openOnboarding else null,
                    icon = Icons.Rounded.DirectionsCar,
                    iconColor = MaterialTheme.apple.green,
                    subtitle = when {
                        !permissions.canAutoTrack -> txt(R.string.app_set_finish_setup)
                        autoOn -> txt(R.string.app_set_auto_on)
                        else -> txt(R.string.app_set_auto_off)
                    },
                    trailing = {
                        AppSwitch(
                            checked = autoOn,
                            enabled = permissions.canAutoTrack,
                            onCheckedChange = viewModel::setAutoTrack,
                        )
                    },
                )
                RowDivider()
                GroupedRow(
                    txt(R.string.app_set_car_bluetooth),
                    icon = Icons.Rounded.Bluetooth,
                    iconColor = MaterialTheme.apple.blue,
                    subtitle = when {
                        !carBluetooth -> txt(R.string.app_set_bt_unused)
                        permissions.bluetooth -> txt(R.string.app_set_bt_starts)
                        else -> txt(R.string.app_set_bt_not_allowed)
                    },
                    trailing = {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (carBluetooth && !permissions.bluetooth) {
                                TintedButton(
                                    txt(R.string.app_allow),
                                    onClick = { askBluetooth.launch(Permissions.bluetoothPermissions) },
                                    modifier = Modifier.heightIn(min = 36.dp),
                                )
                            }
                            AppSwitch(checked = carBluetooth, onCheckedChange = viewModel::setCarBluetooth)
                        }
                    },
                )
                RowDivider()
                val garageVm: com.dannylombardo.gpstracker.ui.garage.GarageViewModel = androidx.lifecycle.viewmodel.compose.viewModel()
                GroupedRow(
                    txt(R.string.app_set_missed),
                    icon = Icons.Rounded.Info,
                    iconColor = MaterialTheme.apple.orange,
                    subtitle = txt(R.string.app_set_missed_sub),
                    showChevron = true,
                    onClick = { garageVm.open(com.dannylombardo.gpstracker.ui.garage.GaragePage.MissedDrive) },
                )
                RowDivider()
                // Phone makers' power savers can stop drive detection; the state is re-read on resume.
                GroupedRow(
                    txt(R.string.app_set_battery),
                    icon = Icons.Rounded.BatteryChargingFull,
                    iconColor = if (permissions.batteryUnrestricted) MaterialTheme.apple.green else MaterialTheme.apple.orange,
                    subtitle = if (permissions.batteryUnrestricted) {
                        txt(R.string.app_set_battery_ok)
                    } else {
                        txt(R.string.app_set_battery_limited)
                    },
                    showChevron = permissions.batteryUnrestricted,
                    onClick = { BatteryOptimization.openExemptionScreen(context) },
                    trailing = if (permissions.batteryUnrestricted) {
                        null
                    } else {
                        {
                            TintedButton(
                                txt(R.string.app_allow),
                                onClick = { BatteryOptimization.openExemptionScreen(context) },
                                modifier = Modifier.heightIn(min = 36.dp),
                            )
                        }
                    },
                )
            }

            if (carBluetooth && permissions.bluetooth) {
                PickYourCarsSection(
                    devices = pairedDevices,
                    picked = pickedCarDevices,
                    cars = cars,
                    activeCar = activeCar,
                    onPick = viewModel::setCarDevicePicked,
                    onCarFor = viewModel::setCarDeviceCar,
                )
            }

            WorkHoursSection()

            DriveExtrasSection()

            CrashAlertSection()

            GroupedSection(
                header = txt(R.string.app_set_fuel),
                footer = txt(R.string.app_set_fuel_note),
            ) {
                GroupedRow(
                    txt(R.string.app_set_spot_stations),
                    icon = Icons.Rounded.NearMe,
                    iconColor = MaterialTheme.apple.teal,
                    trailing = { AppSwitch(checked = stationSpotting, onCheckedChange = viewModel::setStationSpotting) },
                )
            }

            var weeklySummary by remember(context) { mutableStateOf(WeeklyDigestAlarm.isEnabled(context)) }
            GroupedSection(
                header = txt(R.string.app_set_notifications),
                footer = txt(R.string.app_set_weekly_note),
            ) {
                GroupedRow(
                    txt(R.string.app_set_weekly),
                    icon = Icons.Rounded.CalendarMonth,
                    iconColor = MaterialTheme.apple.indigo,
                    onClick = {
                        weeklySummary = !weeklySummary
                        WeeklyDigestAlarm.setEnabled(context, weeklySummary)
                    },
                    trailing = {
                        AppSwitch(
                            checked = weeklySummary,
                            onCheckedChange = {
                                weeklySummary = it
                                WeeklyDigestAlarm.setEnabled(context, it)
                            },
                        )
                    },
                )
            }

            UnitsSettings()

            SortReminderSettings()

            GasPricesSettings()

            SharedPricesSettings()

            PhotoRadarSettings()

            RearSeatSettings()

            GroupedSection(
                header = txt(R.string.app_set_your_data),
                footer = txt(R.string.app_set_bin_note, DriveBin.KEEP_DAYS),
            ) {
                GroupedRow(
                    txt(R.string.app_set_your_cars),
                    icon = Icons.Rounded.Garage,
                    iconColor = MaterialTheme.apple.blue,
                    value = cars.size.toString(),
                    showChevron = true,
                    onClick = viewModel::openCars,
                )
                RowDivider()
                GroupedRow(
                    txt(R.string.app_set_recently_deleted),
                    icon = Icons.Outlined.Delete,
                    iconColor = MaterialTheme.apple.red,
                    value = (binnedTrips.size + binnedFuelUps.size).takeIf { it > 0 }?.toString(),
                    showChevron = true,
                    onClick = viewModel::openBin,
                )
                RowDivider()
                val garage: com.dannylombardo.gpstracker.ui.garage.GarageViewModel = androidx.lifecycle.viewmodel.compose.viewModel()
                GroupedRow(
                    txt(R.string.app_set_export),
                    icon = Icons.Rounded.Backup,
                    iconColor = MaterialTheme.apple.indigo,
                    subtitle = txt(R.string.app_set_export_sub),
                    showChevron = true,
                    onClick = { garage.open(com.dannylombardo.gpstracker.ui.garage.GaragePage.Data) },
                )
                RowDivider()
                GroupedRow(
                    txt(R.string.app_set_privacy_delete),
                    icon = Icons.Rounded.Lock,
                    iconColor = MaterialTheme.apple.green,
                    subtitle = txt(R.string.app_set_privacy_delete_sub),
                    showChevron = true,
                    onClick = { garage.open(com.dannylombardo.gpstracker.ui.garage.GaragePage.Privacy) },
                )
            }

            ReportProblemSection()

            if (com.dannylombardo.gpstracker.pro.ProConfig.ENABLED) {
                var showPro by remember { mutableStateOf(false) }
                if (showPro) ProScreen(null, onClose = { showPro = false })
                GroupedSection(header = txt(R.string.app_set_pro)) {
                    GroupedRow(txt(R.string.app_set_pro_what), subtitle = txt(R.string.app_set_pro_free), showChevron = true, onClick = { showPro = true })
                }
            }

            GroupedSection(header = txt(R.string.app_set_about)) {
                GroupedRow(
                    txt(R.string.app_set_privacy),
                    icon = Icons.Rounded.Lock,
                    iconColor = MaterialTheme.apple.green,
                    subtitle = txt(R.string.app_set_privacy_sub),
                )
                RowDivider()
                GroupedRow(
                    txt(R.string.app_set_version),
                    icon = Icons.Rounded.Info,
                    iconColor = MaterialTheme.apple.secondaryLabel,
                    value = version ?: "–",
                )
            }
        }
    }
}

/**
 * Settings > Report a problem: when the app has crashed, the time of the latest crash, a
 * button that hands its report to the share sheet (email, chat, wherever you choose) and
 * one that clears the reports. Nothing is ever sent without you picking where it goes.
 */
@Composable
private fun ReportProblemSection() {
    val context = LocalContext.current
    var latest by remember(context) { mutableStateOf(CrashLog.latest(context)) }
    val count = remember(latest) { CrashLog.count(context) }
    GroupedSection(
        header = txt(R.string.app_set_report),
        footer = if (latest == null) {
            txt(R.string.app_set_report_none)
        } else {
            txt(R.string.app_set_report_what)
        },
    ) {
        val entry = latest
        if (entry == null) {
            GroupedRow(
                txt(R.string.app_set_no_crashes),
                icon = Icons.Rounded.BugReport,
                iconColor = MaterialTheme.apple.green,
            )
            return@GroupedSection
        }
        GroupedRow(
            txt(R.string.app_set_last_crash),
            icon = Icons.Rounded.BugReport,
            iconColor = MaterialTheme.apple.red,
            subtitle = if (count > 1) plural(R.plurals.app_set_reports_saved, count) else null,
            value = "${formatShortDate(localDateOf(entry.time))}, ${formatTime(entry.time)}",
        )
        Row(
            Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PrimaryButton(
                txt(R.string.app_set_send_report),
                icon = Icons.Rounded.Share,
                onClick = {
                    val text = runCatching { entry.file.readText() }.getOrNull()
                    if (text == null) {
                        latest = CrashLog.latest(context)
                        return@PrimaryButton
                    }
                    val send = Intent(Intent.ACTION_SEND)
                        .setType("text/plain")
                        .putExtra(Intent.EXTRA_SUBJECT, txt(R.string.app_set_crash_subject))
                        // Share sheets cap how much text they carry; a stack trace is far below this.
                        .putExtra(Intent.EXTRA_TEXT, text.take(100_000))
                    context.startActivity(Intent.createChooser(send, txt(R.string.app_set_send_crash)))
                },
            )
            TintedButton(
                txt(R.string.app_clear),
                onClick = {
                    CrashLog.clear(context)
                    latest = null
                },
            )
        }
    }
}

/** English, Français, or the phone's own language. Picking one redraws the app in it. */
@Composable
private fun LanguageSection() {
    val context = LocalContext.current
    val choices = com.dannylombardo.gpstracker.AppLanguage.Choice.entries
    val current = com.dannylombardo.gpstracker.AppLanguage.current(context)
    GroupedSection(header = txt(R.string.app_set_language), footer = txt(R.string.app_set_language_note)) {
        Column(Modifier.padding(12.dp)) {
            SegmentedControl(
                options = listOf(txt(R.string.app_set_language_phone), txt(R.string.app_set_language_english), txt(R.string.app_set_language_french)),
                selected = choices.indexOf(current),
                onSelect = { picked ->
                    // The picker lives in an activity; find it through any wrappers around the context.
                    var holder: android.content.Context? = context
                    while (holder is android.content.ContextWrapper && holder !is android.app.Activity) holder = holder.baseContext
                    (holder as? android.app.Activity)?.let { com.dannylombardo.gpstracker.AppLanguage.set(it, choices[picked]) }
                },
            )
        }
    }
}
