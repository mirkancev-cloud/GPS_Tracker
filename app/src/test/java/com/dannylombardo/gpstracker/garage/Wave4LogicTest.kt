package com.dannylombardo.gpstracker.garage

import com.dannylombardo.gpstracker.data.CarExpense
import com.dannylombardo.gpstracker.data.Charge
import com.dannylombardo.gpstracker.data.FuelUp
import com.dannylombardo.gpstracker.data.HouseholdDriver
import com.dannylombardo.gpstracker.data.Income
import com.dannylombardo.gpstracker.data.Powertrain
import com.dannylombardo.gpstracker.data.TireSet
import com.dannylombardo.gpstracker.data.TireTread
import com.dannylombardo.gpstracker.data.Trip
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class Wave4LogicTest {
    private val zone = ZoneId.of("America/Toronto")

    private fun at(y: Int, m: Int, d: Int) = LocalDateTime.of(y, m, d, 12, 0).atZone(zone).toInstant().toEpochMilli()

    private fun drive(id: Long, time: Long, km: Double, carId: Long = 1, hours: Double = 1.0) =
        Trip(id = id, startTime = time, endTime = time + (hours * 3_600_000).toLong(), distanceMeters = km * 1000, carId = carId)

    private fun charge(id: Long, time: Long, kwh: Double, cost: Double = kwh * 0.1, home: Boolean = true, full: Boolean = true) =
        Charge(id = id, carId = 1, time = time, kwh = kwh, cost = cost, atHome = home, isFull = full)

    // ---- Powertrain ----

    @Test
    fun carsWithoutAPowertrainAreGasCars() {
        assertEquals(Powertrain.GAS, Powertrain.of(null))
        assertEquals(Powertrain.ELECTRIC, Powertrain.of("ELECTRIC"))
        assertFalse(Powertrain.ELECTRIC.burnsFuel)
        assertTrue(Powertrain.PLUG_IN_HYBRID.burnsFuel && Powertrain.PLUG_IN_HYBRID.plugsIn)
        assertFalse(Powertrain.HYBRID.plugsIn)
    }

    // ---- Charging ----

    @Test
    fun kwhPer100KmIsMeasuredBetweenFullCharges() {
        val charges = listOf(
            charge(1, at(2026, 7, 1), 50.0),
            charge(2, at(2026, 7, 3), 20.0, full = false),
            // 20 + 40 kWh over 300 km: 20 kWh/100km.
            charge(3, at(2026, 7, 5), 40.0, cost = 16.0, home = false),
        )
        val trips = listOf(drive(1, at(2026, 7, 2), 100.0), drive(2, at(2026, 7, 4), 200.0), drive(3, at(2026, 7, 6), 999.0))
        val s = ChargeEconomy.summarise(charges, trips)
        assertEquals(20.0, s.kwhPer100Km!!, 1e-9)
        // $2 for the part charge plus $16 public, over 300 km.
        assertEquals(18.0 / 300, s.costPerKm!!, 1e-9)
        assertEquals(70.0 / 110, s.homeShare!!, 1e-9)
    }

    @Test
    fun nothingMeasuredBeforeTwoFullCharges() {
        assertNull(ChargeEconomy.summarise(listOf(charge(1, at(2026, 7, 1), 30.0, full = false), charge(2, at(2026, 7, 2), 50.0)), emptyList()).kwhPer100Km)
    }

    @Test
    fun homeChargesArePricedAtTheHomeRate() {
        assertEquals(4.5, ChargeEconomy.homeCost(45.0, 0.10)!!, 1e-9)
        assertNull(ChargeEconomy.homeCost(45.0, null))
    }

    @Test
    fun winterAndSummerAreComparedOnceBothHaveData() {
        val summer = listOf(charge(1, at(2026, 7, 1), 50.0), charge(2, at(2026, 7, 5), 30.0))
        val trips = listOf(drive(1, at(2026, 7, 2), 200.0), drive(2, at(2027, 1, 12), 200.0))
        assertNull(ChargeEconomy.seasonal(ChargeEconomy.summarise(summer, trips), zone))
        val both = summer + listOf(charge(3, at(2027, 1, 10), 50.0), charge(4, at(2027, 1, 15), 42.0))
        val (winter, summerUse) = ChargeEconomy.seasonal(ChargeEconomy.summarise(both, trips), zone)!!
        assertEquals(21.0, winter, 1e-9)
        assertEquals(15.0, summerUse, 1e-9)
        assertNull(ChargeEconomy.seasonOf(at(2026, 5, 1), zone))
    }

    @Test
    fun chargingCountsAsFuelInTheTrueCost() {
        val c = TrueCost.summarise(
            1, emptyList(), emptyList(), emptyList(), listOf(drive(1, at(2026, 7, 2), 1000.0)), at(2026, 8, 1), zone,
            charges = listOf(charge(1, at(2026, 7, 1), 50.0, cost = 5.0), charge(2, at(2026, 7, 9), 50.0, cost = 20.0)),
        )!!
        assertEquals(25.0, c.fuel, 1e-9)
        assertEquals(0.025, c.perKm!!, 1e-9)
    }

    // ---- Tires ----

    @Test
    fun aMountedSetGathersTheCarsKm() {
        val winter = TireSet(id = 1, carId = 1, name = "Winter", mountedSince = at(2026, 11, 15), kmBefore = 12_000.0)
        val trips = listOf(drive(1, at(2026, 11, 1), 500.0), drive(2, at(2026, 12, 1), 300.0), drive(3, at(2026, 12, 2), 80.0, carId = 2))
        assertEquals(12_300.0, TireLog.km(winter, trips, at(2026, 12, 20)), 1e-9)
        assertEquals(12_000.0, TireLog.km(winter.copy(mountedSince = null), trips, at(2026, 12, 20)), 1e-9)
    }

    @Test
    fun swappingSetsBanksTheKmAndStartsTheOther() {
        val winter = TireSet(id = 1, carId = 1, name = "Winter", mountedSince = at(2026, 11, 15), kmBefore = 12_000.0)
        val summer = TireSet(id = 2, carId = 1, name = "Summer", kmBefore = 30_000.0)
        val other = TireSet(id = 3, carId = 2, name = "Other car", mountedSince = at(2026, 1, 1))
        val trips = listOf(drive(1, at(2026, 12, 1), 300.0))
        val now = at(2027, 4, 15)
        val after = TireLog.mount(listOf(winter, summer, other), 2, trips, now)
        assertNull(after[0].mountedSince)
        assertEquals(12_300.0, after[0].kmBefore, 1e-9)
        assertEquals(now, after[1].mountedSince)
        assertEquals(other, after[2])
        // Mounting what's already on changes nothing.
        assertEquals(after, TireLog.mount(after, 2, trips, now + 1))
    }

    @Test
    fun treadWearProjectsTheKmLeft() {
        val set = TireSet(id = 1, carId = 1, name = "Winter", mountedSince = at(2026, 1, 1))
        val trips = listOf(drive(1, at(2026, 2, 1), 10_000.0))
        val treads = listOf(TireTread(setId = 1, time = at(2026, 1, 2), depthMm = 8.0), TireTread(setId = 1, time = at(2026, 3, 1), depthMm = 6.0))
        // 2 mm in 10,000 km; 4.4 mm to go before 1.6 mm.
        assertEquals(22_000.0, TireLog.kmLeft(1, treads) { TireLog.kmAt(set, trips, it) }!!, 1e-6)
        assertEquals(6.0, TireLog.latestTread(1, treads)!!.depthMm, 1e-9)
        assertNull(TireLog.kmLeft(1, treads.take(1)) { 0.0 })
    }

    // ---- Gig profit ----

    @Test
    fun profitTakesTheBusinessShareOfCosts() {
        val from = at(2026, 12, 1)
        val until = at(2027, 1, 1)
        val trips = listOf(
            drive(1, at(2026, 12, 5), 300.0, hours = 10.0).copy(purpose = "BUSINESS"),
            drive(2, at(2026, 12, 6), 100.0),
            drive(3, at(2026, 11, 6), 500.0).copy(purpose = "BUSINESS"),
        )
        val fuel = listOf(FuelUp(id = 1, time = at(2026, 12, 7), litres = 40.0, pricePerLitre = 1.5, carId = 1))
        val charges = listOf(charge(1, at(2026, 12, 8), 40.0, cost = 20.0))
        val logs = listOf(MaintenanceLog(itemId = null, carId = 1, name = "Oil", time = at(2026, 12, 9), cost = 40.0))
        val expenses = listOf(CarExpense(carId = 1, category = "INSURANCE", amount = 120.0, time = at(2026, 1, 10), monthly = true))
        val incomes = listOf(
            Income(time = at(2026, 12, 5), amount = 400.0, platform = "Uber"),
            Income(time = at(2026, 12, 6), amount = 100.0, platform = " uber ".trim().replaceFirstChar { it.uppercase() }),
            Income(time = at(2026, 12, 9), amount = 50.0),
            Income(time = at(2026, 11, 9), amount = 999.0),
        )
        val s = GigProfit.summarise(from, until, incomes, trips, fuel, charges, logs, expenses, zone)
        assertEquals(550.0, s.income, 1e-9)
        // Three quarters of the km were business: 0.75 x (60 + 20) and 0.75 x (40 + 120).
        assertEquals(60.0, s.fuel, 1e-9)
        assertEquals(120.0, s.otherCosts, 1e-9)
        assertEquals(370.0, s.profit, 1e-9)
        assertEquals(370.0 / 300, s.perKm!!, 1e-9)
        assertEquals(37.0, s.perHour!!, 1e-9)
        assertEquals(mapOf("Uber" to 500.0, "Other" to 50.0), s.byPlatform)
    }

    @Test
    fun noBusinessDrivingMeansNoPerKmFigure() {
        val s = GigProfit.summarise(0, 10, listOf(Income(time = 5, amount = 20.0)), emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), zone)
        assertEquals(20.0, s.profit, 1e-9)
        assertNull(s.perKm)
        assertNull(s.perHour)
    }

    // ---- Drivers ----

    @Test
    fun totalsPerNamedDriver() {
        val drivers = listOf(HouseholdDriver(id = 1, name = "Sam"), HouseholdDriver(id = 2, name = "Alex"))
        val trips = listOf(
            drive(1, 1, 100.0),
            drive(2, 2, 50.0).copy(isMine = true),
            drive(3, 3, 40.0).copy(isMine = false, driverId = 1),
            drive(4, 4, 30.0).copy(isMine = false),
            drive(5, 5, 20.0).copy(isMine = false, driverId = 9),
            drive(6, 6, 70.0).copy(notMyCar = true),
            drive(7, 7, 60.0).copy(deletedAt = 1),
            // A name left on a drive later marked as yours doesn't move it.
            drive(8, 8, 10.0).copy(isMine = true, driverId = 1),
        )
        val rows = DriverTotals.of(trips, drivers)
        assertEquals(listOf("You", "Sam", "Alex", "Someone else"), rows.map { it.name })
        assertEquals(160.0, rows[0].km, 1e-9)
        assertEquals(40.0, rows[1].km, 1e-9)
        assertEquals(0, rows[2].drives)
        assertEquals(50.0, rows[3].km, 1e-9)
        assertTrue(rows[0].isYou)
    }

    @Test
    fun aNamedDriversBusinessDriveStaysOutOfTheLogbook() {
        val theirs = drive(1, 1, 40.0).copy(isMine = false, driverId = 1, purpose = "BUSINESS")
        assertFalse(Logbook.isBusiness(theirs))
    }
}
