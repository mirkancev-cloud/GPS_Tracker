package com.dannylombardo.gpstracker.ui

import com.dannylombardo.gpstracker.txt
import android.content.Context
import android.content.Intent
import android.util.Log
import android.widget.Toast
import androidx.annotation.DrawableRes
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.dannylombardo.gpstracker.R
import com.dannylombardo.gpstracker.tracking.DriveState
import com.dannylombardo.gpstracker.tracking.Permissions

/**
 * The shortcuts shown when you long-press the app icon. They're published from the app
 * each time it opens rather than listed in the manifest, so they follow whichever app icon
 * is picked in Settings (each icon choice is its own launcher entry).
 */
object AppShortcuts {
    private const val TAG = "AppShortcuts"

    private data class Shortcut(
        val id: String,
        val shortLabel: Int,
        val longLabel: Int,
        @DrawableRes val icon: Int,
        val action: String,
    )

    /** Top of the list shows first. To add a shortcut, add a line here and handle its action in [QuickActions]. */
    private val shortcuts = listOf(
        Shortcut("drive", R.string.app_shortcut_drive, R.string.app_shortcut_drive_long, R.drawable.ic_shortcut_drive, QuickActions.ACTION_TOGGLE_DRIVE),
        Shortcut("snap_pump", R.string.app_shortcut_snap, R.string.app_shortcut_snap_long, R.drawable.ic_shortcut_camera, QuickActions.ACTION_SNAP_PUMP),
        Shortcut("fill_up", R.string.app_shortcut_fill, R.string.app_add_fill, R.drawable.ic_shortcut_fuel, QuickActions.ACTION_ADD_FILL_UP),
    )

    /** Cheap and safe to repeat. */
    fun publish(context: Context) {
        val list = shortcuts.take(ShortcutManagerCompat.getMaxShortcutCountPerActivity(context).coerceAtLeast(1)).map {
            ShortcutInfoCompat.Builder(context, it.id)
                .setShortLabel(txt(it.shortLabel))
                .setLongLabel(txt(it.longLabel))
                .setIcon(IconCompat.createWithResource(context, it.icon))
                .setIntent(intent(context, it.action))
                .build()
        }
        try {
            ShortcutManagerCompat.setDynamicShortcuts(context, list)
        } catch (e: Exception) {
            // Launchers limit how often shortcuts change; the old ones stay until next time.
            Log.w(TAG, "Could not publish shortcuts", e)
        }
    }

    /** Opens the app and does [action], one of the [QuickActions] actions. */
    fun intent(context: Context, action: String): Intent =
        Intent(context, MainActivity::class.java)
            .setAction(action)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)

    /** Carries out a tile or shortcut action that just opened the app. Returns false for any other intent. */
    fun handle(context: Context, intent: Intent, viewModel: MainViewModel): Boolean {
        val step = QuickActions.resolve(
            intent.action,
            recording = DriveState.activeTripId.value != null,
            hasLocation = Permissions.hasLocation(context),
        ) ?: return false
        when (step) {
            QuickActions.Step.START_DRIVE -> viewModel.startDrive()
            QuickActions.Step.END_DRIVE -> viewModel.endDrive()
            QuickActions.Step.ADD_FILL_UP -> viewModel.openFuelUp()
            QuickActions.Step.SNAP_PUMP -> {
                // The fill-up form opens its camera as soon as it's on screen.
                QuickRequests.snapPump.value = true
                viewModel.openFuelUp()
            }
            QuickActions.Step.SORT_DRIVES -> QuickRequests.sortDrives.value = true
            // The Drives tab shows what's missing and how to allow it.
            QuickActions.Step.NEED_LOCATION ->
                Toast.makeText(context, txt(R.string.app_shortcut_need_location), Toast.LENGTH_LONG).show()
            QuickActions.Step.NONE -> Unit
        }
        // Don't do it again if Android hands the same intent back later.
        intent.action = null
        return true
    }
}
