package com.dannylombardo.gpstracker.tracking

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.dannylombardo.gpstracker.R
import com.dannylombardo.gpstracker.data.PhotoRadar
import com.dannylombardo.gpstracker.data.PhotoRadarStore
import com.dannylombardo.gpstracker.data.Units
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * The optional heads-up while a drive is being recorded: a notification when the car comes
 * within about 600 m of a fixed photo radar or red-light camera site on Quebec's public
 * list. It only reads the list already saved on the phone, knows nothing about which way a
 * site faces, and can't know about mobile radar, so it's a reminder to check your speed,
 * not a promise that there's nothing else.
 */
object PhotoRadarAlert {
    private const val CHANNEL = "photo_radar"
    private const val NOTIFICATION_ID = 7_440

    @Volatile
    private var sites: List<PhotoRadar.Site>? = null
    private val lastWarned = HashMap<PhotoRadar.Site, Long>()

    /** Called with each GPS fix of a drive. Cheap when the heads-up is off. */
    fun onFix(context: Context, latitude: Double, longitude: Double, speed: Float?, now: Long = System.currentTimeMillis()) {
        if (!PhotoRadarStore.alertsOn(context)) {
            sites = null
            return
        }
        val list = sites
        if (list == null) {
            // First fix of the drive: read the saved list off the main thread; warnings start with the next fix.
            sites = emptyList()
            CoroutineScope(Dispatchers.IO).launch { sites = PhotoRadarStore.cached(context.applicationContext) }
            return
        }
        val (site, meters) = PhotoRadar.toWarn(list, latitude, longitude, speed?.toDouble(), now, lastWarned) ?: return
        lastWarned[site] = now
        notify(context, site, meters)
    }

    @SuppressLint("MissingPermission")
    private fun notify(context: Context, site: PhotoRadar.Site, meters: Double) {
        if (!Permissions.hasNotifications(context)) return
        val manager = context.getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(CHANNEL) == null) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL, "Photo radar heads-up", NotificationManager.IMPORTANCE_HIGH).apply {
                    description = "While driving: a fixed photo radar or red-light camera site is just ahead or nearby"
                },
            )
        }
        val french = Locale.getDefault().language == "fr"
        val far = Units.distanceText((meters / 100).toInt().coerceAtLeast(1) * 100.0, decimals = 1)
        val title = (if (french) site.kind.labelFr else site.kind.label) + (if (french) " à environ $far" else " within about $far")
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_car)
            .setContentTitle(title)
            .setContentText(site.description ?: site.municipality ?: "")
            .setStyle(NotificationCompat.BigTextStyle().bigText(listOfNotNull(site.description, PhotoRadar.attribution(french)).joinToString("\n")))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_NAVIGATION)
            .setAutoCancel(true)
            .setTimeoutAfter(60_000)
            .build()
        NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
    }
}
