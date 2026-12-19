package com.dannylombardo.gpstracker.obd

/**
 * What a trouble code means, in a few plain words. The app ships a short table of the
 * common generic powertrain codes (P0xxx) in each language; for anything else it can only
 * say what kind of code it is. Car makers define their own codes (P1xxx and others), and
 * those mean different things on different cars, so they are called manufacturer-specific
 * rather than guessed at. Pure Kotlin so it can be tested.
 */
object DtcMeanings {
    /** What can be said about a code that isn't in the table. */
    enum class Kind {
        /** In the table: [Meaning.text] is set. */
        LISTED,
        FUEL_AND_AIR,
        IGNITION,
        EMISSIONS,
        SPEED_AND_IDLE,
        COMPUTER,
        TRANSMISSION,
        /** A generic powertrain code outside the ranges above. */
        GENERIC_OTHER,
        MANUFACTURER,
        BODY,
        CHASSIS,
        NETWORK,
        UNKNOWN,
    }

    data class Meaning(val kind: Kind, val text: String? = null)

    /** Reads the table: one "CODE<tab>meaning" per line. Broken lines are skipped. */
    fun parseTable(text: String): Map<String, String> =
        text.lineSequence().mapNotNull { line ->
            val parts = line.split('\t', limit = 2)
            val code = parts.getOrNull(0)?.trim()?.uppercase() ?: return@mapNotNull null
            val meaning = parts.getOrNull(1)?.trim() ?: return@mapNotNull null
            if (isCode(code) && meaning.isNotEmpty()) code to meaning else null
        }.toMap()

    fun isCode(code: String): Boolean = Regex("^[PCBU][0-3][0-9A-F]{3}$").matches(code)

    fun meaning(code: String, table: Map<String, String>): Meaning {
        val c = code.trim().uppercase()
        if (!isCode(c)) return Meaning(Kind.UNKNOWN)
        table[c]?.let { return Meaning(Kind.LISTED, it) }
        return Meaning(
            when (c[0]) {
                'B' -> Kind.BODY
                'C' -> Kind.CHASSIS
                'U' -> Kind.NETWORK
                else -> when {
                    // P1xxx and P30xx to P33xx belong to the car maker.
                    c[1] == '1' || (c[1] == '3' && c[2] in "0123") -> Kind.MANUFACTURER
                    c[1] == '0' -> when (c[2]) {
                        '0', '1', '2' -> Kind.FUEL_AND_AIR
                        '3' -> Kind.IGNITION
                        '4' -> Kind.EMISSIONS
                        '5' -> Kind.SPEED_AND_IDLE
                        '6' -> Kind.COMPUTER
                        '7', '8', '9' -> Kind.TRANSMISSION
                        else -> Kind.GENERIC_OTHER
                    }
                    else -> Kind.GENERIC_OTHER
                }
            },
        )
    }
}
