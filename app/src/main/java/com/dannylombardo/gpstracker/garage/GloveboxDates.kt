package com.dannylombardo.gpstracker.garage

import com.dannylombardo.gpstracker.data.Words
import com.dannylombardo.gpstracker.data.Glovebox
import java.time.Instant
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/**
 * The dates in the glovebox that matter: insurance renewal, registration and driver's
 * licence. Each gets a reminder 30 days ahead and again 7 days ahead, once each.
 */
object GloveboxDates {
    enum class Paper(private val key: String) {
        INSURANCE("lg_paper_insurance"),
        REGISTRATION("lg_paper_registration"),
        LICENCE("lg_paper_licence"),
        ;

        val label: String get() = Words.get(key)
    }

    data class Due(val paper: Paper, val date: Long, val daysLeft: Long)

    val REMIND_AT_DAYS = listOf(30L, 7L)

    fun due(box: Glovebox, now: Long, zone: ZoneId): List<Due> {
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        return listOfNotNull(
            box.insuranceRenewal?.let { Paper.INSURANCE to it },
            box.registrationExpiry?.let { Paper.REGISTRATION to it },
            box.licenceExpiry?.let { Paper.LICENCE to it },
        ).map { (paper, date) ->
            Due(paper, date, ChronoUnit.DAYS.between(today, Instant.ofEpochMilli(date).atZone(zone).toLocalDate()))
        }.sortedBy { it.daysLeft }
    }

    /** The mark that says a reminder went out: which paper, which date, which lead time. */
    fun mark(due: Due, leadDays: Long) = "${due.paper.name}:${due.date}:$leadDays"

    /**
     * Reminders to send now, with the mark to remember each by. A paper inside the 7-day
     * window only gets the 7-day one, and nothing is sent for a date already passed by more
     * than a week (it was renewed and the date just wasn't updated, or it's long known).
     */
    fun toRemind(box: Glovebox, now: Long, zone: ZoneId): List<Pair<Due, String>> {
        val sent = box.reminded?.split(',')?.toSet().orEmpty()
        return due(box, now, zone).mapNotNull { d ->
            if (d.daysLeft < -7) return@mapNotNull null
            val lead = REMIND_AT_DAYS.sorted().firstOrNull { d.daysLeft <= it } ?: return@mapNotNull null
            val mark = mark(d, lead)
            if (mark in sent) null else d to mark
        }
    }

    fun text(due: Due): String = when {
        due.daysLeft < 0 -> Words.get("lg_paper_overdue", due.paper.label, -due.daysLeft)
        due.daysLeft == 0L -> Words.get("lg_paper_today", due.paper.label)
        due.daysLeft == 1L -> Words.get("lg_paper_tomorrow", due.paper.label)
        else -> Words.get("lg_paper_in_days", due.paper.label, due.daysLeft)
    }
}
