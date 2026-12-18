package com.dannylombardo.gpstracker.garage

import com.dannylombardo.gpstracker.data.CarExpense
import com.dannylombardo.gpstracker.data.CarLease
import com.dannylombardo.gpstracker.data.ExpenseCategory
import com.dannylombardo.gpstracker.data.FuelUp
import com.dannylombardo.gpstracker.data.Glovebox
import com.dannylombardo.gpstracker.data.Trip
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class OwnershipLogicTest {
    private val zone = ZoneId.of("America/Toronto")

    private fun at(y: Int, m: Int, d: Int) = LocalDateTime.of(y, m, d, 12, 0).atZone(zone).toInstant().toEpochMilli()

    private fun drive(id: Long, time: Long, km: Double, carId: Long = 1) =
        Trip(id = id, startTime = time, endTime = time + 3_600_000, distanceMeters = km * 1000, carId = carId)

    // ---- Lease ----

    private val lease = CarLease(carId = 1, startTime = at(2026, 1, 1), endTime = at(2029, 1, 1), yearlyKm = 20_000.0, feePerKm = 0.15)

    @Test
    fun leaseOverThePaceProjectsAnOverageBill() {
        // One year in (a third of the lease) with 25,000 km: 5,000 over the pace.
        val trips = listOf(drive(1, at(2026, 6, 1), 25_000.0), drive(2, at(2026, 6, 2), 900.0, carId = 2), drive(3, at(2025, 6, 1), 500.0))
        val s = LeasePlan.status(lease, trips, at(2027, 1, 1))!!
        assertEquals(60_000.0, s.allowedKm, 100.0)
        assertEquals(25_000.0, s.drivenKm, 1e-9)
        assertEquals(20_000.0, s.paceKm, 100.0)
        assertEquals(5_000.0, s.aheadKm, 100.0)
        assertEquals(75_000.0, s.projectedKm, 300.0)
        assertEquals(15_000.0 * 0.15, LeasePlan.overageBill(s, lease), 50.0)
        assertEquals(731L, s.daysLeft)
    }

    @Test
    fun leaseUnderThePaceOwesNothing() {
        val s = LeasePlan.status(lease.copy(kmAtStart = 2_000.0), listOf(drive(1, at(2026, 6, 1), 10_000.0)), at(2027, 1, 1))!!
        assertEquals(12_000.0, s.drivenKm, 1e-9)
        assertTrue(s.aheadKm < 0)
        assertEquals(0.0, LeasePlan.overageBill(s, lease), 1e-9)
        // 48,000 km left over 731 days.
        assertEquals(48_000.0 / 731, LeasePlan.kmPerDayLeft(s)!!, 0.2)
    }

    @Test
    fun aLeaseWithoutDatesOrAllowanceHasNoStatus() {
        assertNull(LeasePlan.status(lease.copy(endTime = lease.startTime), emptyList(), at(2027, 1, 1)))
        assertNull(LeasePlan.status(lease.copy(yearlyKm = 0.0), emptyList(), at(2027, 1, 1)))
    }

    // ---- True cost ----

    @Test
    fun monthlyCostsCountOncePerMonthInTheWindow() {
        val insurance = CarExpense(carId = 1, category = "INSURANCE", amount = 100.0, time = at(2026, 1, 15), monthly = true)
        assertEquals(12, TrueCost.occurrences(insurance, at(2026, 1, 1), at(2027, 1, 1), zone))
        assertEquals(3, TrueCost.occurrences(insurance, at(2026, 10, 1), at(2027, 1, 1), zone))
        assertEquals(2, TrueCost.occurrences(insurance.copy(endTime = at(2026, 2, 20)), at(2026, 1, 1), at(2027, 1, 1), zone))
        val ticket = CarExpense(carId = 1, category = "TICKET", amount = 60.0, time = at(2026, 5, 1))
        assertEquals(1, TrueCost.occurrences(ticket, at(2026, 1, 1), at(2027, 1, 1), zone))
        assertEquals(0, TrueCost.occurrences(ticket, at(2026, 6, 1), at(2027, 1, 1), zone))
    }

    @Test
    fun trueCostAddsFuelMaintenanceAndTheRestPerKm() {
        val now = at(2026, 12, 20)
        val expenses = listOf(
            CarExpense(carId = 1, category = "INSURANCE", amount = 100.0, time = at(2026, 1, 15), monthly = true),
            CarExpense(carId = 1, category = "TICKET", amount = 60.0, time = at(2026, 5, 1)),
            CarExpense(carId = 2, category = "PARKING", amount = 999.0, time = at(2026, 5, 1)),
        )
        val fuel = listOf(FuelUp(id = 1, time = at(2026, 3, 1), litres = 40.0, pricePerLitre = 1.5, carId = 1))
        val logs = listOf(MaintenanceLog(itemId = null, carId = 1, name = "Oil", time = at(2026, 4, 1), cost = 80.0))
        val trips = listOf(drive(1, at(2026, 2, 1), 10_000.0))
        val c = TrueCost.summarise(1, expenses, fuel, logs, trips, now, zone)!!
        assertEquals(12, c.months)
        assertEquals(60.0, c.fuel, 1e-9)
        assertEquals(80.0, c.maintenance, 1e-9)
        // Insurance on the 15th of Jan..Dec: 12 payments.
        assertEquals(1200.0, c.byCategory.getValue(ExpenseCategory.INSURANCE), 1e-9)
        assertEquals(1400.0, c.total, 1e-9)
        assertEquals(0.14, c.perKm!!, 1e-9)
        assertNull(TrueCost.summarise(9, expenses, fuel, logs, trips, now, zone))
    }

    // ---- Glovebox ----

    @Test
    fun papersAreRemindedAt30DaysThenAt7Once() {
        val box = Glovebox(carId = 1, insuranceRenewal = at(2027, 3, 1), licenceExpiry = at(2030, 1, 1))
        assertTrue(GloveboxDates.toRemind(box, at(2027, 1, 20), zone).isEmpty())
        val first = GloveboxDates.toRemind(box, at(2027, 2, 5), zone)
        assertEquals(listOf(GloveboxDates.Paper.INSURANCE), first.map { it.first.paper })
        assertEquals("Insurance renewal is due in 24 days", GloveboxDates.text(first.single().first))
        val after = box.copy(reminded = first.single().second)
        assertTrue(GloveboxDates.toRemind(after, at(2027, 2, 6), zone).isEmpty())
        // Inside the last week it's a different reminder.
        assertEquals(1, GloveboxDates.toRemind(after, at(2027, 2, 25), zone).size)
        // Long past: not nagged about.
        assertTrue(GloveboxDates.toRemind(box, at(2027, 4, 1), zone).isEmpty())
        // A new date gets its reminders afresh.
        assertEquals(1, GloveboxDates.toRemind(after.copy(insuranceRenewal = at(2028, 3, 1)), at(2028, 2, 10), zone).size)
    }

    @Test
    fun photoNamesRoundTrip() {
        assertEquals(listOf("a.jpg", "b.jpg"), Glovebox(carId = 1, photos = "a.jpg,b.jpg").photoFiles)
        assertTrue(Glovebox(carId = 1).photoFiles.isEmpty())
    }
}
