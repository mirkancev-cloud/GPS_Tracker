package com.dannylombardo.gpstracker.data

/**
 * The first-week checklist on the Drives tab: the handful of things that make the app work
 * well (and keep working in the background), each a tap away. It goes away by itself once
 * everything's done, or when dismissed.
 */
object SetupChecklist {
    enum class Item(private val key: String) {
        CAR("lg_setup_car"),
        BATTERY("lg_setup_battery"),
        BLUETOOTH("lg_setup_bluetooth"),
        FILL_UP("lg_setup_fill_up"),
        SORT_DRIVE("lg_setup_sort"),
        ;

        val title: String get() = Words.get(key)

        val detail: String get() = Words.get(key + "_detail")
    }

    /** What the app knows right now. */
    data class State(
        val carNamed: Boolean,
        val batteryExempt: Boolean,
        val bluetoothPicked: Boolean,
        val hasFillUp: Boolean,
        val hasSortedDrive: Boolean,
    )

    fun done(state: State): Set<Item> = buildSet {
        if (state.carNamed) add(Item.CAR)
        if (state.batteryExempt) add(Item.BATTERY)
        if (state.bluetoothPicked) add(Item.BLUETOOTH)
        if (state.hasFillUp) add(Item.FILL_UP)
        if (state.hasSortedDrive) add(Item.SORT_DRIVE)
    }

    /** Shown until every item is done or it's been dismissed. */
    fun shouldShow(state: State, dismissed: Boolean): Boolean = !dismissed && done(state).size < Item.entries.size

    /** "2 of 5 done". */
    fun progressLabel(state: State): String = Words.get("lg_setup_progress", done(state).size, Item.entries.size)

    /** A car counts as named once it isn't just the starter car with its starter name. */
    fun carNamed(carNames: List<String>, defaultName: String): Boolean =
        carNames.size > 1 || carNames.any { it != defaultName }
}

/** The one-time notification when the very first automatically recorded drive is saved. */
object FirstDriveMoment {
    /** True when the drive just saved is the only recorded (not hand-typed) one. */
    fun isFirst(finishedTrips: List<Trip>, tripId: Long): Boolean {
        val recorded = finishedTrips.filter { !it.isManual }
        return recorded.size == 1 && recorded.single().id == tripId
    }

    fun text(distanceMeters: Double, durationMillis: Long): String {
        val minutes = (durationMillis / 60_000).coerceAtLeast(1)
        val time = if (minutes < 60) "$minutes min" else "${minutes / 60} h ${minutes % 60} min"
        return "${Units.distanceText(distanceMeters)} in $time, logged without you touching the phone. Tap to see the route."
    }
}
