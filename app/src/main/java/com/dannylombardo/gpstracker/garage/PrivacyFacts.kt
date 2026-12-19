package com.dannylombardo.gpstracker.garage

/**
 * The plain-words facts behind the Privacy page: what Driven keeps, which phone permissions
 * it uses and why, and the rule for the "Delete everything" confirmation. Pure Kotlin so it
 * can be tested; [PrivacyData] counts and wipes the real data.
 */
object PrivacyFacts {
    /** The word to type before everything is deleted. */
    const val CONFIRM_WORD = "DELETE"

    /** Spaces and capitals don't matter; anything else does, so a stray tap can't wipe the app. */
    fun confirmMatches(typed: String): Boolean = typed.trim().equals(CONFIRM_WORD, ignoreCase = true)

    /** How many of each thing are stored right now. */
    data class Counts(
        val drives: Int = 0,
        val routePoints: Int = 0,
        val fillUps: Int = 0,
        val cars: Int = 0,
        val places: Int = 0,
        val maintenance: Int = 0,
        val racing: Int = 0,
    )

    /** One kind of stored data: what it is, how much there is, and what's in it. */
    data class Stored(val title: String, val amount: String, val detail: String)

    fun stored(counts: Counts): List<Stored> = listOf(
        Stored("Drives and routes", plural(counts.drives, "drive") + ", " + plural(counts.routePoints, "GPS point"), "When and where each drive went, its distance and speeds."),
        Stored("Fill-ups", plural(counts.fillUps, "fill-up"), "Litres, prices and the station's name and location."),
        Stored("Cars", plural(counts.cars, "car"), "Names, spec sheets and odometer readings you typed in."),
        Stored("Places", plural(counts.places, "saved place"), "Places you named, like Home and Work."),
        Stored("Maintenance", plural(counts.maintenance, "item"), "Jobs, costs and reminders."),
        Stored("Racing", plural(counts.racing, "run or session"), "Timed runs, tracks and laps."),
    )

    fun plural(count: Int, noun: String): String = if (count == 1) "1 $noun" else "$count ${noun}s"

    /** Which permissions the phone has given Driven. */
    data class Granted(
        val location: Boolean,
        val backgroundLocation: Boolean,
        val activityRecognition: Boolean,
        val notifications: Boolean,
        val bluetooth: Boolean,
        val batteryUnrestricted: Boolean,
        /** Calendar access, used only for business suggestions. */
        val calendar: Boolean = false,
        /** Crash alert is on, so the motion sensor is read during drives (it needs no permission). */
        val motionSensorInUse: Boolean = false,
    )

    data class PermissionUse(val name: String, val allowed: Boolean, val why: String)

    fun permissions(granted: Granted): List<PermissionUse> = listOf(
        PermissionUse("Location", granted.location, "Measures your drives. GPS is only on while a drive is recorded."),
        PermissionUse("Location all the time", granted.backgroundLocation, "Lets a drive start while the app is closed."),
        PermissionUse("Physical activity", granted.activityRecognition, "The motion sensors tell the app you're in a car, so GPS can stay off otherwise."),
        PermissionUse("Nearby devices (Bluetooth)", granted.bluetooth, "Starts a drive the moment your car connects. Only your car's name is read."),
        PermissionUse("Notifications", granted.notifications, "The drive in progress, \"Were you driving?\" and fill-up prompts."),
        PermissionUse("Unrestricted battery", granted.batteryUnrestricted, "Stops the phone from shutting drive detection down to save power."),
        PermissionUse("Calendar", granted.calendar, "Only if you turn on business suggestions: events around a drive are read on the phone, never stored."),
        PermissionUse("Motion sensor", granted.motionSensorInUse, "Only if you turn on crash alert: read during drives to notice a hard impact. Android asks no permission for it; nothing is stored."),
    )

    /** The few things that ever leave the phone, so the page can say exactly what and where to. */
    val leavesThePhone: List<String> = listOf(
        "The coordinates of a drive's stops go to OpenStreetMap's Overpass servers to spot gas stations (off in Settings → Fuel).",
        "Map tiles are loaded for the area a route covers, and place searches and planned routes for trips you add by hand go to OpenStreetMap services.",
        "Only if you turn on the speed-limit check: a thinned copy of each drive's route coordinates goes to the same Overpass servers.",
        "In Quebec, with gas prices on: the Régie de l'énergie's public price list is downloaded from the Régie, and with photo radar sites on, the public list of sites from the Quebec transport ministry. The same files for everyone: nothing about you is sent.",
        "Only if you turn on shared gas prices: the newest price reports are downloaded from Driven's database (Google Firestore, in Montréal), the same list for everyone. Only when you report a price yourself, the station, fuel grade, price and time are sent. No account, no sign-in, no device id, not your location or drives. As with any internet request, the server sees the phone's IP address; Driven doesn't keep it.",
        "Backups go only to the file or folder you choose.",
    )
}
