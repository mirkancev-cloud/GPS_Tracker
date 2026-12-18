package com.dannylombardo.gpstracker.garage

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Looks a car up in Transport Canada's public Vehicle Recalls Database by make, model and
 * year. This is an unofficial convenience: the app is not Transport Canada, the database
 * lists recalls for a model year and can't know whether one applies to your own car or has
 * been repaired, so the screen always names the source and says to confirm with a dealer.
 *
 * Off unless turned on. The phone asks the database itself, at most once a day per car,
 * says honestly who is asking, sends only the make, model and year, and stops asking
 * altogether if the server refuses it.
 */
object Recalls {
    const val SOURCE = "Transport Canada, Vehicle Recalls Database"
    const val SEARCH_PAGE = "https://wwwapps.tc.gc.ca/Saf-Sec-Sur/7/VRDB-BDRV/search-recherche/menu.aspx?lang=eng"
    const val CHECK_EVERY_MILLIS = 24 * 60 * 60 * 1000L

    data class Recall(val number: String, val date: String?)

    /** The database's address for one model year, or null when the car's make, model or year isn't filled in. */
    fun url(make: String?, model: String?, year: Int?): String? {
        val mk = make?.trim().orEmpty()
        val md = model?.trim().orEmpty()
        if (mk.isEmpty() || md.isEmpty() || year == null || year !in 1950..2100) return null
        fun enc(s: String) = URLEncoder.encode(s, "UTF-8").replace("+", "%20")
        return "https://data.tc.gc.ca/v1.3/api/eng/vehicle-recall-database/recall/make-name/${enc(mk)}" +
            "/model-name/${enc(md)}/year-range/$year-$year?format=json"
    }

    /**
     * Reads the database's answer: {"ResultSet":[[{"Name":"Recall number","Value":{"Literal":"2020236"}}, ...], ...]}.
     * One recall can be listed for several model names, so numbers are de-duplicated; newest first.
     * Anything unexpected reads as no recalls rather than crashing.
     */
    fun parse(json: String): List<Recall> = runCatching {
        val rows = JSONObject(json).optJSONArray("ResultSet") ?: JSONArray()
        (0 until rows.length()).mapNotNull { i ->
            val cells = rows.optJSONArray(i) ?: return@mapNotNull null
            val byName = (0 until cells.length()).mapNotNull { c ->
                val cell = cells.optJSONObject(c) ?: return@mapNotNull null
                cell.optString("Name") to cell.optJSONObject("Value")?.optString("Literal").orEmpty()
            }.toMap()
            val number = byName["Recall number"]?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            Recall(number, byName["Recall date"]?.substringBefore(' ')?.let(::isoDate))
        }.distinctBy { it.number }.sortedByDescending { it.number }
    }.getOrDefault(emptyList())

    /** "5/28/2020" as the database writes it to "2020-05-28"; left alone if it isn't that. */
    private fun isoDate(usDate: String): String {
        val p = usDate.split('/')
        if (p.size != 3) return usDate
        return "${p[2]}-${p[0].padStart(2, '0')}-${p[1].padStart(2, '0')}"
    }

    /** Whether to ask the database now: only when on, not refused before, and not asked in the last day. */
    fun shouldCheck(enabled: Boolean, blocked: Boolean, lastCheck: Long, now: Long): Boolean =
        enabled && !blocked && now - lastCheck >= CHECK_EVERY_MILLIS

    /** Recalls not seen on an earlier check, for the "new recall" notice. */
    fun newOnes(found: List<Recall>, seen: Set<String>): List<Recall> = found.filter { it.number !in seen }

    /** A refusal (forbidden, too many requests) means stop asking; other errors are just "try tomorrow". */
    fun isBlock(httpStatus: Int): Boolean = httpStatus == 401 || httpStatus == 403 || httpStatus == 429

    // ---- The phone side: settings, cache and the request itself ----

    private fun prefs(context: Context) = context.getSharedPreferences("recalls", Context.MODE_PRIVATE)

    fun isEnabled(context: Context) = prefs(context).getBoolean("enabled", false)

    /** Turning it on again also clears an earlier refusal, since that's you asking for another try. */
    fun setEnabled(context: Context, on: Boolean) = prefs(context).edit {
        putBoolean("enabled", on)
        if (on) putBoolean("blocked", false)
    }

    fun isBlocked(context: Context) = prefs(context).getBoolean("blocked", false)

    fun lastCheck(context: Context, carId: Long) = prefs(context).getLong("last_$carId", 0)

    /** What the last check found for this car, kept so the screen works offline. */
    fun cached(context: Context, carId: Long): List<Recall> =
        prefs(context).getString("found_$carId", null)?.split(';')?.filter { it.isNotBlank() }?.map {
            Recall(it.substringBefore('|'), it.substringAfter('|', "").ifEmpty { null })
        }.orEmpty()

    sealed interface Outcome {
        /** [fresh] are the ones not seen before. */
        data class Found(val all: List<Recall>, val fresh: List<Recall>) : Outcome
        data object Skipped : Outcome
        data object Blocked : Outcome
        data object Failed : Outcome
        data object NeedsCarDetails : Outcome
    }

    /** Asks the database about one car if it's due (or [force]d by a tap), and remembers the answer. */
    suspend fun check(context: Context, carId: Long, spec: CarSpec?, force: Boolean = false): Outcome = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val p = prefs(context)
        if (!isEnabled(context) || isBlocked(context)) return@withContext Outcome.Skipped
        // A tap can ask again sooner than a day, but never more than once a minute.
        val wait = if (force) 60_000L else CHECK_EVERY_MILLIS
        if (now - lastCheck(context, carId) < wait) return@withContext Outcome.Skipped
        val address = url(spec?.make, spec?.model, spec?.year) ?: return@withContext Outcome.NeedsCarDetails
        p.edit { putLong("last_$carId", now) }
        val version = runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: "?"
        runCatching {
            val connection = (URL(address).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 15_000
                setRequestProperty("User-Agent", "Driven/$version (Android drive log app; recall lookup at most once a day per car)")
                setRequestProperty("Accept", "application/json")
            }
            try {
                val status = connection.responseCode
                when {
                    isBlock(status) -> {
                        p.edit { putBoolean("blocked", true) }
                        Outcome.Blocked
                    }
                    status != 200 -> Outcome.Failed
                    else -> {
                        val found = parse(connection.inputStream.bufferedReader().use { it.readText() })
                        // The very first check isn't "news": those recalls may be years old.
                        val firstTime = !p.contains("seen_$carId")
                        val seen = p.getString("seen_$carId", null)?.split(',')?.toSet().orEmpty()
                        p.edit {
                            putString("found_$carId", found.joinToString(";") { "${it.number}|${it.date.orEmpty()}" })
                            putString("seen_$carId", (seen + found.map { it.number }).joinToString(","))
                        }
                        Outcome.Found(found, if (firstTime) emptyList() else newOnes(found, seen))
                    }
                }
            } finally {
                connection.disconnect()
            }
        }.getOrDefault(Outcome.Failed)
    }
}
