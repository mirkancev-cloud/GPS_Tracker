package com.dannylombardo.gpstracker.garage

import com.dannylombardo.gpstracker.data.Words
import com.dannylombardo.gpstracker.data.Driver
import com.dannylombardo.gpstracker.data.Trip
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * A named driver's week, for them to share if they want to: a new driver showing a parent
 * how the week went, say. It's made on request from drives already marked as theirs, shows
 * totals only (no places, no routes, no times of day) and goes nowhere unless the person
 * holding the phone taps Share. There is no live tracking and nothing is sent on its own.
 */
object DriverSummary {
    data class Week(
        val name: String,
        val weekStart: LocalDate,
        val drives: Int,
        val km: Double,
        val millis: Long,
        /** Average driving score over the scored drives, weighted by distance; null when none were scored. */
        val score: Int?,
        val hardBrakes: Int,
        val hardAccels: Int,
        val minutesOver120: Long,
    )

    /** The Monday-to-Sunday week starting [weekStart] for the named driver [driverId]. */
    fun week(
        driverId: Long,
        name: String,
        trips: List<Trip>,
        insights: Map<Long, DriveInsight>,
        weekStart: LocalDate,
        zone: ZoneId,
    ): Week {
        val from = weekStart.atStartOfDay(zone).toInstant().toEpochMilli()
        val until = weekStart.plusWeeks(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val mine = trips.filter {
            it.driverId == driverId && it.driver == Driver.SOMEONE_ELSE && it.deletedAt == null && it.endTime != null &&
                it.startTime in from until until
        }
        val scored = mine.mapNotNull { t -> insights[t.id]?.score?.let { t to it } }
        val scoredMeters = scored.sumOf { it.first.distanceMeters }
        return Week(
            name = name,
            weekStart = weekStart,
            drives = mine.size,
            km = mine.sumOf { it.distanceMeters } / 1000,
            millis = mine.sumOf { (it.endTime ?: it.startTime) - it.startTime },
            score = if (scoredMeters > 0) (scored.sumOf { it.second * it.first.distanceMeters } / scoredMeters).toInt() else null,
            hardBrakes = mine.sumOf { insights[it.id]?.hardBrakes ?: 0 },
            hardAccels = mine.sumOf { insights[it.id]?.hardAccels ?: 0 },
            minutesOver120 = mine.sumOf { insights[it.id]?.secondsOver120 ?: 0 } / 60,
        )
    }

    /** The lines of the summary, the same for the text and the picture. */
    fun lines(w: Week, locale: Locale = Locale.getDefault()): List<String> {
        val day = DateTimeFormatter.ofPattern("d MMM", locale)
        val header = Words.get("lg_driver_week_header", w.name, day.format(w.weekStart), day.format(w.weekStart.plusDays(6)))
        if (w.drives == 0) return listOf(header, Words.get("lg_driver_week_none"))
        val minutes = w.millis / 60_000
        val time = if (minutes < 60) "$minutes min" else "${minutes / 60} h ${minutes % 60} min"
        return listOfNotNull(
            header,
            Words.count("lg_driver_week_line", w.drives, String.format(locale, "%.0f", w.km), w.drives, time),
            w.score?.let { Words.get("lg_driver_week_score", it) },
            Words.get("lg_driver_week_events", w.hardBrakes, w.hardAccels),
            if (w.minutesOver120 > 0) Words.get("lg_driver_week_over", w.minutesOver120) else Words.get("lg_driver_week_never_over"),
        )
    }

    fun text(w: Week, locale: Locale = Locale.getDefault()): String =
        (lines(w, locale) + Words.get("lg_driver_week_shared", w.name)).joinToString("\n")
}
