package com.dannylombardo.gpstracker.ui

import android.text.format.DateFormat as AndroidDateFormat
import com.dannylombardo.gpstracker.data.Units
import java.text.DateFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Date
import java.util.Locale

// Distances, speeds, fuel economy and money all go through [Units], so the units and currency
// picked in Settings apply on every screen. The "km" in these names is historical: they show
// miles when miles are picked.

/** "km" or "mi". */
internal fun distanceUnit(): String = Units.distanceUnit()

/** "km/h" or "mph". */
internal fun speedUnit(): String = Units.speedUnit()

/** "L/100km" or "mpg". */
internal fun consumptionUnit(): String = Units.consumptionUnit()

internal fun kmNumber(meters: Double): String = String.format(Locale.getDefault(), "%.1f", Units.distance(meters))

internal fun formatKm(meters: Double) = "${kmNumber(meters)} ${distanceUnit()}"

internal fun formatDate(millis: Long): String =
    DateFormat.getDateInstance(DateFormat.FULL).format(Date(millis))

internal fun formatTime(millis: Long): String =
    DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(millis))

/** With seconds, for reading a moment off the speed chart or the map slider. */
internal fun formatTimeWithSeconds(millis: Long): String =
    DateFormat.getTimeInstance(DateFormat.MEDIUM).format(Date(millis))

internal fun formatShortDate(date: LocalDate): String =
    date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))

/** "Wednesday, September 30", without the year. */
internal fun formatDayAndDate(millis: Long): String {
    val pattern = AndroidDateFormat.getBestDateTimePattern(Locale.getDefault(), "EEEEMMMMd")
    return DateTimeFormatter.ofPattern(pattern).format(Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()))
}

/** "Today", "Yesterday", or the weekday and date, for headings in the drive list. */
internal fun formatDayHeading(date: LocalDate): String {
    val today = LocalDate.now()
    return when (date) {
        today -> "Today"
        today.minusDays(1) -> "Yesterday"
        else -> formatDayAndDate(date.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli())
    }
}

internal fun localDateOf(millis: Long): LocalDate =
    Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalDate()

internal fun speedNumber(metersPerSecond: Double?): String =
    if (metersPerSecond == null) "–" else String.format(Locale.getDefault(), "%.0f", Units.speed(metersPerSecond))

internal fun formatSpeed(metersPerSecond: Double?): String =
    if (metersPerSecond == null) "–" else "${speedNumber(metersPerSecond)} ${speedUnit()}"

internal fun formatDuration(millis: Long, zero: String? = null): String {
    if (millis <= 0 && zero != null) return zero
    val minutes = (millis / 60_000).coerceAtLeast(1)
    return if (minutes < 60) "$minutes min" else "${minutes / 60} h ${minutes % 60} min"
}

internal fun formatMoney(amount: Double): String = Units.money(amount, Locale.getDefault())

/** Per litre, or per US gallon when US units are picked. */
internal fun formatPricePerLitre(price: Double): String =
    Units.money(Units.pricePerVolume(price), Locale.getDefault(), maxDecimals = 3) + "/" + Units.volumeUnit()

internal fun formatLitres(litres: Double): String =
    String.format(Locale.getDefault(), "%.1f %s", Units.volume(litres), Units.volumeUnit())

/** L/100km, or miles per gallon. */
internal fun consumptionNumber(litresPer100Km: Double): String =
    String.format(Locale.getDefault(), "%.1f", Units.consumption(litresPer100Km))

internal fun formatConsumption(litresPer100Km: Double): String = "${consumptionNumber(litresPer100Km)} ${consumptionUnit()}"

internal fun formatCostPerKm(cost: Double): String =
    Units.money(Units.costPerDistance(cost), Locale.getDefault(), maxDecimals = 3) + "/" + distanceUnit()

/** How long between two fill-ups: "5 h" under a day, else whole days like "6 days". */
internal fun formatGap(millis: Double): String {
    val hours = millis / 3_600_000
    if (hours < 24) return "${hours.toInt().coerceAtLeast(1)} h"
    val days = Math.round(hours / 24)
    return if (days == 1L) "1 day" else "$days days"
}
