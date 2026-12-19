package com.dannylombardo.gpstracker.garage

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/**
 * Guards the backup against the usual slip: a table or setting added to the app but not to
 * the backup. The table lists are checked against the schemas Room exports; the settings
 * kept outside the database are round-tripped through the same functions the backup uses.
 *
 * What this can't do without a phone is run the real file through SQLite: writing and
 * reading the JSON file itself and the insert of each row are only exercised on a device.
 */
class BackupCoverageTest {

    /** Every table in the newest exported schema of [database]. */
    private fun tablesOf(database: String): Set<String>? {
        val newest = File("schemas/$database").listFiles { f -> f.name.endsWith(".json") }
            ?.maxByOrNull { it.name.removeSuffix(".json").toInt() } ?: return null
        val entities = JSONObject(newest.readText()).getJSONObject("database").getJSONArray("entities")
        return (0 until entities.length()).map { entities.getJSONObject(it).getString("tableName") }.toSet()
    }

    @Test
    fun everyTableOfTheMainDatabaseIsBackedUp() {
        val tables = tablesOf("com.dannylombardo.gpstracker.data.AppDatabase")
        assumeTrue(tables != null)
        assertEquals(tables, Backup.mainTables.toSet())
    }

    @Test
    fun everyGarageAndRacingTableIsBackedUp() {
        val garage = tablesOf("com.dannylombardo.gpstracker.garage.GarageDatabase")
        val racing = tablesOf("com.dannylombardo.gpstracker.racing.RacingDatabase")
        assumeTrue(garage != null && racing != null)
        assertEquals(garage, Backup.garageTables.toSet())
        assertEquals(racing, Backup.racingTables.toSet())
    }

    @Test
    fun wave4And5TablesAreInTheBackup() {
        for (table in listOf("charges", "tire_sets", "tire_treads", "incomes", "household_drivers", "car_leases", "car_expenses", "glovebox", "odometer_readings")) {
            assertTrue(table, table in Backup.mainTables)
        }
    }

    @Test
    fun routePointsAreRestoredAfterTheirTrips() {
        // Restore inserts in list order; a point needs its trip to exist first.
        assertTrue(Backup.mainTables.indexOf("trips") < Backup.mainTables.indexOf("route_points"))
    }

    private val phone = mapOf(
        BackupPrefs.BUDGET to mapOf("car_1" to 450f, "car_2" to 300.5f),
        BackupPrefs.WARRANTIES to mapOf("items" to """[{"name":"Powertrain"}]"""),
        BackupPrefs.VEHICLE_TYPES to mapOf("car_2" to "MOTORCYCLE"),
        BackupPrefs.PHEV to mapOf("car_1" to 6.5f),
    )

    @Test
    fun settingsOutsideTheDatabaseRoundTrip() {
        val inBackup = BackupPrefs.entries(phone)
        assertEquals(5, inBackup.size)
        assertEquals(450f, inBackup["car_budget/car_1"])
        assertEquals("MOTORCYCLE", inBackup["vehicle_types/car_2"])
        // Mixed in with the plain Garage settings, as in the real file, and read back.
        val restored = BackupPrefs.plan(inBackup + mapOf("monthly_fuel_budget" to 200.0, "low_fuel_reminder" to true))
        assertEquals(phone, restored)
    }

    @Test
    fun numbersComeBackFromTheFileAsDoublesAndStillRestore() {
        // The backup reader hands every number back as a Long or a Double.
        val restored = BackupPrefs.plan(mapOf("car_budget/car_1" to 450.0, "phev_gas/car_1" to 6L))
        assertEquals(450.0, (restored.getValue(BackupPrefs.BUDGET).getValue("car_1") as Number).toDouble(), 1e-9)
        assertEquals(6.0, (restored.getValue(BackupPrefs.PHEV).getValue("car_1") as Number).toDouble(), 1e-9)
    }

    @Test
    fun aBackupFromBeforeWave4RestoresWithTheseSettingsEmpty() {
        // Only the settings that existed then. The cars are replaced by the backup's, so
        // budgets and vehicle types by car number must not survive from the phone.
        val old = mapOf<String, Any?>("monthly_fuel_budget" to 200.0, "low_fuel_reminder" to true, "maintenance_reminder" to false)
        val restored = BackupPrefs.plan(old)
        assertEquals(BackupPrefs.FILES.toSet(), restored.keys)
        assertTrue(restored.values.all { it.isEmpty() })
    }

    @Test
    fun unknownOrOddEntriesAreIgnored() {
        val restored = BackupPrefs.plan(mapOf("some_future_file/key" to 1L, "car_budget/car_1" to null, "car_budget/car_2" to true, "/x" to 1L))
        assertTrue(restored.values.all { it.isEmpty() })
    }
}
