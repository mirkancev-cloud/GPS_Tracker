package com.dannylombardo.gpstracker.data

/** Which fuel went in at the pump. Stored on a fill-up by [name]. */
enum class FuelGrade(val label: String, val short: String) {
    REGULAR("Regular", "Regular"),
    MID_GRADE("Mid-grade", "Mid"),
    PREMIUM("Premium", "Premium"),
    DIESEL("Diesel", "Diesel"),
    ;

    companion object {
        fun fromName(name: String?): FuelGrade? = entries.firstOrNull { it.name == name }

        /** A new fill-up starts with the grade the car got last time, since most people stick to one. */
        fun lastFor(carId: Long?, fuelUps: List<FuelUp>): FuelGrade? =
            fuelUps.filter { it.carId == carId && it.deletedAt == null && it.fuelGrade != null }
                .maxByOrNull { it.time }?.fuelGrade
    }
}
