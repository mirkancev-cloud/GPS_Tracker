package com.dannylombardo.gpstracker.garage

import com.dannylombardo.gpstracker.data.FuelEconomy
import com.dannylombardo.gpstracker.data.FuelGrade
import com.dannylombardo.gpstracker.data.FuelUp

/**
 * Which station and grade does best in this car, by what it really did: L/100km and what
 * 100 km cost. Each full-tank-to-full-tank stretch is credited to the fill-up that started
 * it, because that's the fuel the car was burning; part fills in between are ignored for
 * crediting. Cost per 100 km is the stretch's consumption at the price paid for that fuel,
 * so a cheap station that burns more can still lose to a dearer one.
 */
object GradeCompare {

    data class Row(
        /** The station as you typed it (trimmed), or null for fill-ups without one. */
        val station: String?,
        val grade: FuelGrade?,
        val litresPer100Km: Double,
        val costPer100Km: Double,
        val distanceKm: Double,
        /** How many full tanks went into it: one tank is only a hint. */
        val tanks: Int,
    )

    /** At least this much driving before a station or grade is ranked at all. */
    const val MIN_KM = 100.0

    /** The car's stations and grades, cheapest per 100 km first. */
    fun rank(economy: FuelEconomy.Summary): List<Row> {
        val fulls = economy.fuelUps.filter { it.isFullTank }
        data class Key(val station: String?, val grade: FuelGrade?)
        data class Acc(var litres: Double = 0.0, var meters: Double = 0.0, var paid: Double = 0.0, var tanks: Int = 0)

        val byKey = linkedMapOf<Key, Acc>()
        for (interval in economy.intervals) {
            if (interval.distanceMeters <= 0) continue
            val start: FuelUp = fulls.lastOrNull { it.time == interval.startTime } ?: continue
            val station = start.stationName?.trim()?.takeIf { it.isNotEmpty() }
            val key = byKey.keys.firstOrNull { it.grade == start.fuelGrade && it.station.equals(station, ignoreCase = true) }
                ?: Key(station, start.fuelGrade)
            val acc = byKey.getOrPut(key) { Acc() }
            acc.litres += interval.litres
            acc.meters += interval.distanceMeters
            // What this stretch's fuel would have cost at the price paid at the start.
            acc.paid += interval.litres * start.pricePerLitre
            acc.tanks++
        }
        return byKey.filter { it.value.meters / 1000 >= MIN_KM }.map { (key, acc) ->
            Row(
                station = key.station,
                grade = key.grade,
                litresPer100Km = acc.litres / (acc.meters / 100_000),
                costPer100Km = acc.paid / (acc.meters / 100_000),
                distanceKm = acc.meters / 1000,
                tanks = acc.tanks,
            )
        }.sortedBy { it.costPer100Km }
    }
}
