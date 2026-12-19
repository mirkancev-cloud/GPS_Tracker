package com.dannylombardo.gpstracker.racing

import com.dannylombardo.gpstracker.txtOr
import com.dannylombardo.gpstracker.R
import org.json.JSONObject
import kotlin.math.hypot

/**
 * Tracks that come with the app (assets/tracks/quebec.json), so lap timing can start at a
 * known circuit without setting a line first. When a Laps session opens, the nearest
 * track within [PICK_RADIUS_M] is picked: one of your own saved tracks first, otherwise
 * a bundled one, which is then saved like any other track.
 *
 * The bundled lines are approximate and marked unverified. They use a wide gate and no
 * set direction (the first crossing decides it), and Set line at the track replaces them.
 */
object TrackLibrary {
    /** A circuit is a couple of kilometres across, so the paddock is always inside this. */
    const val PICK_RADIUS_M = 3_000.0

    const val ASSET = "tracks/quebec.json"

    data class Entry(
        val id: String,
        val name: String,
        val start: Gate,
        val splits: List<Gate>,
        /** False until someone has checked the line at the track. */
        val verified: Boolean,
    ) {
        fun toTrack(now: Long) = RaceTrack(
            name = name,
            lat = start.lat,
            lon = start.lon,
            bearing = start.bearing,
            halfWidth = start.halfWidth,
            splits = RacingCodec.gates(splits),
            createdAt = now,
        )
    }

    sealed interface Pick {
        data class Saved(val track: RaceTrack, val meters: Double) : Pick
        data class Bundled(val entry: Entry, val meters: Double) : Pick
    }

    fun parse(json: String): List<Entry> {
        val tracks = JSONObject(json).getJSONArray("tracks")
        return (0 until tracks.length()).map { i ->
            val t = tracks.getJSONObject(i)
            val width = t.optDouble("halfWidth", 25.0)
            val splits = t.optJSONArray("splits")
            Entry(
                id = t.getString("id"),
                name = t.getString("name"),
                start = Gate(t.getDouble("lat"), t.getDouble("lon"), if (t.isNull("bearing")) null else t.getDouble("bearing"), width),
                splits = (0 until (splits?.length() ?: 0)).map { j ->
                    val s = splits!!.getJSONObject(j)
                    Gate(s.getDouble("lat"), s.getDouble("lon"), if (s.isNull("bearing")) null else s.getDouble("bearing"), s.optDouble("halfWidth", width))
                },
                verified = t.optBoolean("verified", false),
            )
        }
    }

    fun load(context: android.content.Context): List<Entry> =
        runCatching { parse(context.assets.open(ASSET).bufferedReader().use { it.readText() }) }.getOrDefault(emptyList())

    fun metersBetween(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val f = LocalFrame(lat1, lon1)
        return hypot(f.x(lon2), f.y(lat2))
    }

    /**
     * The track to use at [lat], [lon]: your nearest saved track within [maxMeters], else
     * the nearest bundled one within it, else null (set a line by hand, as before).
     */
    fun pick(lat: Double, lon: Double, saved: List<RaceTrack>, bundled: List<Entry>, maxMeters: Double = PICK_RADIUS_M): Pick? {
        saved.map { it to metersBetween(lat, lon, it.lat, it.lon) }.filter { it.second <= maxMeters }.minByOrNull { it.second }
            ?.let { return Pick.Saved(it.first, it.second) }
        return bundled.map { it to metersBetween(lat, lon, it.start.lat, it.start.lon) }.filter { it.second <= maxMeters }.minByOrNull { it.second }
            ?.let { Pick.Bundled(it.first, it.second) }
    }
}

/** What goes on the shareable card for one run, already worded for the reader. */
object RunCardContent {
    data class Content(
        /** The headline figure, like "0-100 km/h". */
        val figure: String,
        val time: String,
        /** Up to four more figures from the same run. */
        val others: List<Pair<String, String>>,
        val car: String?,
        val date: String,
        /** Label and value pairs for the conditions strip: slope, rollout, GPS accuracy and rate. */
        val conditions: List<Pair<String, String>>,
        val signal: String,
    )

    /** The figure people quote first, in order of preference; else the run's first figure. */
    private val headline = listOf("0-100kmh", "0-60mph", "1/4mi")

    /** The one figure a run is known by: what the card and the run video lead with. Null for a run with no figures. */
    fun headline(run: RaceRun, metrics: List<Metric>): Metric? =
        (if (run.mode == "drag") headline.firstNotNullOfOrNull { id -> metrics.firstOrNull { it.id == id } } else metrics.firstOrNull { it.id == run.mode })
            ?: metrics.firstOrNull()

    /** Numbers follow [locale]: the app's language unless a caller says otherwise ("5.83 s" in English, "5,83 s" in French). */
    fun of(run: RaceRun, metrics: List<Metric>, carName: String?, date: String, signal: String, locale: java.util.Locale = java.util.Locale.getDefault()): Content? {
        // French puts a space before the percent sign.
        val percent = if (locale.language == "fr") "%+.1f\u00A0%%" else "%+.1f%%"
        val main = headline(run, metrics) ?: return null
        fun seconds(m: Metric) = String.format(locale, "%.2f s", m.seconds)
        fun label(id: String) = CustomRuns.def(id)?.label ?: id
        return Content(
            figure = label(main.id),
            time = seconds(main),
            others = metrics.filter { it.id != main.id }.take(4).map { label(it.id) to seconds(it) },
            car = carName?.takeIf { it.isNotBlank() },
            date = date,
            conditions = listOf(
                txtOr("Slope", R.string.race_card_slope) to (run.gradePercent?.let { String.format(locale, percent, it) } ?: txtOr("not measured", R.string.race_card_not_measured)),
                txtOr("Rollout", R.string.race_rollout_word) to if (run.rollout) txtOr("1 ft", R.string.race_one_ft) else txtOr("off", R.string.race_card_off),
                txtOr("GPS accuracy", R.string.race_card_gps_accuracy) to (run.accuracy?.let { String.format(locale, "±%.1f m", it) } ?: "–"),
                txtOr("Speed accuracy", R.string.race_speed_accuracy) to (run.speedAccuracy?.let { String.format(locale, "±%.1f km/h", it * 3.6) } ?: "–"),
                txtOr("Update rate", R.string.race_card_update_rate) to String.format(locale, "%.0f Hz", run.gpsHz),
                txtOr("Satellites", R.string.race_satellites) to (run.satellites?.toString() ?: "–"),
            ),
            signal = signal,
        )
    }
}
