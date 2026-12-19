package com.dannylombardo.gpstracker.garage

import com.dannylombardo.gpstracker.data.Words
import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import com.dannylombardo.gpstracker.data.Car
import com.dannylombardo.gpstracker.data.FuelEconomy
import com.dannylombardo.gpstracker.data.OdometerReading
import com.dannylombardo.gpstracker.data.Trip
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * A history report to hand a buyer: the car, how its odometer has climbed, the maintenance
 * done and its real fuel economy. It is built only from totals and dates. Where the car
 * went (places, routes, single drives, who drove, costs paid) is deliberately left out, and
 * the report says it's the owner's own record, not a certified history.
 */
object ResaleReport {
    data class Section(val heading: String, val lines: List<String>)

    data class Report(val title: String, val sections: List<Section>, val footer: String)

    fun build(
        car: Car,
        spec: CarSpec?,
        readings: List<OdometerReading>,
        logs: List<MaintenanceLog>,
        trips: List<Trip>,
        economy: FuelEconomy.Summary?,
        currentOdometerKm: Double?,
        now: Long,
        zone: ZoneId,
    ): Report {
        val day = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.getDefault())
        fun date(ms: Long) = day.format(Instant.ofEpochMilli(ms).atZone(zone))
        fun km(v: Double) = String.format(Locale.getDefault(), "%,.0f km", v)

        val carLines = listOfNotNull(
            spec?.title,
            spec?.trim?.takeIf { it.isNotBlank() }?.let { Words.get("lg_resale_trim", it) },
            spec?.engine?.takeIf { it.isNotBlank() }?.let { Words.get("lg_resale_engine", it) },
            spec?.drivetrain?.takeIf { it.isNotBlank() }?.let { Words.get("lg_resale_drivetrain", it) },
            currentOdometerKm?.let { Words.get("lg_resale_odometer_on", date(now), km(it)) },
        ).ifEmpty { listOf(car.name) }

        // Every dated odometer figure the owner entered: readings, and the ones noted on maintenance.
        val odometer = (
            readings.filter { it.carId == car.id }.map { it.time to it.km } +
                logs.filter { it.carId == car.id }.mapNotNull { l -> l.odometerKm?.let { l.time to it } }
            ).sortedBy { it.first }.distinctBy { date(it.first) to it.second }
            .map { (time, value) -> "${date(time)}: ${km(value)}" }

        val jobs = logs.filter { it.carId == car.id }.sortedBy { it.time }.map { l ->
            listOfNotNull(date(l.time), l.name, l.odometerKm?.let { Words.get("lg_resale_at", km(it)) }).joinToString(", ")
        }

        val drives = trips.filter { it.carId == car.id && it.countsForCar && it.deletedAt == null && it.endTime != null }
        val use = buildList {
            if (drives.isNotEmpty()) {
                add(Words.get("lg_resale_recorded", km(drives.sumOf { it.distanceMeters } / 1000), drives.size, date(drives.minOf { it.startTime })))
            }
            economy?.averageLitresPer100Km?.let { avg ->
                val tanks = economy.intervals.count { it.litresPer100Km != null }
                add(Words.get("lg_resale_economy", String.format(Locale.getDefault(), "%.1f", avg), tanks))
            }
            economy?.bestLitresPer100Km?.let { best ->
                economy.worstLitresPer100Km?.let { worst ->
                    add(Words.get("lg_resale_best_worst", String.format(Locale.getDefault(), "%.1f", best), String.format(Locale.getDefault(), "%.1f", worst)))
                }
            }
        }

        return Report(
            title = Words.get("lg_resale_title", spec?.title ?: car.name),
            sections = listOf(
                Section(Words.get("lg_resale_the_car"), carLines),
                Section(Words.get("lg_resale_odometer_history"), odometer.ifEmpty { listOf(Words.get("lg_resale_no_odometer")) }),
                Section(Words.get("lg_resale_maintenance"), jobs.ifEmpty { listOf(Words.get("lg_resale_no_maintenance")) }),
                Section(Words.get("lg_resale_use"), use.ifEmpty { listOf(Words.get("lg_resale_no_use")) }),
            ),
            footer = Words.get("lg_resale_footer", date(now)),
        )
    }

    /** Writes the report as a simple A4 PDF, flowing onto more pages as needed. */
    suspend fun write(context: Context, uri: Uri, report: Report) = withContext(Dispatchers.IO) {
        val w = 595
        val h = 842
        val m = 44f
        val title = Paint().apply { textSize = 20f; typeface = Typeface.DEFAULT_BOLD; color = Color.BLACK; isAntiAlias = true }
        val heading = Paint().apply { textSize = 13f; typeface = Typeface.DEFAULT_BOLD; color = Color.BLACK; isAntiAlias = true }
        val body = Paint().apply { textSize = 10f; color = Color.rgb(30, 30, 30); isAntiAlias = true }
        val muted = Paint().apply { textSize = 8.5f; color = Color.rgb(110, 110, 115); isAntiAlias = true }
        val doc = PdfDocument()
        var number = 0
        var page = doc.startPage(PdfDocument.PageInfo.Builder(w, h, ++number).create())
        var y = m + 20f

        fun room(needed: Float) {
            if (y + needed > h - m) {
                doc.finishPage(page)
                page = doc.startPage(PdfDocument.PageInfo.Builder(w, h, ++number).create())
                y = m + 10f
            }
        }

        /** Breaks [text] into lines that fit the page width. */
        fun wrapped(text: String, paint: Paint): List<String> {
            val lines = mutableListOf<String>()
            var line = ""
            for (word in text.split(' ')) {
                val next = if (line.isEmpty()) word else "$line $word"
                if (paint.measureText(next) > w - 2 * m && line.isNotEmpty()) {
                    lines += line
                    line = word
                } else {
                    line = next
                }
            }
            return lines + line
        }

        fun draw(text: String, paint: Paint, gap: Float) {
            for (line in wrapped(text, paint)) {
                room(gap)
                page.canvas.drawText(line, m, y, paint)
                y += gap
            }
        }

        draw(report.title, title, 28f)
        for (section in report.sections) {
            y += 10f
            room(40f)
            draw(section.heading, heading, 20f)
            section.lines.forEach { draw(it, body, 15f) }
        }
        y += 14f
        draw(report.footer, muted, 12f)
        doc.finishPage(page)
        val out = context.contentResolver.openOutputStream(uri, "wt") ?: error(Words.get("lg_cant_open_file"))
        out.use { doc.writeTo(it) }
        doc.close()
    }
}
