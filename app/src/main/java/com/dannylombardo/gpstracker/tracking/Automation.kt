package com.dannylombardo.gpstracker.tracking

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.content.edit
import com.dannylombardo.gpstracker.data.TripPurpose
import com.dannylombardo.gpstracker.data.TripRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * What an automation app (Tasker, an Assistant routine) may ask for, worked out from a
 * broadcast. Pure Kotlin so it can be tested.
 *
 * The hooks are one-way on purpose: commands come in, and the two "drive started / drive
 * ended" announcements go out carrying nothing but their name. No command answers with
 * data, so another app can't use them to read where or when you drove.
 */
object AutomationCommands {
    const val START_DRIVE = "com.dannylombardo.gpstracker.automation.START_DRIVE"
    const val STOP_DRIVE = "com.dannylombardo.gpstracker.automation.STOP_DRIVE"
    const val MARK_LAST_DRIVE = "com.dannylombardo.gpstracker.automation.MARK_LAST_DRIVE"

    /** Sent by Driven, with no extras, when a drive starts and ends. */
    const val DRIVE_STARTED = "com.dannylombardo.gpstracker.automation.DRIVE_STARTED"
    const val DRIVE_ENDED = "com.dannylombardo.gpstracker.automation.DRIVE_ENDED"

    const val EXTRA_PURPOSE = "purpose"
    const val EXTRA_REASON = "reason"

    const val MAX_REASON = 120

    sealed interface Command {
        data object Start : Command
        data object Stop : Command
        data class MarkLast(val purpose: TripPurpose, val reason: String?) : Command
    }

    /** The command a broadcast asks for, or null for anything unknown or malformed. */
    fun parse(action: String?, purpose: String?, reason: String?): Command? = when (action) {
        START_DRIVE -> Command.Start
        STOP_DRIVE -> Command.Stop
        MARK_LAST_DRIVE -> when (purpose?.trim()?.lowercase()) {
            "business" -> Command.MarkLast(TripPurpose.BUSINESS, cleanReason(reason))
            "personal" -> Command.MarkLast(TripPurpose.PERSONAL, null)
            else -> null
        }
        else -> null
    }

    /** One short line of ordinary text, whatever was sent. */
    fun cleanReason(reason: String?): String? =
        reason?.replace(Regex("\\s+"), " ")?.filter { !it.isISOControl() }?.trim()?.take(MAX_REASON)?.trim()?.takeIf { it.isNotEmpty() }
}

/** The on/off switch for the automation hooks (off by default) and the outgoing announcements. */
object Automation {
    private const val FILE = "automation"
    private const val KEY_ENABLED = "enabled"

    fun isEnabled(context: Context) = context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getBoolean(KEY_ENABLED, false)

    fun setEnabled(context: Context, on: Boolean) =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit { putBoolean(KEY_ENABLED, on) }

    /** Tells automation apps a drive started or ended. Deliberately carries no extras at all. */
    fun announce(context: Context, action: String) {
        if (!isEnabled(context)) return
        runCatching { context.sendBroadcast(Intent(action)) }
    }
}

/**
 * Receives automation commands from other apps. It is exported so Tasker and Assistant
 * routines can reach it, so it is strict: nothing happens unless the user turned the hooks
 * on, only the three known commands are accepted, and no result or data is ever sent back.
 */
class AutomationReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        if (!Automation.isEnabled(app)) return
        val command = AutomationCommands.parse(
            intent.action,
            intent.getStringExtra(AutomationCommands.EXTRA_PURPOSE),
            intent.getStringExtra(AutomationCommands.EXTRA_REASON),
        ) ?: return
        when (command) {
            AutomationCommands.Command.Start -> if (Permissions.hasLocation(app)) DriveTrackingService.startManually(app)
            AutomationCommands.Command.Stop -> if (DriveState.isServiceRunning) DriveTrackingService.stopManually(app)
            is AutomationCommands.Command.MarkLast -> {
                val pending = goAsync()
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        val repository = TripRepository.get(app)
                        val last = repository.observeFinishedTrips().first()
                            .filter { it.deletedAt == null && it.countsAsMine }
                            .maxByOrNull { it.startTime }
                        // A business mark with no reason keeps a reason the drive already has.
                        if (last != null) repository.setPurpose(last.id, command.purpose, command.reason ?: last.purposeNote)
                    } catch (e: Exception) {
                        Log.w("Automation", "Couldn't mark the last drive", e)
                    } finally {
                        pending.finish()
                    }
                }
            }
        }
    }
}
