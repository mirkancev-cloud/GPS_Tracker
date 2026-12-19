package com.dannylombardo.gpstracker.ui

import android.text.format.DateFormat as AndroidDateFormat
import com.dannylombardo.gpstracker.AppText
import com.dannylombardo.gpstracker.R
import com.dannylombardo.gpstracker.data.Units
import com.dannylombardo.gpstracker.txtOr
import java.text.DateFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Date
import java.util.Locale

// Numbers, dates and money follow the app's language (the default locale): French shows a
// decimal comma and the dollar sign after the amount. Files written for other programs (CSV,
// GPX, backups) don't use these; they keep the neutral format.
//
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
        today -> txtOr("Today", R.string.app_today)
        today.minusDays(1) -> txtOr("Yesterday", R.string.app_yesterday)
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
    return if (minutes < 60) txtOr("%1\$d min", R.string.app_minutes, minutes) else txtOr("%1\$d h %2\$d min", R.string.app_hours_minutes, minutes / 60, minutes % 60)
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
    if (hours < 24) return txtOr("%1\$d h", R.string.app_hours, hours.toInt().coerceAtLeast(1))
    val days = Math.round(hours / 24)
    // Without Android (plain unit tests) the English wording is built here.
    val resources = AppText.resources ?: return if (days == 1L) "1 day" else "$days days"
    return resources.getQuantityString(R.plurals.app_days, days.toInt(), days.toInt())
}
