package com.dannylombardo.gpstracker.tracking

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.dannylombardo.gpstracker.garage.WeeklyDigestAlarm
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Activity recognition subscriptions and alarms don't survive a reboot or an app update, so renew them. */
class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED &&
            intent.action != Intent.ACTION_MY_PACKAGE_REPLACED
        ) {
            return
        }
        // Alarms don't survive a reboot either: set Monday's weekly summary again.
        WeeklyDigestAlarm.schedule(context)
        com.dannylombardo.gpstracker.garage.SortReminderAlarm.schedule(context)
        com.dannylombardo.gpstracker.garage.LeaveReminderAlarm.scheduleSoon(context)
        com.dannylombardo.gpstracker.garage.SnowRemovalReminder.schedule(context)
        if (!TrackingPrefs.isAutoTrackEnabled(context)) return

        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                DriveDetection.start(context.applicationContext)
            } finally {
                pending.finish()
            }
        }
    }
}
