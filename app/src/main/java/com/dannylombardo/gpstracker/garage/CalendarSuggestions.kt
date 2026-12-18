package com.dannylombardo.gpstracker.garage

/**
 * Suggests a business reason for a drive from the phone's calendar: a drive that overlaps
 * an event, or arrives just before one starts or leaves just after one ends, was probably
 * for that event. Only a suggestion: nothing is marked until the user accepts it, and only
 * the accepted title is kept (as the drive's reason). Pure Kotlin so it can be tested;
 * [CalendarReader] reads the events on the phone.
 */
object CalendarSuggestions {
    /** Driving to a meeting ends before it starts, and driving home starts after it ends: allow this gap. */
    const val NEAR_MS = 45 * 60_000L

    /** Titles longer than this are cut for the reason field. */
    const val MAX_TITLE = 80

    data class Event(val title: String, val startMillis: Long, val endMillis: Long, val allDay: Boolean = false)

    /** The event this drive was most likely for, or null. All-day and untitled events never count. */
    fun suggest(driveStart: Long, driveEnd: Long, events: List<Event>): Event? =
        events
            .filter { !it.allDay && it.title.isNotBlank() && it.endMillis > it.startMillis }
            .map { it to gap(driveStart, driveEnd, it) }
            .filter { it.second <= NEAR_MS }
            // An event the drive overlaps (gap 0) beats one nearby; then the one starting soonest after the drive began.
            .minWithOrNull(compareBy({ it.second }, { kotlin.math.abs(it.first.startMillis - driveEnd) }))
            ?.first

    /** Zero when the drive and the event overlap, otherwise the time between them. */
    internal fun gap(driveStart: Long, driveEnd: Long, event: Event): Long = when {
        event.startMillis >= driveEnd -> event.startMillis - driveEnd
        event.endMillis <= driveStart -> driveStart - event.endMillis
        else -> 0L
    }

    /** The event's title tidied into a reason: one line, trimmed, not too long. */
    fun reason(event: Event): String = event.title.replace(Regex("\\s+"), " ").trim().take(MAX_TITLE).trim()
}
