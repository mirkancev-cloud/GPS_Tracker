package com.dannylombardo.gpstracker.garage

import android.app.ActivityManager
import android.app.NotificationManager
import android.content.Context
import android.util.Log
import androidx.room.RoomDatabase
import com.dannylombardo.gpstracker.data.AppDatabase
import com.dannylombardo.gpstracker.racing.RacingDatabase
import com.dannylombardo.gpstracker.tracking.DriveDetection
import com.dannylombardo.gpstracker.tracking.DriveState
import com.dannylombardo.gpstracker.tracking.DriveTrackingService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Counts what's stored for the Privacy page, and wipes all of it for "Delete everything". */
object PrivacyData {
    private const val TAG = "PrivacyData"

    suspend fun counts(context: Context): PrivacyFacts.Counts = withContext(Dispatchers.IO) {
        val main = AppDatabase.get(context)
        val garage = GarageDatabase.get(context)
        val racing = RacingDatabase.get(context)
        PrivacyFacts.Counts(
            drives = count(main, "trips"),
            routePoints = count(main, "route_points"),
            fillUps = count(main, "fuel_ups"),
            cars = count(main, "cars"),
            places = count(garage, "places"),
            maintenance = count(garage, "maintenance_items"),
            racing = count(racing, "race_runs") + count(racing, "lap_sessions"),
        )
    }

    private fun count(db: RoomDatabase, table: String): Int = try {
        db.openHelper.readableDatabase.query("SELECT COUNT(*) FROM `$table`").use { c ->
            if (c.moveToFirst()) c.getInt(0) else 0
        }
    } catch (e: Exception) {
        Log.w(TAG, "Couldn't count $table", e)
        0
    }

    /**
     * Deletes everything Driven keeps on this phone: all three databases, every setting and
     * the app's own files. Tracking and the weekly backup job are stopped first. Backup
     * files the user saved elsewhere (including the automatic backup folder) are theirs and
     * are left alone.
     *
     * Android's own "clear app data" does the wipe, so nothing can be missed; it also closes
     * the app, which then opens like a fresh install. If the phone refuses, everything is
     * deleted by hand instead.
     */
    suspend fun deleteEverything(context: Context) {
        val app = context.applicationContext
        if (DriveState.isServiceRunning) DriveTrackingService.stopManually(app)
        runCatching { DriveDetection.stop(app) }
        runCatching { AutoBackup.turnOff(app) }
        app.getSystemService(NotificationManager::class.java)?.cancelAll()
        val cleared = runCatching { app.getSystemService(ActivityManager::class.java).clearApplicationUserData() }.getOrDefault(false)
        if (!cleared) withContext(Dispatchers.IO) { wipeByHand(app) }
    }

    private fun wipeByHand(app: Context) {
        for (db in listOf<RoomDatabase>(AppDatabase.get(app), GarageDatabase.get(app), RacingDatabase.get(app))) {
            runCatching { db.clearAllTables() }.onFailure { Log.w(TAG, "Couldn't clear a database", it) }
        }
        File(app.applicationInfo.dataDir, "shared_prefs").listFiles()?.forEach { file ->
            val name = file.name.removeSuffix(".xml")
            app.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear().commit()
        }
        for (dir in listOfNotNull(app.filesDir, app.cacheDir, app.getExternalFilesDir(null), app.externalCacheDir)) {
            dir.listFiles()?.forEach { it.deleteRecursively() }
        }
    }
}
