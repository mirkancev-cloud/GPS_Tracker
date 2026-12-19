package com.dannylombardo.gpstracker.garage

import com.dannylombardo.gpstracker.data.Words
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.dannylombardo.gpstracker.R
import com.dannylombardo.gpstracker.data.AppDatabase
import com.dannylombardo.gpstracker.data.FuelEconomy
import com.dannylombardo.gpstracker.data.FuelUp
import com.dannylombardo.gpstracker.tracking.Permissions
import com.dannylombardo.gpstracker.ui.MainActivity
import kotlinx.coroutines.flow.first
import java.text.NumberFormat
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import kotlin.math.roundToInt

/**
 * The garage's nudges: maintenance coming due, a tank running low, and the fuel budget
 * filling up. Each is sent once per occasion and can be turned off in the Garage.
 */
object GarageReminders {
    const val CHANNEL = "garage"
    private const val ID_LOW_FUEL = 7_100
    private const val ID_BUDGET = 7_200
    private const val ID_MAINTENANCE_BASE = 7_300
    private const val ID_GLOVEBOX_BASE = 7_900
    private const val ID_RECALL_BASE = 8_300
    private const val ID_WARRANTY_BASE = 8_300

    /** How few kilometres left counts as low. */
    const val LOW_RANGE_KM = 80.0

    fun ensureChannel(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(CHANNEL) != null) return
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, Words.get("lg_garage_channel"), NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = Words.get("lg_garage_channel_detail")
            },
        )
    }

    /** Runs after every drive: analyse it, then check what needs a nudge. */
    suspend fun afterDrive(context: Context, carId: Long?) {
        val repo = GarageRepository.get(context)
        runCatching { repo.analyseAll() }
        val main = AppDatabase.get(context)
        val trips = main.tripDao().observeFinishedTrips().first()
        val fuelUps = main.fuelUpDao().observeAll().first()
        checkMaintenance(context, trips)
        if (carId != null) checkLowFuel(context, carId, trips, fuelUps)
        checkBudget(context, fuelUps, main.wave4Dao().observeCharges().first())
        checkGlovebox(context)
        checkWarranties(context, trips)
        GarageWidget.updateAll(context)
    }

    /** A recall that wasn't in the database at the last check. Worded as a pointer to the source, not a verdict. */
    fun recallFound(context: Context, carId: Long, carName: String, count: Int) {
        notify(
            context,
            ID_RECALL_BASE + (carId % 100).toInt(),
            Words.count("lg_recall_found", count, count, carName),
            Words.get("lg_recall_detail", Recalls.SOURCE),
        )
    }

    /** Insurance, registration and licence dates from the glovebox: 30 and 7 days ahead, once each. */
    suspend fun checkGlovebox(context: Context) {
        if (!GaragePrefs.maintenanceReminder(context)) return
        val main = AppDatabase.get(context)
        val dao = main.ownershipDao()
        val cars = main.carDao().all().associate { it.id to it.name }
        val now = System.currentTimeMillis()
        for (box in dao.gloveboxes()) {
            val due = GloveboxDates.toRemind(box, now, ZoneId.systemDefault())
            if (due.isEmpty()) continue
            due.forEach { (d, _) ->
                val car = cars[box.carId]?.let { " " + Words.get("lg_for_car", it) } ?: ""
                notify(context, ID_GLOVEBOX_BASE + (box.carId % 100).toInt() * 3 + d.paper.ordinal, GloveboxDates.text(d) + car, Words.get("lg_glovebox_detail"))
            }
            val marks = (box.reminded?.split(',').orEmpty() + due.map { it.second }).filter { it.isNotBlank() }.takeLast(20)
            dao.saveGlovebox(box.copy(reminded = marks.joinToString(",")))
        }
    }

    /** Warranties about to end (30 days or 1,500 km out) and ones that just ended, once each. */
    suspend fun checkWarranties(context: Context, trips: List<com.dannylombardo.gpstracker.data.Trip>) {
        if (!GaragePrefs.maintenanceReminder(context)) return
        val items = WarrantyPrefs.load(context)
        if (items.isEmpty()) return
        val cars = AppDatabase.get(context).carDao().all().associate { it.id to it.name }
        val dao = GarageDatabase.get(context).dao()
        val today = LocalDate.now()
        var changed = false
        val updated = items.map { item ->
            val odometer = Maintenance.odometerKm(dao.spec(item.carId), trips, item.carId)
            val (mark, title, text) = Warranty.reminder(Warranty.status(item, odometer, today), cars[item.carId]) ?: return@map item
            notify(context, ID_WARRANTY_BASE + (item.id % 500).toInt(), title, text)
            changed = true
            item.copy(reminded = item.reminded + mark)
        }
        if (changed) WarrantyPrefs.save(context, updated)
    }

    suspend fun checkMaintenance(context: Context, trips: List<com.dannylombardo.gpstracker.data.Trip>) {
        if (!GaragePrefs.maintenanceReminder(context)) return
        val dao = GarageDatabase.get(context).dao()
        val now = System.currentTimeMillis()
        val cars = AppDatabase.get(context).carDao().all().associate { it.id to it.name }
        for (item in dao.items()) {
            if (item.remindedAt != null) continue
            val status = Maintenance.status(item, trips, now, ZoneId.systemDefault())
            if (status.state == Maintenance.State.OK) continue
            val left = when {
                status.state == Maintenance.State.DUE -> Words.get("lg_due_now")
                status.kmLeft != null && (status.daysLeft == null || status.kmLeft < 1_000) -> Words.get("lg_due_in_distance", com.dannylombardo.gpstracker.data.Units.distanceText(status.kmLeft * 1000, decimals = 0))
                status.daysLeft != null -> Words.get("lg_due_in_days", status.daysLeft)
                else -> Words.get("lg_due_soon")
            }
            val car = cars[item.carId]?.let { " " + Words.get("lg_on_car", it) } ?: ""
            notify(context, ID_MAINTENANCE_BASE + (item.id % 500).toInt(), "${item.name}$car", Words.get("lg_due_detail", left))
            dao.setReminded(item.id, now)
        }
    }

    private suspend fun checkLowFuel(
        context: Context,
        carId: Long,
        trips: List<com.dannylombardo.gpstracker.data.Trip>,
        fuelUps: List<FuelUp>,
    ) {
        if (!GaragePrefs.lowFuelReminder(context)) return
        val spec = GarageDatabase.get(context).dao().spec(carId) ?: return
        val carFills = fuelUps.filter { it.carId == carId }
        val lastFull = carFills.filter { it.isFullTank }.maxByOrNull { it.time } ?: return
        if (GaragePrefs.lowFuelSentFor(context) == lastFull.id) return
        val summary = FuelEconomy.summarise(carFills, trips.filter { it.carId == carId })
        val range = FuelPlan.range(spec.fuelTankLitres, summary.averageLitresPer100Km, summary.distanceSinceLastFullMeters?.div(1000)) ?: return
        if (range.kmLeft > LOW_RANGE_KM) return
        notify(
            context,
            ID_LOW_FUEL,
            Words.get("lg_low_fuel_title"),
            Words.get("lg_low_fuel_detail", com.dannylombardo.gpstracker.data.Units.distanceText(range.kmLeft * 1000, decimals = 0)),
        )
        GaragePrefs.setLowFuelSentFor(context, lastFull.id)
    }

    /** Nudges once at 80% of the month's fuel budget and once when it's used up. */
    fun checkBudget(context: Context, fuelUps: List<FuelUp>, charges: List<com.dannylombardo.gpstracker.data.Charge> = emptyList()) {
        if (!GaragePrefs.budgetAlert(context)) return
        val amount = GaragePrefs.monthlyBudget(context) ?: return
        val budget = FuelPlan.budget(fuelUps, amount, LocalDate.now(), ZoneId.systemDefault(), charges)
        val month = YearMonth.now().toString()
        val sent = GaragePrefs.budgetAlertSent(context)
        val money = NumberFormat.getCurrencyInstance()
        val level = when {
            budget.progress >= 1.0 -> 100
            budget.progress >= 0.8 -> 80
            else -> return
        }
        val mark = "$month:$level"
        if (sent == mark || (level == 80 && sent == "$month:100")) return
        if (level == 100) {
            notify(context, ID_BUDGET, Words.get("lg_budget_used_title"), Words.get("lg_budget_used_detail", money.format(budget.spent), money.format(amount)))
        } else {
            notify(context, ID_BUDGET, Words.get("lg_budget_80_title", 80, "%"), Words.get("lg_budget_80_detail", money.format(budget.left), budget.daysLeft))
        }
        GaragePrefs.setBudgetAlertSent(context, mark)
    }

    @SuppressLint("MissingPermission")
    private fun notify(context: Context, id: Int, title: String, text: String) {
        if (!Permissions.hasNotifications(context)) return
        ensureChannel(context)
        val open = PendingIntent.getActivity(
            context,
            id,
            Intent(context, MainActivity::class.java).putExtra(GarageIntents.EXTRA_OPEN, GarageIntents.GARAGE),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_car)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(context).notify(id, notification)
    }
}
