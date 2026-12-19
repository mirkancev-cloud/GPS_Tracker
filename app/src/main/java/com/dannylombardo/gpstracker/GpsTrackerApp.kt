package com.dannylombardo.gpstracker

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import com.dannylombardo.gpstracker.garage.AutoBackup
import com.dannylombardo.gpstracker.garage.WeeklyDigestAlarm
import com.dannylombardo.gpstracker.tracking.IdleTailFix

class GpsTrackerApp : Application() {

    /** Below Android 13 the app applies its own language choice; newer phones do it for us. */
    override fun attachBaseContext(base: android.content.Context) {
        super.attachBaseContext(AppLanguage.localized(base))
    }

    override fun onCreate() {
        super.onCreate()
        // Before anything builds a notification or formats a number.
        AppText.attach(this)
        // First, so a crash anywhere after this leaves a report in Settings > Report a problem.
        CrashLog.install(this)
        // Remembered from now on, so people here before a paid plan exists are recognised as founding members later.
        com.dannylombardo.gpstracker.pro.Pro.recordFirstInstall(this)
        val tracking = NotificationChannel(
            CHANNEL_TRACKING,
            getString(R.string.channel_tracking_name),
            NotificationManager.IMPORTANCE_LOW,
        ).apply { description = getString(R.string.channel_tracking_description) }
        val driverCheck = NotificationChannel(
            CHANNEL_DRIVER_CHECK,
            getString(R.string.channel_driver_check_name),
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply { description = getString(R.string.channel_driver_check_description) }
        val fuel = NotificationChannel(
            CHANNEL_FUEL,
            getString(R.string.channel_fuel_name),
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply { description = getString(R.string.channel_fuel_description) }
        getSystemService(NotificationManager::class.java)
            .createNotificationChannels(listOf(tracking, driverCheck, fuel))
        // Older drives still include the idle time after the car stopped; cut it off once.
        IdleTailFix.runOnce(this)
        // Puts the weekly backup job back if it went missing (cheap when it's already there).
        AutoBackup.ensureScheduled(this)
        // Monday's weekly summary; set again on every start in case it was lost.
        // Units and currency picked in Settings, before any screen formats a number.
        com.dannylombardo.gpstracker.data.UnitPrefs.load(this)
        WeeklyDigestAlarm.schedule(this)
        com.dannylombardo.gpstracker.garage.SortReminderAlarm.schedule(this)
        // The optional time-to-leave reminder (off by default).
        com.dannylombardo.gpstracker.garage.LeaveReminderAlarm.scheduleSoon(this)
    }

    companion object {
        const val CHANNEL_TRACKING = "drive_tracking"
        const val CHANNEL_DRIVER_CHECK = "driver_check"
        const val CHANNEL_FUEL = "fuel_up"
    }
}
