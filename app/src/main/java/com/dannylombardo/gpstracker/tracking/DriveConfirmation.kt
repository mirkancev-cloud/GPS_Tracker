package com.dannylombardo.gpstracker.tracking

import kotlin.math.max

/**
 * Checks a possible drive with GPS before anything is saved.
 *
 * Phone motion sensors sometimes think we're in a car when we aren't (a brisk walk,
 * a bumpy bike, the phone bouncing in a bag), and a car's Bluetooth can connect while
 * it's still parked. So a drive only becomes real once GPS shows car-like movement:
 * - two fixes in a row at [confirmSpeed] or more (about 20 km/h), or
 * - [minDisplacementMeters] away from where we started, at [minAverageSpeed] or more on
 *   average (covers slow traffic and phones that don't report speed).
 *
 * Every fix is kept, so once a drive is confirmed its route still starts where
 * the car actually set off, not where confirmation happened.
 *
 * Those two rules alone also pass a bike ride (20 to 25 km/h) and a jog with a couple of
 * GPS speed spikes. So when only the motion sensors raised the alarm ([strict]), the
 * movement must also look like a car, in one of these ways:
 * - two fixes in a row at [carSpeed] or more (36 km/h, faster than people cycle for long),
 * - three in a row at [briskSpeed] or more (29 km/h),
 * - pulling away the way an engine does ([carAcceleration], which legs don't manage) while the
 *   typical speed so far is above a walk, or
 * - [longDisplacementMeters] covered at a car-like average, so a slow crawl in a traffic jam
 *   is still recorded, just a little later.
 * If the sensors say "on a bicycle" or "on foot" ([nonVehicleHint]), only clearly car-only
 * speed ([hintedSpeed], 45 km/h) counts. A car's own Bluetooth connecting needs none of
 * this: it is a car, so the two basic rules stand.
 */
class DriveConfirmation(
    private val confirmSpeed: Float = 5.5f,
    private val minDisplacementMeters: Double = 300.0,
    private val minAverageSpeed: Double = 4.0,
    private val maxAccuracyMeters: Float = 50f,
    private val maxSpeedMetersPerSecond: Float = 70f,
    private val stillRadiusMeters: Double = 40.0,
    private val movingSpeed: Float = 2f,
    private val maxLeadInMillis: Long = 30_000,
    private val strict: Boolean = false,
    private val carSpeed: Float = 10f,
    private val briskSpeed: Float = 8f,
    private val hintedSpeed: Float = 12.5f,
    private val carAcceleration: Double = 1.2,
    private val longDisplacementMeters: Double = 1_500.0,
    private val nonVehicleHint: () -> Boolean = { false },
) {
    private val fixes = mutableListOf<Fix>()
    private var fastInARow = 0
    private var carFastInARow = 0
    private var briskInARow = 0
    private var hintedFastInARow = 0
    private var pulledAwayLikeACar = false
    private var vetoedByHint = false
    private val speeds = mutableListOf<Float>()

    var isConfirmed: Boolean = false
        private set

    /** Adds a fix and returns true once the drive is confirmed. */
    fun add(fix: Fix): Boolean {
        if (fix.accuracyMeters != null && fix.accuracyMeters > maxAccuracyMeters) return isConfirmed
        val previous = fixes.lastOrNull()
        if (previous != null && fix.timeMillis <= previous.timeMillis) return isConfirmed
        fixes += fix
        if (isConfirmed) return true

        val speed = fix.speedMetersPerSecond ?: previous?.let { impliedSpeed(it, fix) }?.toFloat()
        fastInARow = if (speed != null && speed >= confirmSpeed && speed <= maxSpeedMetersPerSecond) {
            fastInARow + 1
        } else {
            0
        }
        fun streak(count: Int, threshold: Float) =
            if (speed != null && speed >= threshold && speed <= maxSpeedMetersPerSecond) count + 1 else 0
        carFastInARow = streak(carFastInARow, carSpeed)
        briskInARow = streak(briskInARow, briskSpeed)
        hintedFastInARow = streak(hintedFastInARow, hintedSpeed)
        if (speed != null && speed <= maxSpeedMetersPerSecond) speeds += speed
        notePullAway(previous, fix)

        val start = fixes[startIndex()]
        val seconds = (fix.timeMillis - start.timeMillis) / 1000.0
        val away = TripDistanceTracker.distanceBetween(start, fix)
        val carLikeAverage = seconds > 0 && away / seconds >= minAverageSpeed && away / seconds <= maxSpeedMetersPerSecond
        val basic = fastInARow >= 2 || (away >= minDisplacementMeters && carLikeAverage)

        isConfirmed = when {
            !strict -> basic
            nonVehicleHint() -> {
                if (basic) vetoedByHint = true
                hintedFastInARow >= 2
            }
            else -> carFastInARow >= 2 || briskInARow >= 3 ||
                (basic && pulledAwayLikeACar && typicalSpeed() >= WALKING_PACE) ||
                (away >= longDisplacementMeters && carLikeAverage)
        }
        return isConfirmed
    }

    /**
     * The fix where the car set off: the last one still at the first fix's spot before
     * it started moving. Waiting in a parked car (engine warming, Bluetooth connected)
     * doesn't count as part of the drive.
     */
    private fun startIndex(): Int {
        if (fixes.isEmpty()) return 0
        val first = fixes.first()
        val firstMoving = fixes.indexOfFirst { fix ->
            TripDistanceTracker.distanceBetween(first, fix) >= stillRadiusMeters ||
                (fix.speedMetersPerSecond ?: 0f) >= movingSpeed
        }
        return when {
            firstMoving <= 0 -> 0
            else -> firstMoving - 1
        }
    }

    /** When the drive began, given when the possible drive was first noticed. */
    fun startTimeMillis(noticedAtMillis: Long): Long = routeFixes().firstOrNull()?.timeMillis ?: noticedAtMillis

    /**
     * The fixes that belong to the drive, from where the car set off. GPS goes quiet
     * while parked, so a long gap before the first moving fix is trimmed to
     * [maxLeadInMillis] rather than counted as driving time.
     */
    fun routeFixes(): List<Fix> {
        if (fixes.isEmpty()) return emptyList()
        val start = startIndex()
        val route = fixes.subList(start, fixes.size).toMutableList()
        val next = route.getOrNull(1)
        if (start > 0 && next != null && next.timeMillis - route[0].timeMillis > maxLeadInMillis) {
            route[0] = route[0].copy(timeMillis = max(route[0].timeMillis, next.timeMillis - maxLeadInMillis))
        }
        return route
    }

    /** A speed gain only an engine gives, measured between fixes a few seconds apart so one noisy reading can't fake it. */
    private fun notePullAway(previous: Fix?, fix: Fix) {
        val before = previous?.speedMetersPerSecond ?: return
        val after = fix.speedMetersPerSecond ?: return
        val seconds = (fix.timeMillis - previous.timeMillis) / 1000.0
        if (seconds < 2 || seconds > 10 || after > maxSpeedMetersPerSecond) return
        if ((after - before) / seconds >= carAcceleration && after >= MIN_SPEED_AFTER_PULL_AWAY) pulledAwayLikeACar = true
    }

    /** The middle speed seen so far while moving: around 1.5 m/s on foot, 3 when running. */
    private fun typicalSpeed(): Float {
        val moving = speeds.filter { it >= 0.5f }.sorted()
        return if (moving.isEmpty()) 0f else moving[moving.size / 2]
    }

    /** Why this possible drive hasn't been confirmed, in plain words, for the "missed drive" page. */
    fun whyNotConfirmed(): NotConfirmed = when {
        fixes.isEmpty() -> NotConfirmed.NO_GPS
        vetoedByHint -> NotConfirmed.LOOKED_LIKE_CYCLING_OR_WALKING
        speeds.none { it >= 2f } && TripDistanceTracker.distanceBetween(fixes.first(), fixes.last()) < stillRadiusMeters -> NotConfirmed.NEVER_MOVED
        typicalSpeed() < WALKING_PACE -> NotConfirmed.WALKING_PACE
        else -> NotConfirmed.NOT_CAR_LIKE
    }

    enum class NotConfirmed { NO_GPS, NEVER_MOVED, WALKING_PACE, LOOKED_LIKE_CYCLING_OR_WALKING, NOT_CAR_LIKE }

    private fun impliedSpeed(a: Fix, b: Fix): Double? {
        val seconds = (b.timeMillis - a.timeMillis) / 1000.0
        if (seconds <= 0 || seconds > 30) return null
        return TripDistanceTracker.distanceBetween(a, b) / seconds
    }

    private companion object {
        /** Faster than anyone walks; a jog sits just under it. */
        const val WALKING_PACE = 3f
        const val MIN_SPEED_AFTER_PULL_AWAY = 4f
    }
}
