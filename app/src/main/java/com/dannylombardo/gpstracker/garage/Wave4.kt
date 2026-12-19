package com.dannylombardo.gpstracker.garage

import com.dannylombardo.gpstracker.data.Words
import com.dannylombardo.gpstracker.data.CarExpense
import com.dannylombardo.gpstracker.data.ExpenseCategory
import com.dannylombardo.gpstracker.data.FuelUp
import com.dannylombardo.gpstracker.data.WeeklySummary
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.pow
import kotlin.math.roundToInt

/** The words on the two small home-screen widgets, worked out apart from the widget so they can be tested. */
object WidgetText {
    data class Week(val km: String, val drives: String, val fuel: String)

    fun week(week: WeeklySummary, money: (Double) -> String): Week = Week(
        km = String.format(Locale.getDefault(), "%.0f", week.distanceMeters / 1000),
        drives = Words.count("lg_n_drives", week.driveCount, week.driveCount),
        fuel = if (week.fuelUps.isEmpty()) Words.get("lg_widget_no_fuel") else Words.get("lg_weekly_on_fuel", money(week.moneySpent)),
    )

    data class Fuel(val consumption: String, val consumptionLabel: String, val last: String)

    /** [average] is the car's real L/100km, or null until two full tanks are logged. */
    fun fuel(last: FuelUp?, average: Double?, today: LocalDate, zone: ZoneId, money: (Double) -> String): Fuel {
        val lastLine = if (last == null) {
            Words.get("lg_widget_no_fills")
        } else {
            val date = Instant.ofEpochMilli(last.time).atZone(zone).toLocalDate()
            val days = ChronoUnit.DAYS.between(date, today)
            val whenText = when {
                days <= 0L -> Words.get("lg_today_lower")
                days == 1L -> Words.get("lg_yesterday_lower")
                else -> Words.get("lg_days_ago", days)
            }
            Words.get("lg_widget_last_fill", whenText, String.format(Locale.getDefault(), "%.1f", last.litres), money(last.totalCost))
        }
        return Fuel(
            consumption = average?.let { String.format(Locale.getDefault(), "%.1f", it) } ?: "–",
            consumptionLabel = if (average == null) Words.get("lg_widget_l100_pending") else Words.get("lg_widget_l100_average"),
            last = lastLine,
        )
    }
}

/**
 * A monthly budget for the whole car, not just fuel, and how much to put aside each
 * month for costs that are known to be coming.
 *
 * Spent this month is fuel, logged maintenance and the car's other expenses (a monthly
 * one counts in every month it runs). Coming costs are maintenance jobs that will fall
 * due, priced at what the same job cost last time, and yearly bills (insurance and
 * registration paid in one go), expected a year after the last one. Each is spread over
 * the months left until it's due, so the set-aside is what keeps the bill from being a
 * surprise.
 */
object CarBudget {
    /** Costs further out than this aren't planned for yet. */
    const val HORIZON_MONTHS = 12

    data class Month(val month: YearMonth, val fuel: Double, val maintenance: Double, val other: Double) {
        val total: Double get() = fuel + maintenance + other
    }

    data class Coming(val name: String, val amount: Double, val due: LocalDate, val monthsAway: Int) {
        /** What to put aside each month from now so it's covered when it lands. */
        val perMonth: Double get() = amount / monthsAway.coerceAtLeast(1)
    }

    data class Plan(val spent: Month, val budget: Double?, val coming: List<Coming>) {
        val setAside: Double get() = coming.sumOf { it.perMonth }
        val left: Double? get() = budget?.let { it - spent.total }
        val progress: Double get() = if (budget != null && budget > 0) spent.total / budget else 0.0
    }

    /** What [carId] cost in [month]. */
    fun spent(carId: Long, month: YearMonth, fuelUps: List<FuelUp>, logs: List<MaintenanceLog>, expenses: List<CarExpense>, zone: ZoneId): Month {
        fun monthOf(ms: Long) = YearMonth.from(Instant.ofEpochMilli(ms).atZone(zone))
        val other = expenses.filter { it.carId == carId }.sumOf { e ->
            val start = monthOf(e.time)
            when {
                !e.monthly -> if (start == month) e.amount else 0.0
                month < start -> 0.0
                e.endTime != null && month > monthOf(e.endTime) -> 0.0
                else -> e.amount
            }
        }
        return Month(
            month = month,
            fuel = fuelUps.filter { it.carId == carId && it.deletedAt == null && monthOf(it.time) == month }.sumOf { it.totalCost },
            maintenance = logs.filter { it.carId == carId && monthOf(it.time) == month }.sumOf { it.cost ?: 0.0 },
            other = other,
        )
    }

    /**
     * Costs known to be coming for [carId] within [HORIZON_MONTHS], soonest first.
     * [kmPerMonth] is how far the car usually goes, for jobs that are due by distance.
     */
    fun coming(
        carId: Long,
        statuses: List<Maintenance.Status>,
        logs: List<MaintenanceLog>,
        expenses: List<CarExpense>,
        kmPerMonth: Double?,
        today: LocalDate,
        zone: ZoneId,
    ): List<Coming> {
        val out = ArrayList<Coming>()
        for (s in statuses.filter { it.item.carId == carId }) {
            // Priced at what this job cost last time; a job never paid for can't be planned.
            val cost = logs.filter { it.itemId == s.item.id && (it.cost ?: 0.0) > 0 }.maxByOrNull { it.time }?.cost ?: continue
            val byTime = s.daysLeft?.let { today.plusDays(it.coerceAtLeast(0)) }
            val byKm = s.kmLeft?.let { left ->
                if (left <= 0) today else kmPerMonth?.takeIf { it > 0 }?.let { today.plusDays((left / it * 30.4).toLong()) }
            }
            val due = listOfNotNull(byTime, byKm).minOrNull() ?: continue
            out += Coming(s.item.name, cost, due, monthsAway(today, due))
        }
        // A yearly bill: the latest one-off payment in the category, expected again a year on.
        for (category in listOf(ExpenseCategory.INSURANCE, ExpenseCategory.REGISTRATION)) {
            val last = expenses.filter { it.carId == carId && !it.monthly && it.category == category.name && it.amount > 0 }.maxByOrNull { it.time } ?: continue
            var due = Instant.ofEpochMilli(last.time).atZone(zone).toLocalDate().plusYears(1)
            while (due.isBefore(today)) due = due.plusYears(1)
            out += Coming(category.label, last.amount, due, monthsAway(today, due))
        }
        return out.filter { it.monthsAway <= HORIZON_MONTHS }.sortedBy { it.due }
    }

    /** Whole months of saving left before [due], at least one. */
    fun monthsAway(today: LocalDate, due: LocalDate): Int =
        ceil(ChronoUnit.DAYS.between(today, due).coerceAtLeast(0) / 30.4).toInt().coerceAtLeast(1)
}

/** Something covered on a car until a date, an odometer reading, or whichever comes first. */
data class WarrantyItem(
    val id: Long,
    val carId: Long,
    val name: String,
    val endDate: LocalDate? = null,
    val endKm: Double? = null,
    /** Which reminders already went out ("soon", "ended"), so each is sent once. */
    val reminded: Set<String> = emptySet(),
)

/** Warranty countdowns against the calendar and the car's odometer. Kept as JSON in prefs, not in a database. */
object Warranty {
    /** "Ending soon" from this close. */
    const val SOON_DAYS = 30L
    const val SOON_KM = 1_500.0

    enum class State { ACTIVE, ENDING_SOON, ENDED }

    data class Status(val item: WarrantyItem, val daysLeft: Long?, val kmLeft: Double?) {
        val state: State
            get() = when {
                (daysLeft != null && daysLeft < 0) || (kmLeft != null && kmLeft <= 0) -> State.ENDED
                (daysLeft != null && daysLeft <= SOON_DAYS) || (kmLeft != null && kmLeft <= SOON_KM) -> State.ENDING_SOON
                else -> State.ACTIVE
            }

        /** "Ended", "12 days or 800 km left", "2 years left"... whichever limits exist. */
        val text: String
            get() {
                if (state == State.ENDED) return Words.get("lg_warranty_ended")
                if (daysLeft == 0L) return Words.get("lg_warranty_ends_today")
                val time = daysLeft?.let {
                    when {
                        it == 1L -> Words.get("lg_span_one_day")
                        it < 60 -> Words.get("lg_span_days", it)
                        it < 730 -> Words.get("lg_span_months", it / 30)
                        else -> Words.get("lg_span_years", it / 365)
                    }
                }
                val km = kmLeft?.let { String.format(Locale.getDefault(), "%,.0f km", it) }
                return when {
                    time != null && km != null -> Words.get("lg_warranty_time_or_km_left", time, km)
                    time != null || km != null -> Words.get("lg_warranty_left", time ?: km)
                    else -> Words.get("lg_warranty_no_end")
                }
            }
    }

    fun status(item: WarrantyItem, odometerKm: Double, today: LocalDate): Status =
        Status(item, item.endDate?.let { ChronoUnit.DAYS.between(today, it) }, item.endKm?.let { it - odometerKm })

    /** Soonest to end first; ended ones last. */
    fun statuses(items: List<WarrantyItem>, odometerKm: Double, today: LocalDate): List<Status> =
        items.map { status(it, odometerKm, today) }
            .sortedWith(compareBy<Status> { it.state == State.ENDED }.thenBy { it.daysLeft ?: Long.MAX_VALUE }.thenBy { it.kmLeft ?: Double.MAX_VALUE })

    /** The reminder to send for [status] now, as its mark and wording, or null when there's none (or it already went out). */
    fun reminder(status: Status, carName: String?): Triple<String, String, String>? {
        val mark = when (status.state) {
            State.ACTIVE -> return null
            State.ENDING_SOON -> "soon"
            State.ENDED -> "ended"
        }
        if (mark in status.item.reminded) return null
        val car = carName?.let { " " + Words.get("lg_on_car", it) } ?: ""
        return if (mark == "soon") {
            Triple(mark, Words.get("lg_warranty_soon_title", status.item.name, car), Words.get("lg_warranty_soon_detail", status.text))
        } else {
            Triple(mark, Words.get("lg_warranty_ended_title", status.item.name, car), Words.get("lg_warranty_ended_detail"))
        }
    }

    fun encode(items: List<WarrantyItem>): String = JSONArray().apply {
        items.forEach { w ->
            put(
                JSONObject().put("id", w.id).put("carId", w.carId).put("name", w.name)
                    .put("endDate", w.endDate?.toString() ?: JSONObject.NULL)
                    .put("endKm", w.endKm ?: JSONObject.NULL)
                    .put("reminded", JSONArray(w.reminded.sorted())),
            )
        }
    }.toString()

    fun decode(text: String?): List<WarrantyItem> = runCatching {
        val array = JSONArray(text ?: return emptyList())
        (0 until array.length()).mapNotNull { i ->
            val o = array.optJSONObject(i) ?: return@mapNotNull null
            val reminded = o.optJSONArray("reminded")
            WarrantyItem(
                id = o.getLong("id"),
                carId = o.getLong("carId"),
                name = o.getString("name"),
                endDate = if (o.isNull("endDate")) null else runCatching { LocalDate.parse(o.getString("endDate")) }.getOrNull(),
                endKm = if (o.isNull("endKm")) null else o.getDouble("endKm"),
                reminded = (0 until (reminded?.length() ?: 0)).map { reminded!!.getString(it) }.toSet(),
            )
        }
    }.getOrDefault(emptyList())
}

object WarrantyPrefs {
    private const val FILE = "warranties"
    private const val KEY = "items"

    fun load(context: android.content.Context): List<WarrantyItem> =
        Warranty.decode(context.getSharedPreferences(FILE, android.content.Context.MODE_PRIVATE).getString(KEY, null))

    fun save(context: android.content.Context, items: List<WarrantyItem>) {
        context.getSharedPreferences(FILE, android.content.Context.MODE_PRIVATE).edit().putString(KEY, Warranty.encode(items)).apply()
    }
}

/**
 * "Before you buy": what a car would really cost to own each month and per kilometre,
 * so it can be put beside what the current car costs. An estimate from what's typed in;
 * it isn't financial advice.
 */
object OwnershipCost {
    enum class Paying { CASH, LOAN, LEASE }

    data class Input(
        val paying: Paying,
        /** Purchase price with taxes (cash and loan). */
        val price: Double = 0.0,
        val downPayment: Double = 0.0,
        /** Yearly interest rate in percent (loan). */
        val ratePercent: Double = 0.0,
        /** Loan or lease length in months; for cash, how long you'd keep the car. */
        val months: Int = 60,
        /** What it would sell for at the end (cash and loan). */
        val resaleValue: Double = 0.0,
        /** Lease payment with taxes, and what's due at signing. */
        val leasePayment: Double = 0.0,
        val leaseDueAtSigning: Double = 0.0,
        val insurancePerMonth: Double = 0.0,
        val kmPerYear: Double = 15_000.0,
        /** L/100km, or kWh/100km for an electric car. */
        val consumptionPer100Km: Double = 0.0,
        /** Per litre, or per kWh. */
        val energyPrice: Double = 0.0,
        val upkeepPerYear: Double = 0.0,
        val registrationPerYear: Double = 0.0,
    )

    data class Result(
        /** The payment that leaves your account each month (0 for cash). */
        val payment: Double,
        /** What the car itself costs a month: lease cost, or the value it loses plus loan interest. */
        val carPerMonth: Double,
        val fuelPerMonth: Double,
        val insurancePerMonth: Double,
        val upkeepPerMonth: Double,
        val registrationPerMonth: Double,
        val totalInterest: Double,
        val kmPerYear: Double,
    ) {
        val perMonth: Double get() = carPerMonth + fuelPerMonth + insurancePerMonth + upkeepPerMonth + registrationPerMonth
        val perKm: Double? get() = if (kmPerYear > 0) perMonth * 12 / kmPerYear else null
    }

    /** The usual loan payment: [principal] paid off over [months] at [ratePercent] a year. */
    fun loanPayment(principal: Double, ratePercent: Double, months: Int): Double {
        if (principal <= 0 || months <= 0) return 0.0
        val r = ratePercent / 100 / 12
        return if (r <= 0) principal / months else principal * r / (1 - (1 + r).pow(-months))
    }

    fun estimate(i: Input): Result {
        val months = i.months.coerceAtLeast(1)
        val fuel = i.kmPerYear / 12 / 100 * i.consumptionPer100Km * i.energyPrice
        val (payment, car, interest) = when (i.paying) {
            Paying.LEASE -> Triple(i.leasePayment, i.leasePayment + i.leaseDueAtSigning / months, 0.0)
            Paying.CASH -> Triple(0.0, (i.price - i.resaleValue).coerceAtLeast(0.0) / months, 0.0)
            Paying.LOAN -> {
                val principal = (i.price - i.downPayment).coerceAtLeast(0.0)
                val pay = loanPayment(principal, i.ratePercent, months)
                val paidInterest = (pay * months - principal).coerceAtLeast(0.0)
                // What owning it costs is the value it loses plus the interest, not the payment itself.
                Triple(pay, ((i.price - i.resaleValue).coerceAtLeast(0.0) + paidInterest) / months, paidInterest)
            }
        }
        return Result(payment, car, fuel, i.insurancePerMonth, i.upkeepPerYear / 12, i.registrationPerYear / 12, interest, i.kmPerYear)
    }

    /** What the current car has cost a month over the last [months] months, from what was logged. */
    data class Current(val perMonth: Double, val perKm: Double?, val months: Int)

    fun current(carId: Long, fuelUps: List<FuelUp>, logs: List<MaintenanceLog>, expenses: List<CarExpense>, kmDriven: Double, today: LocalDate, zone: ZoneId, months: Int = 12): Current? {
        val all = (1..months).map { CarBudget.spent(carId, YearMonth.from(today).minusMonths(it.toLong()), fuelUps, logs, expenses, zone) }
        // Only count back as far as there's anything logged, so a new install isn't averaged over empty months.
        val used = all.dropLastWhile { it.total == 0.0 }
        if (used.isEmpty()) return null
        val total = used.sumOf { it.total }
        return Current(total / used.size, if (kmDriven > 0) total / kmDriven else null, used.size)
    }

    fun parse(text: String): Double = text.trim().replace(',', '.').replace(" ", "").toDoubleOrNull()?.takeIf { it >= 0 } ?: 0.0

    /** "$120 more a month" / "$85 less a month" / "about the same". */
    fun compare(candidate: Double, current: Double, money: (Double) -> String): String {
        val diff = candidate - current
        return when {
            kotlin.math.abs(diff) < 1 -> Words.get("lg_compare_same")
            diff > 0 -> Words.get("lg_compare_more", money(diff))
            else -> Words.get("lg_compare_less", money(-diff))
        }
    }
}

/** The sample drive the welcome screens play before asking for any permission. */
object OnboardingDemo {
    /** The demo's numbers at [progress] (0 to 1) through its loop: a 12.4 km, 18 minute drive at 7.6 L/100km and $1.62 a litre. */
    data class Frame(val km: Double, val minutes: Int, val speedKmh: Int, val fuelCost: Double, val done: Boolean)

    const val TOTAL_KM = 12.4
    const val TOTAL_MINUTES = 18

    fun at(progress: Float): Frame {
        // The drive fills the first 80% of the loop; the rest holds on the finished drive.
        val p = (progress / 0.8f).coerceIn(0f, 1f).toDouble()
        val km = TOTAL_KM * p
        val done = p >= 1.0
        // Pulls away, cruises, slows to a stop.
        val speed = if (done) 0 else (68 * kotlin.math.sin(Math.PI * p).pow(0.6)).roundToInt()
        return Frame(km, (TOTAL_MINUTES * p).roundToInt(), speed, km / 100 * 7.6 * 1.62, done)
    }

    /** The onboarding steps in order, so the screen and its tests agree on where each one is. */
    enum class Step { WELCOME, PREVIEW, LOCATION, ACTIVITY, BACKGROUND, CAR, BLUETOOTH }
}
