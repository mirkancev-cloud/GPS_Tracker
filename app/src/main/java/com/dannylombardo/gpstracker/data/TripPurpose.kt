package com.dannylombardo.gpstracker.data

/** Why a drive was made, for the tax logbook. Drives you haven't marked count as personal. */
enum class TripPurpose(val label: String) {
    BUSINESS("Business"),
    PERSONAL("Personal"),
    ;

    companion object {
        fun fromName(name: String?): TripPurpose? = entries.firstOrNull { it.name == name }
    }
}
