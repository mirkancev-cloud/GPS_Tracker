package com.dannylombardo.gpstracker.data

import java.text.Normalizer
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * What the All drives search is narrowed to: words to look for, a car, a range of days and
 * a purpose. Every part is optional, and a drive has to match all the parts that are set.
 *
 * The words are looked for in the drive's place names ("Home → Work", or the places a
 * hand-typed trip went between), its business note and its car's name. Each word has to
 * appear somewhere, in any order, so "costco laval" finds "Home → Costco Laval". Case and
 * accents don't matter, so "montreal" finds "Montréal".
 */
data class DriveFilter(
    val query: String = "",
    val carId: Long? = null,
    /** First day included, or null for no lower limit. */
    val from: LocalDate? = null,
    /** Last day included, or null for no upper limit. */
    val to: LocalDate? = null,
    val purpose: PurposeFilter = PurposeFilter.ANY,
) {
    /** Business, personal, or not sorted yet. */
    enum class PurposeFilter(private val key: String) {
        ANY("lg_filter_any_purpose"),
        BUSINESS("lg_purpose_business"),
        PERSONAL("lg_purpose_personal"),

        /** Your own drives you haven't marked yet. Someone else's drives are left out: they can't be marked. */
        UNSORTED("lg_filter_unsorted"),
        ;

        val label: String get() = Words.get(key)
    }

    /** True when anything narrows the list; false shows every drive as usual. */
    val isActive: Boolean
        get() = words.isNotEmpty() || carId != null || from != null || to != null || purpose != PurposeFilter.ANY

    private val words: List<String> get() = normalise(query).split(' ').filter { it.isNotBlank() }

    /**
     * Whether [trip] matches. [label] is where the app worked out the drive went
     * ("Home → Work"), if it knows; [carName] is the name of the drive's car.
     */
    fun matches(trip: Trip, label: String?, carName: String?, zone: ZoneId): Boolean {
        if (carId != null && trip.carId != carId) return false
        if (from != null || to != null) {
            val day = Instant.ofEpochMilli(trip.startTime).atZone(zone).toLocalDate()
            if (from != null && day < from) return false
            if (to != null && day > to) return false
        }
        val purposeMatches = when (purpose) {
            PurposeFilter.ANY -> true
            PurposeFilter.BUSINESS -> trip.tripPurpose == TripPurpose.BUSINESS
            PurposeFilter.PERSONAL -> trip.tripPurpose == TripPurpose.PERSONAL
            PurposeFilter.UNSORTED -> trip.tripPurpose == null && trip.countsAsMine
        }
        if (!purposeMatches) return false
        val wanted = words
        if (wanted.isEmpty()) return true
        val haystack = normalise(
            listOfNotNull(label, trip.fromPlace, trip.toPlace, trip.purposeNote, carName).joinToString(" "),
        ) + otherLanguage(label)
        return wanted.all { it in haystack }
    }

    /** The drives that match, in the order given. [labels] and [carNames] are by trip id and car id. */
    fun apply(trips: List<Trip>, labels: Map<Long, String>, carNames: Map<Long, String>, zone: ZoneId): List<Trip> =
        if (!isActive) trips else trips.filter { matches(it, labels[it.id], it.carId?.let(carNames::get), zone) }

    /** Ready-made date ranges for the filter chips. Weeks start on Monday, like the rest of the app. */
    enum class DateRange(private val key: String) {
        THIS_WEEK("lg_range_this_week"),
        THIS_MONTH("lg_range_this_month"),
        LAST_30_DAYS("lg_range_last_30"),
        THIS_YEAR("lg_range_this_year"),
        ;

        val label: String get() = Words.get(key)

        /** The first and last day of the range, as seen on [today]. */
        fun days(today: LocalDate): Pair<LocalDate, LocalDate> = when (this) {
            THIS_WEEK -> WeeklySummary.weekStartOf(today) to today
            THIS_MONTH -> today.withDayOfMonth(1) to today
            LAST_30_DAYS -> today.minusDays(29) to today
            THIS_YEAR -> today.withDayOfYear(1) to today
        }

        companion object {
            /** Which ready-made range [from]..[to] is, if it's one of them on [today]. */
            fun of(from: LocalDate?, to: LocalDate?, today: LocalDate): DateRange? =
                entries.firstOrNull { it.days(today) == (from to to) }
        }
    }

    companion object {
        val NONE = DriveFilter()

        /**
         * The words the app itself puts in a drive's label ("To Work", "Vers Travail"), English beside
         * French. Labels follow the app's language, so without this "work" would stop finding drives
         * once the app is in French, and "travail" would find nothing in English.
         * DriveFilterTest checks these against the string files.
         */
        internal val LABEL_WORDS = listOf(
            "home" to "maison",
            "work" to "travail",
            "spot" to "lieu",
            "to" to "vers",
            "from" to "de",
            "around" to "autour de",
        )

        /** [label]'s own words in the other language, ready to add to what a search looks through. */
        internal fun otherLanguage(label: String?): String {
            if (label == null) return ""
            val text = " " + normalise(label) + " "
            return LABEL_WORDS.flatMap { (english, french) ->
                listOfNotNull(french.takeIf { " $english " in text }, english.takeIf { " $french " in text })
            }.joinToString("") { " $it" }
        }

        /** Lower case, accents dropped and runs of spaces or punctuation turned into one space. */
        internal fun normalise(text: String): String =
            Normalizer.normalize(text, Normalizer.Form.NFD)
                .replace(Regex("\\p{M}+"), "")
                .lowercase()
                .replace(Regex("[^\\p{L}\\p{N}]+"), " ")
                .trim()
    }
}
