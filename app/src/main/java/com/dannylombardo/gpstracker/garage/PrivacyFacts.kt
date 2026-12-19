package com.dannylombardo.gpstracker.garage

import com.dannylombardo.gpstracker.data.Words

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
        Stored(Words.get("lg_privacy_drives"), Words.count("lg_n_drives", counts.drives, counts.drives) + ", " + Words.count("lg_privacy_n_points", counts.routePoints, counts.routePoints), Words.get("lg_privacy_drives_detail")),
        Stored(Words.get("lg_privacy_fill_ups"), Words.count("lg_privacy_n_fill_ups", counts.fillUps, counts.fillUps), Words.get("lg_privacy_fill_ups_detail")),
        Stored(Words.get("lg_privacy_cars"), Words.count("lg_privacy_n_cars", counts.cars, counts.cars), Words.get("lg_privacy_cars_detail")),
        Stored(Words.get("lg_privacy_places"), Words.count("lg_privacy_n_places", counts.places, counts.places), Words.get("lg_privacy_places_detail")),
        Stored(Words.get("lg_privacy_maintenance"), Words.count("lg_privacy_n_items", counts.maintenance, counts.maintenance), Words.get("lg_privacy_maintenance_detail")),
        Stored(Words.get("lg_privacy_racing"), Words.count("lg_privacy_n_racing", counts.racing, counts.racing), Words.get("lg_privacy_racing_detail")),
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
        PermissionUse(Words.get("lg_perm_location"), granted.location, Words.get("lg_perm_location_why")),
        PermissionUse(Words.get("lg_perm_background"), granted.backgroundLocation, Words.get("lg_perm_background_why")),
        PermissionUse(Words.get("lg_perm_activity"), granted.activityRecognition, Words.get("lg_perm_activity_why")),
        PermissionUse(Words.get("lg_perm_bluetooth"), granted.bluetooth, Words.get("lg_perm_bluetooth_why")),
        PermissionUse(Words.get("lg_perm_notifications"), granted.notifications, Words.get("lg_perm_notifications_why")),
        PermissionUse(Words.get("lg_perm_battery"), granted.batteryUnrestricted, Words.get("lg_perm_battery_why")),
        PermissionUse(Words.get("lg_perm_calendar"), granted.calendar, Words.get("lg_perm_calendar_why")),
        PermissionUse(Words.get("lg_perm_motion"), granted.motionSensorInUse, Words.get("lg_perm_motion_why")),
    )

    /** The few things that ever leave the phone, so the page can say exactly what and where to. */
    val leavesThePhone: List<String> get() = listOf(
        Words.get("lg_leaves_stops"),
        Words.get("lg_leaves_maps"),
        Words.get("lg_leaves_speed_limits"),
        Words.get("lg_leaves_quebec"),
        Words.get("lg_leaves_shared"),
        Words.get("lg_leaves_backups"),
    )
}
