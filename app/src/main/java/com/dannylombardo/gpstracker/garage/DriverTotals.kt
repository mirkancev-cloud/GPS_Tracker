package com.dannylombardo.gpstracker.garage

import com.dannylombardo.gpstracker.data.Words
import com.dannylombardo.gpstracker.data.Driver
import com.dannylombardo.gpstracker.data.HouseholdDriver
import com.dannylombardo.gpstracker.data.Trip

/**
 * Who drove how much. You, each named household driver, and "Someone else" for drives
 * marked that way without a name. Drives in a car that isn't yours count for nobody, and
 * the business logbook still only takes your own drives.
 */
object DriverTotals {
    data class Row(val name: String, val driverId: Long?, val isYou: Boolean, val km: Double, val drives: Int, val millis: Long)

    const val YOU = "You"
    const val UNNAMED = "Someone else"

    fun of(trips: List<Trip>, drivers: List<HouseholdDriver>): List<Row> {
        val kept = trips.filter { it.deletedAt == null && it.endTime != null && !it.notMyCar }
        val names = drivers.associate { it.id to it.name }
        fun row(name: String, id: Long?, you: Boolean, list: List<Trip>) = Row(
            name, id, you, list.sumOf { it.distanceMeters } / 1000, list.size, list.sumOf { (it.endTime ?: it.startTime) - it.startTime },
        )
        val others = kept.filter { it.driver == Driver.SOMEONE_ELSE }
        // A name that was deleted falls back to plain "Someone else".
        val named = others.filter { it.driverId in names }.groupBy { it.driverId!! }
        val unnamed = others.filter { it.driverId !in names }
        return listOf(row(Words.get("lg_driver_you"), null, true, kept.filter { it.countsAsMine })) +
            drivers.map { d -> row(d.name, d.id, false, named[d.id].orEmpty()) }.sortedByDescending { it.km } +
            listOfNotNull(row(Words.get("lg_driver_someone_else"), null, false, unnamed).takeIf { it.drives > 0 })
    }
}
