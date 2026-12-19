package com.dannylombardo.gpstracker.data

/** Which fuel went in at the pump. Stored on a fill-up by [name]. */
enum class FuelGrade(private val key: String, private val shortKey: String) {
    REGULAR("lg_grade_regular", "lg_grade_regular"),
    MID_GRADE("lg_grade_mid", "lg_grade_mid_short"),
    PREMIUM("lg_grade_premium", "lg_grade_premium"),
    DIESEL("lg_grade_diesel", "lg_grade_diesel"),
    ;

    /** In the phone's language. */
    val label: String get() = Words.get(key)

    /** Always English, for files other programs read. */
    val labelEnglish: String get() = Words.english(key)

    /** A shorter name where space is tight. */
    val short: String get() = Words.get(shortKey)

    companion object {
        fun fromName(name: String?): FuelGrade? = entries.firstOrNull { it.name == name }

        /** A new fill-up starts with the grade the car got last time, since most people stick to one. */
        fun lastFor(carId: Long?, fuelUps: List<FuelUp>): FuelGrade? =
            fuelUps.filter { it.carId == carId && it.deletedAt == null && it.fuelGrade != null }
                .maxByOrNull { it.time }?.fuelGrade
    }
}
