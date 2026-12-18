package com.dannylombardo.gpstracker.garage

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.widget.RemoteViews
import com.dannylombardo.gpstracker.R
import com.dannylombardo.gpstracker.data.AppDatabase
import com.dannylombardo.gpstracker.data.FuelEconomy
import com.dannylombardo.gpstracker.data.WeeklySummary
import com.dannylombardo.gpstracker.tracking.TrackingPrefs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.text.NumberFormat
import java.time.LocalDate
import java.time.ZoneId

/** The small "this week" widget: kilometres, drives and fuel spend. */
class WeekWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, appWidgetIds: IntArray) = MoreWidgets.refreshFromBroadcast(this, context)
}

/** The small fuel widget: the active car's real L/100km and its last fill-up. */
class FuelWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, appWidgetIds: IntArray) = MoreWidgets.refreshFromBroadcast(this, context)
}

/** Draws the two small widgets. [GarageWidget] calls [updateAll] whenever it redraws itself, so all three stay in step. */
object MoreWidgets {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    internal fun refreshFromBroadcast(provider: AppWidgetProvider, context: Context) {
        val pending = provider.goAsync()
        scope.launch {
            try {
                runCatching { updateAll(context.applicationContext) }
            } finally {
                pending.finish()
            }
        }
    }

    suspend fun updateAll(context: Context) {
        val manager = AppWidgetManager.getInstance(context)
        val weekIds = manager.getAppWidgetIds(ComponentName(context, WeekWidget::class.java))
        val fuelIds = manager.getAppWidgetIds(ComponentName(context, FuelWidget::class.java))
        if (weekIds.isEmpty() && fuelIds.isEmpty()) return
        val db = AppDatabase.get(context)
        val trips = db.tripDao().observeFinishedTrips().first()
        val fuelUps = db.fuelUpDao().observeAll().first()
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val currency = NumberFormat.getCurrencyInstance()
        val money: (Double) -> String = { currency.format(it) }
        val open = PendingIntent.getActivity(context, 43, GarageIntents.openGarage(context), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

        if (weekIds.isNotEmpty()) {
            val text = WidgetText.week(WeeklySummary.of(trips, WeeklySummary.weekStartOf(today), zone, fuelUps), money)
            manager.updateAppWidget(
                weekIds,
                RemoteViews(context.packageName, R.layout.widget_week).apply {
                    setTextViewText(R.id.widget_week_km, text.km)
                    setTextViewText(R.id.widget_week_drives, text.drives)
                    setTextViewText(R.id.widget_week_fuel, text.fuel)
                    setOnClickPendingIntent(R.id.widget_week_root, open)
                },
            )
        }
        if (fuelIds.isNotEmpty()) {
            // The car new drives go to; with none picked yet, every car's fill-ups together.
            val carId = TrackingPrefs.activeCarId(context)
            val carFills = fuelUps.filter { carId == null || it.carId == carId }
            val average = FuelEconomy.summarise(carFills, trips.filter { carId == null || it.carId == carId }).averageLitresPer100Km
            val text = WidgetText.fuel(carFills.maxByOrNull { it.time }, average, today, zone, money)
            val carName = carId?.let { id -> db.carDao().all().firstOrNull { it.id == id }?.name }
            manager.updateAppWidget(
                fuelIds,
                RemoteViews(context.packageName, R.layout.widget_fuel).apply {
                    setTextViewText(R.id.widget_fuel_car, (carName ?: context.getString(R.string.widget_fuel)).uppercase())
                    setTextViewText(R.id.widget_fuel_value, text.consumption)
                    setTextViewText(R.id.widget_fuel_label, text.consumptionLabel)
                    setTextViewText(R.id.widget_fuel_last, text.last)
                    setOnClickPendingIntent(R.id.widget_fuel_root, open)
                },
            )
        }
    }
}
