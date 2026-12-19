package com.dannylombardo.gpstracker.data

/** Why a drive was made, for the tax logbook. Drives you haven't marked count as personal. */
enum class TripPurpose(private val key: String) {
    BUSINESS("lg_purpose_business"),
    PERSONAL("lg_purpose_personal"),
    ;

    /** In the phone's language. */
    val label: String get() = Words.get(key)

    /** Always English, for files other programs read. */
    val labelEnglish: String get() = Words.english(key)

    companion object {
        fun fromName(name: String?): TripPurpose? = entries.firstOrNull { it.name == name }
    }
}
