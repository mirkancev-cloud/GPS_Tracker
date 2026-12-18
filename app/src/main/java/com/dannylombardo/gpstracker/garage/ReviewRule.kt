package com.dannylombardo.gpstracker.garage

/**
 * When it's fair to ask for a Play Store rating. Only ever after something went well (the
 * callers decide that), and never too early or too often. Pure Kotlin so it can be tested;
 * [ReviewPrompt] shows Google's rating card.
 */
object ReviewRule {
    private const val DAY_MS = 24 * 60 * 60_000L

    /** Not in the first days: the user hasn't seen enough to have an opinion. */
    const val MIN_DAYS_INSTALLED = 3

    /** Not before the app has proved itself with this many logged drives. */
    const val MIN_DRIVES = 10

    /** At most one ask in this many days. */
    const val DAYS_BETWEEN_ASKS = 90

    fun mayAsk(now: Long, installedAt: Long, lastAskedAt: Long?, drives: Int): Boolean {
        if (now - installedAt < MIN_DAYS_INSTALLED * DAY_MS) return false
        if (drives < MIN_DRIVES) return false
        if (lastAskedAt != null && now - lastAskedAt < DAYS_BETWEEN_ASKS * DAY_MS) return false
        return true
    }

    /**
     * Whether a personal record was just beaten: there was an earlier best, and the new one
     * is higher. The very first value is only remembered, since a first drive "setting a record" is no
     * achievement.
     */
    fun isNewRecord(previousBest: Double?, best: Double?): Boolean =
        previousBest != null && best != null && best > previousBest
}
