package com.dannylombardo.gpstracker.tracking

import com.dannylombardo.gpstracker.R
import android.annotation.SuppressLint
import android.app.PendingIntent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.dannylombardo.gpstracker.ui.AppShortcuts
import com.dannylombardo.gpstracker.ui.QuickActions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * The "Drive" tile in Quick Settings: lit while a drive is being recorded, one tap to start
 * or end one.
 *
 * Android 14 and later don't let an app in the background start location tracking, and a
 * tile tap doesn't count as the app being on screen. So the tap opens the app with a start
 * or end action (see [QuickActions]) and the app, now in front, does it. That also covers
 * missing location access: the app opens where it can ask for it.
 */
class DriveTileService : TileService() {
    private var scope: CoroutineScope? = null

    override fun onStartListening() {
        super.onStartListening()
        // Keep the tile in step while the panel is open, e.g. a drive ending on its own.
        scope?.cancel()
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate).also { s ->
            s.launch { DriveState.activeTripId.collect { update(recording = it != null) } }
        }
    }

    override fun onStopListening() {
        scope?.cancel()
        scope = null
        super.onStopListening()
    }

    override fun onClick() {
        super.onClick()
        val recording = DriveState.activeTripId.value != null
        // The tile says what it will do, so send exactly that: a double tap can't undo itself.
        val action = if (recording) QuickActions.ACTION_END_DRIVE else QuickActions.ACTION_START_DRIVE
        if (isLocked) unlockAndRun { openApp(action) } else openApp(action)
    }

    @SuppressLint("StartActivityAndCollapseDeprecated")
    private fun openApp(action: String) {
        val intent = AppShortcuts.intent(this, action)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val pending = PendingIntent.getActivity(
                this,
                action.hashCode(),
                intent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            startActivityAndCollapse(pending)
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }

    private fun update(recording: Boolean) {
        val tile = qsTile ?: return
        tile.state = if (recording) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = getString(com.dannylombardo.gpstracker.R.string.tile_drive_label)
        tile.subtitle = if (recording) getString(R.string.drv_tile_recording) else getString(R.string.drv_tile_tap_start)
        tile.contentDescription = if (recording) getString(R.string.drv_tile_end_description) else getString(R.string.drv_tile_start_description)
        tile.updateTile()
    }

    override fun onDestroy() {
        scope?.cancel()
        scope = null
        super.onDestroy()
    }
}
