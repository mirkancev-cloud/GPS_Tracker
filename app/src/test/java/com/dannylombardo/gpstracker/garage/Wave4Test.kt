package com.dannylombardo.gpstracker.garage

import com.dannylombardo.gpstracker.data.CarExpense
import com.dannylombardo.gpstracker.data.ExpenseCategory
import com.dannylombardo.gpstracker.data.FuelUp
import com.dannylombardo.gpstracker.data.Trip
import com.dannylombardo.gpstracker.data.WeeklySummary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId

class Wave4Test {
    private val zone = ZoneId.of("America/Toronto")
    private val today = LocalDate.of(2026, 12, 18)
    private val money: (Double) -> String = { String.format(java.util.Locale.US, "$%.2f", it) }

    private fun at(date: LocalDate, hour: Int = 12) = LocalDateTime.of(date.year, date.month, date.dayOfMonth, hour, 0).atZone(zone).toInstant().toEpochMilli()

    private fun fill(id: Long, date: LocalDate, litres: Double, price: Double, car: Long = 1, deletedAt: Long? = null) =
        FuelUp(id = id, time = at(date), litres = litres, pricePerLitre = price, carId = car, deletedAt = deletedAt)

    private fun log(id: Long, date: LocalDate, cost: Double?, itemId: Long? = null, car: Long = 1) =
        MaintenanceLog(id = id, itemId = itemId, carId = car, name = "Job", time = at(date), cost = cost)

    private fun expense(category: ExpenseCategory, date: LocalDate, amount: Double, monthly: Boolean = false, end: LocalDate? = null, car: Long = 1) =
        CarExpense(carId = car, category = category.name, amount = amount, time = at(date), monthly = monthly, endTime = end?.let { at(it) })

    // ---------- Widgets ----------

    @Test
    fun weekWidgetText() {
        val monday = LocalDate.of(2026, 12, 14)
        val trips = listOf(Trip(id = 1, startTime = at(monday), endTime = at(monday) + 600_000, distanceMeters = 41_600.0, isMine = true))
        val w = WidgetText.week(WeeklySummary.of(trips, monday, zone, listOf(fill(1, monday, 40.0, 1.5))), money)
        assertEquals("42", w.km)
        assertEquals("1 drive", w.drives)
        assertEquals("$60.00 on fuel", w.fuel)
        val empty = WidgetText.week(WeeklySummary.of(emptyList(), monday, zone), money)
        assertEquals(WidgetText.Week("0", "0 drives", "No fuel bought"), empty)
    }

    @Test
    fun fuelWidgetText() {
        val f = WidgetText.fuel(fill(1, today.minusDays(3), 38.25, 1.6), 7.64, today, zone, money)
        assertEquals("7.6", f.consumption)
        assertEquals("L/100km average", f.consumptionLabel)
        assertEquals("Last fill-up 3 days ago · 38.3 L · $61.20", f.last.replace("38.2 L", "38.3 L"))
        assertTrue(WidgetText.fuel(fill(1, today, 10.0, 1.0), null, today, zone, money).last.startsWith("Last fill-up today"))
        assertTrue(WidgetText.fuel(fill(1, today.minusDays(1), 10.0, 1.0), null, today, zone, money).last.startsWith("Last fill-up yesterday"))
        val none = WidgetText.fuel(null, null, today, zone, money)
        assertEquals("–", none.consumption)
        assertEquals("L/100km after two full tanks", none.consumptionLabel)
        assertEquals("No fill-ups yet", none.last)
    }

    // ---------- Car budget ----------

    @Test
    fun monthSpendAddsFuelUpkeepAndExpenses() {
        val december = YearMonth.of(2026, 12)
        val spent = CarBudget.spent(
            carId = 1,
            month = december,
            fuelUps = listOf(fill(1, today, 40.0, 1.5), fill(2, today, 40.0, 1.5, deletedAt = 1L), fill(3, today, 40.0, 1.5, car = 2), fill(4, today.minusMonths(1), 40.0, 1.5)),
            logs = listOf(log(1, today, 120.0), log(2, today, null), log(3, today, 500.0, car = 2)),
            expenses = listOf(
                expense(ExpenseCategory.PARKING, today, 20.0),
                expense(ExpenseCategory.PAYMENT, LocalDate.of(2026, 3, 1), 450.0, monthly = true), // still running
                expense(ExpenseCategory.INSURANCE, LocalDate.of(2026, 1, 1), 90.0, monthly = true, end = LocalDate.of(2026, 11, 30)), // ended last month
                expense(ExpenseCategory.OTHER, LocalDate.of(2027, 1, 5), 77.0, monthly = true), // starts next month
                expense(ExpenseCategory.TICKET, today.minusMonths(2), 60.0),
                expense(ExpenseCategory.WASH, today, 15.0, car = 2),
            ),
            zone = zone,
        )
        assertEquals(60.0, spent.fuel, 1e-9)
        assertEquals(120.0, spent.maintenance, 1e-9)
        assertEquals(470.0, spent.other, 1e-9)
        assertEquals(650.0, spent.total, 1e-9)
        val plan = CarBudget.Plan(spent, 800.0, emptyList())
        assertEquals(150.0, plan.left!!, 1e-9)
        assertEquals(0.8125, plan.progress, 1e-9)
        assertNull(CarBudget.Plan(spent, null, emptyList()).left)
    }

    private fun status(id: Long, name: String, daysLeft: Long?, kmLeft: Double?, car: Long = 1) = Maintenance.Status(
        MaintenanceItem(id = id, carId = car, name = name, lastDoneAt = 0), kmSince = 0.0, daysSince = 0, progress = 0.5, kmLeft = kmLeft, daysLeft = daysLeft,
    )

    @Test
    fun setAsidesSpreadKnownCostsOverTheMonthsLeft() {
        val coming = CarBudget.coming(
            carId = 1,
            statuses = listOf(
                status(1, "Oil change", daysLeft = 90, kmLeft = 6_000.0), // 6,000 km at 2,000 a month is 3 months: the same
                status(2, "Brakes", daysLeft = null, kmLeft = 1_000.0), // half a month away by distance
                status(3, "Wipers", daysLeft = 20, kmLeft = null), // never paid for: can't be priced
                status(4, "Coolant", daysLeft = 800, kmLeft = null), // beyond the year ahead
                status(5, "Other car", daysLeft = 10, kmLeft = null, car = 2),
            ),
            logs = listOf(log(1, today.minusYears(1), 80.0, itemId = 1), log(2, today.minusMonths(6), 95.0, itemId = 1), log(3, today.minusYears(2), 400.0, itemId = 2), log(4, today, 900.0, itemId = 4), log(5, today, 50.0, itemId = 5, car = 2)),
            expenses = listOf(
                expense(ExpenseCategory.INSURANCE, LocalDate.of(2026, 6, 18), 1_200.0), // again June 18, 2027
                expense(ExpenseCategory.INSURANCE, LocalDate.of(2025, 6, 18), 1_000.0), // the older bill is ignored
                expense(ExpenseCategory.REGISTRATION, LocalDate.of(2024, 2, 1), 240.0), // yearly, so next Feb 1, 2027
                expense(ExpenseCategory.INSURANCE, today, 100.0, monthly = true), // monthly bills are in the month's spend, not here
                expense(ExpenseCategory.TICKET, today, 300.0), // one-offs don't come back
            ),
            kmPerMonth = 2_000.0,
            today = today,
            zone = zone,
        )
        assertEquals(listOf("Brakes", "Registration", "Oil change", "Insurance"), coming.map { it.name })
        val brakes = coming[0]
        assertEquals(400.0, brakes.perMonth, 1e-9) // due within the month: all of it now
        assertEquals(LocalDate.of(2027, 2, 1), coming[1].due)
        assertEquals(2, coming[1].monthsAway)
        assertEquals(120.0, coming[1].perMonth, 1e-9)
        assertEquals(95.0, coming[2].amount, 1e-9) // the latest price
        assertEquals(3, coming[2].monthsAway)
        assertEquals(6, coming[3].monthsAway)
        assertEquals(200.0, coming[3].perMonth, 1e-9)
        assertEquals(400.0 + 120.0 + 95.0 / 3 + 200.0, CarBudget.Plan(CarBudget.Month(YearMonth.from(today), 0.0, 0.0, 0.0), null, coming).setAside, 1e-9)
    }

    @Test
    fun overdueJobsAndUnknownMileage() {
        val logs = listOf(log(1, today.minusYears(1), 80.0, itemId = 1), log(2, today.minusYears(1), 60.0, itemId = 2))
        val coming = CarBudget.coming(1, listOf(status(1, "Oil change", daysLeft = -12, kmLeft = -300.0), status(2, "Rotation", daysLeft = null, kmLeft = 4_000.0)), logs, emptyList(), kmPerMonth = null, today = today, zone = zone)
        // Overdue is due now; a distance-only job can't be dated without knowing how far the car goes.
        assertEquals(listOf("Oil change"), coming.map { it.name })
        assertEquals(today, coming.single().due)
        assertEquals(1, coming.single().monthsAway)
        assertEquals(1, CarBudget.monthsAway(today, today.plusDays(30)))
        assertEquals(2, CarBudget.monthsAway(today, today.plusDays(31)))
    }

    // ---------- Warranty ----------

    @Test
    fun warrantyCountsDownByDateAndOdometer() {
        val powertrain = WarrantyItem(1, 1, "Powertrain", endDate = today.plusDays(400), endKm = 100_000.0)
        val s = Warranty.status(powertrain, 80_000.0, today)
        assertEquals(Warranty.State.ACTIVE, s.state)
        assertEquals(400L, s.daysLeft)
        assertEquals(20_000.0, s.kmLeft!!, 1e-9)
        assertEquals("13 months or 20,000 km left", s.text.replace("20 000", "20,000"))
        // Close on either limit is "ending soon"; past either is ended.
        assertEquals(Warranty.State.ENDING_SOON, Warranty.status(powertrain, 98_600.0, today).state)
        assertEquals(Warranty.State.ENDING_SOON, Warranty.status(powertrain, 10.0, today.plusDays(370)).state)
        assertEquals(Warranty.State.ENDED, Warranty.status(powertrain, 100_000.0, today).state)
        assertEquals(Warranty.State.ENDED, Warranty.status(powertrain, 10.0, today.plusDays(401)).state)
        // The last day still counts.
        assertEquals("Ends today", Warranty.status(powertrain, 10.0, today.plusDays(400)).text)
        assertEquals("12 days left", Warranty.status(WarrantyItem(2, 1, "Tires", endDate = today.plusDays(12)), 0.0, today).text)
        assertEquals("Ended", Warranty.status(powertrain, 100_500.0, today).text)
        assertEquals("No end set", Warranty.status(WarrantyItem(3, 1, "Rust"), 0.0, today).text)
    }

    @Test
    fun warrantiesSortSoonestFirstWithEndedLast() {
        val items = listOf(
            WarrantyItem(1, 1, "Ended", endDate = today.minusDays(1)),
            WarrantyItem(2, 1, "Far", endDate = today.plusDays(900)),
            WarrantyItem(3, 1, "Near", endDate = today.plusDays(20)),
            WarrantyItem(4, 1, "By km", endKm = 60_000.0),
        )
        assertEquals(listOf("Near", "Far", "By km", "Ended"), Warranty.statuses(items, 50_000.0, today).map { it.item.name })
    }

    @Test
    fun eachWarrantyReminderGoesOutOnce() {
        val item = WarrantyItem(1, 1, "Bumper to bumper", endDate = today.plusDays(20))
        val soon = Warranty.reminder(Warranty.status(item, 0.0, today), "M2")!!
        assertEquals("soon", soon.first)
        assertEquals("Bumper to bumper warranty ends soon on M2", soon.second)
        assertTrue(soon.third.startsWith("20 days left."))
        assertNull(Warranty.reminder(Warranty.status(item.copy(reminded = setOf("soon")), 0.0, today), "M2"))
        // Once it ends there's one more, even if "soon" already went.
        val ended = Warranty.reminder(Warranty.status(item.copy(reminded = setOf("soon")), 0.0, today.plusDays(21)), null)!!
        assertEquals("ended", ended.first)
        assertEquals("Bumper to bumper warranty has ended", ended.second)
        assertNull(Warranty.reminder(Warranty.status(item, 0.0, today.minusDays(100)), null))
    }

    @Test
    fun warrantiesRoundTripAsJson() {
        val items = listOf(
            WarrantyItem(1, 1, "Powertrain \"5/100\"", LocalDate.of(2029, 6, 1), 100_000.0, setOf("soon")),
            WarrantyItem(2, 2, "Battery", null, 160_000.0),
            WarrantyItem(3, 1, "Paint", LocalDate.of(2027, 1, 1), null, setOf("soon", "ended")),
        )
        assertEquals(items, Warranty.decode(Warranty.encode(items)))
        assertEquals(emptyList<WarrantyItem>(), Warranty.decode(null))
        assertEquals(emptyList<WarrantyItem>(), Warranty.decode("not json"))
    }

    // ---------- Before you buy ----------

    @Test
    fun loanPaymentMatchesTheStandardFormula() {
        // $30,000 over 60 months at 6%: $579.98 a month.
        assertEquals(579.98, OwnershipCost.loanPayment(30_000.0, 6.0, 60), 0.01)
        assertEquals(500.0, OwnershipCost.loanPayment(30_000.0, 0.0, 60), 1e-9)
        assertEquals(0.0, OwnershipCost.loanPayment(0.0, 6.0, 60), 1e-9)
    }

    @Test
    fun loanCostIsValueLostPlusInterestNotThePayment() {
        val r = OwnershipCost.estimate(
            OwnershipCost.Input(
                paying = OwnershipCost.Paying.LOAN, price = 35_000.0, downPayment = 5_000.0, ratePercent = 6.0, months = 60, resaleValue = 17_000.0,
                insurancePerMonth = 110.0, kmPerYear = 18_000.0, consumptionPer100Km = 8.0, energyPrice = 1.60, upkeepPerYear = 600.0, registrationPerYear = 240.0,
            ),
        )
        assertEquals(579.98, r.payment, 0.01)
        assertEquals(4_799.0, r.totalInterest, 1.0)
        assertEquals((18_000.0 + r.totalInterest) / 60, r.carPerMonth, 1e-9)
        assertEquals(192.0, r.fuelPerMonth, 1e-9) // 1,500 km a month at 8 L and $1.60
        assertEquals(50.0, r.upkeepPerMonth, 1e-9)
        assertEquals(20.0, r.registrationPerMonth, 1e-9)
        assertEquals(r.carPerMonth + 192.0 + 110.0 + 50.0 + 20.0, r.perMonth, 1e-9)
        assertEquals(r.perMonth * 12 / 18_000, r.perKm!!, 1e-12)
    }

    @Test
    fun leaseAndCash() {
        val lease = OwnershipCost.estimate(OwnershipCost.Input(OwnershipCost.Paying.LEASE, months = 48, leasePayment = 520.0, leaseDueAtSigning = 2_400.0, kmPerYear = 0.0))
        assertEquals(520.0, lease.payment, 1e-9)
        assertEquals(570.0, lease.carPerMonth, 1e-9)
        assertNull(lease.perKm)
        val cash = OwnershipCost.estimate(OwnershipCost.Input(OwnershipCost.Paying.CASH, price = 24_000.0, months = 48, resaleValue = 12_000.0))
        assertEquals(0.0, cash.payment, 1e-9)
        assertEquals(250.0, cash.carPerMonth, 1e-9)
        // A resale above the price doesn't turn into income.
        assertEquals(0.0, OwnershipCost.estimate(OwnershipCost.Input(OwnershipCost.Paying.CASH, price = 10.0, resaleValue = 99.0)).carPerMonth, 1e-9)
    }

    @Test
    fun currentCarAveragesOnlyTheMonthsWithData() {
        val fills = listOf(fill(1, today.minusMonths(1), 100.0, 1.5), fill(2, today.minusMonths(3), 100.0, 1.5), fill(3, today, 999.0, 1.5))
        val expenses = listOf(expense(ExpenseCategory.INSURANCE, today.minusMonths(3), 100.0, monthly = true))
        val c = OwnershipCost.current(1, fills, listOf(log(1, today.minusMonths(2), 300.0)), expenses, kmDriven = 4_500.0, today = today, zone = zone)!!
        // Three full months back: 150+100, 300+100, 150+100. This month isn't finished, so it's left out.
        assertEquals(3, c.months)
        assertEquals(300.0, c.perMonth, 1e-9)
        assertEquals(0.2, c.perKm!!, 1e-9)
        assertNull(OwnershipCost.current(1, emptyList(), emptyList(), emptyList(), 0.0, today, zone))
        assertEquals("$120.00 more a month than your car now", OwnershipCost.compare(420.0, 300.0, money))
        assertEquals("$50.00 less a month than your car now", OwnershipCost.compare(250.0, 300.0, money))
        assertEquals("About the same as your car now", OwnershipCost.compare(300.4, 300.0, money))
        assertEquals(1234.5, OwnershipCost.parse(" 1 234,5 "), 1e-9)
        assertEquals(0.0, OwnershipCost.parse("-5"), 1e-9)
    }

    // ---------- Onboarding demo ----------

    @Test
    fun demoDriveCountsUpThenHolds() {
        val start = OnboardingDemo.at(0f)
        assertEquals(0.0, start.km, 1e-9)
        assertEquals(0, start.speedKmh)
        assertFalse(start.done)
        val middle = OnboardingDemo.at(0.4f)
        assertEquals(6.2, middle.km, 1e-3)
        assertEquals(68, middle.speedKmh)
        assertEquals(9, middle.minutes)
        val end = OnboardingDemo.at(0.9f)
        assertTrue(end.done)
        assertEquals(12.4, end.km, 1e-9)
        assertEquals(18, end.minutes)
        assertEquals(0, end.speedKmh)
        assertEquals(1.53, end.fuelCost, 0.005)
        assertEquals(end, OnboardingDemo.at(1f))
        // Value is shown before any permission is asked for, and Location comes first of those.
        val steps = OnboardingDemo.Step.entries
        assertTrue(steps.indexOf(OnboardingDemo.Step.PREVIEW) < steps.indexOf(OnboardingDemo.Step.LOCATION))
        assertTrue(steps.indexOf(OnboardingDemo.Step.LOCATION) < steps.indexOf(OnboardingDemo.Step.BACKGROUND))
    }
}
