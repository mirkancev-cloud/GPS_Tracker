package com.dannylombardo.gpstracker.data

/**
 * Why a recorded trip wasn't you driving: the phone can't tell a bus or a friend's car
 * from your own. Any of these is saved as [Driver.NOT_MY_CAR], so the trip stays listed but
 * counts towards nothing: not your totals, score, records, fuel economy or the logbook.
 * The reason itself is only a label, kept beside the trip (see NotDrivingStore), which is
 * why it needs no change to the database.
 */
enum class NotDrivingReason(private val key: String) {
    PASSENGER("lg_not_driving_passenger"),
    BUS("lg_not_driving_bus"),
    TRAIN("lg_not_driving_train"),
    RIDESHARE("lg_not_driving_rideshare"),
    ;

    val label: String get() = Words.get(key)

    companion object {
        fun fromName(name: String?): NotDrivingReason? = entries.firstOrNull { it.name == name }

        private const val KEY_PREFIX = "trip_"

        /** The key a trip's reason is saved under. */
        fun key(tripId: Long) = "$KEY_PREFIX$tripId"

        /** Reads saved reasons back, by trip id, skipping anything that isn't one of ours. */
        fun decode(saved: Map<String, *>): Map<Long, NotDrivingReason> =
            saved.mapNotNull { (key, value) ->
                val id = key.removePrefix(KEY_PREFIX).takeIf { key.startsWith(KEY_PREFIX) }?.toLongOrNull()
                val reason = fromName(value as? String)
                if (id != null && reason != null) id to reason else null
            }.toMap()

        /**
         * The reason to show for [trip]: only while it's still marked as not driven by you.
         * Answering "Me" later hides the old reason without having to erase it.
         */
        fun shownFor(trip: Trip, reasons: Map<Long, NotDrivingReason>): NotDrivingReason? =
            reasons[trip.id].takeIf { trip.notMyCar }
    }
}
