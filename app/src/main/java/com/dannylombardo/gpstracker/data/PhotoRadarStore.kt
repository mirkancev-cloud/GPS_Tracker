package com.dannylombardo.gpstracker.data

import android.content.Context
import android.util.Log
import androidx.core.content.edit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate

/**
 * Downloads and keeps the photo radar list ([PhotoRadar]), under the same rules as the gas
 * prices: the phone asks the ministry's server itself, only from a screen (a drive's page
 * or Settings), at most once a week, as "Driven/<version> (Android)", and a 401 or 403
 * stops it for good on this version of the app. Off until turned on in Settings. The last
 * good list is kept in the app's private storage; the heads-up during a drive only ever
 * reads that copy.
 */
object PhotoRadarStore {
    private const val TAG = "PhotoRadar"
    private const val FILE = "photo_radar"
    private const val KEY_ON = "on"
    private const val KEY_ALERTS = "alerts"
    private const val KEY_LAST_ATTEMPT = "last_attempt"
    private const val KEY_BLOCKED_VERSION = "blocked_version"
    private const val MAX_BYTES = 5 * 1024 * 1024

    private val lock = Mutex()
    private val _sites = MutableStateFlow<List<PhotoRadar.Site>?>(null)

    /** The list last read, or null before it has been (or with the feature off). */
    val sites: StateFlow<List<PhotoRadar.Site>?> = _sites.asStateFlow()

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    private fun cache(context: Context) = File(File(context.applicationContext.filesDir, FILE).apply { mkdirs() }, "sites.json")

    private fun version(context: Context): String =
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: "0"

    /** The Settings switch. Off by default. */
    fun isOn(context: Context) = PhotoRadar.ENABLED && prefs(context).getBoolean(KEY_ON, false)

    fun setOn(context: Context, on: Boolean) {
        prefs(context).edit { putBoolean(KEY_ON, on) }
        if (!on) _sites.value = null
    }

    /** The heads-up while driving: its own switch, and only with the feature on. */
    fun alertsOn(context: Context) = isOn(context) && prefs(context).getBoolean(KEY_ALERTS, false)

    fun setAlertsOn(context: Context, on: Boolean) = prefs(context).edit { putBoolean(KEY_ALERTS, on) }

    fun isBlocked(context: Context) = prefs(context).getString(KEY_BLOCKED_VERSION, null) == version(context)

    /** The saved list, read from disk if need be. Never touches the network. */
    suspend fun cached(context: Context): List<PhotoRadar.Site> = withContext(Dispatchers.IO) {
        if (!isOn(context)) return@withContext emptyList()
        _sites.value ?: lock.withLock {
            _sites.value ?: cache(context).takeIf { it.exists() }
                ?.let { runCatching { PhotoRadar.parse(it.readText(), LocalDate.now().toString()) }.getOrNull() }
                ?.also { _sites.value = it }
        } ?: emptyList()
    }

    /** Called from a screen: shows the saved list, then asks for a newer one if a week has passed. */
    suspend fun refreshIfDue(context: Context, now: Long = System.currentTimeMillis()) = withContext(Dispatchers.IO) {
        if (!isOn(context)) return@withContext
        cached(context)
        lock.withLock {
            val prefs = prefs(context)
            val haveFile = cache(context).exists()
            // With nothing saved yet the weekly wait doesn't apply; a refusal still does.
            if (isBlocked(context) || (haveFile && !PhotoRadar.shouldFetch(prefs.getLong(KEY_LAST_ATTEMPT, 0), now))) return@withLock
            if (!haveFile && now - prefs.getLong(KEY_LAST_ATTEMPT, 0) in 0 until 60 * 60_000L) return@withLock
            prefs.edit { putLong(KEY_LAST_ATTEMPT, now) }
            fetch(context)
        }
    }

    private fun fetch(context: Context) {
        var connection: HttpURLConnection? = null
        try {
            connection = (URL(PhotoRadar.URL).openConnection() as HttpURLConnection).apply {
                connectTimeout = 10_000
                readTimeout = 20_000
                setRequestProperty("User-Agent", "Driven/${version(context)} (Android)")
            }
            when (val code = connection.responseCode) {
                HttpURLConnection.HTTP_UNAUTHORIZED, HttpURLConnection.HTTP_FORBIDDEN -> {
                    // Refused: stop asking, and don't look for another way in.
                    Log.w(TAG, "Server answered $code; not asking again on this version")
                    prefs(context).edit { putString(KEY_BLOCKED_VERSION, version(context)) }
                }
                HttpURLConnection.HTTP_OK -> {
                    val out = java.io.ByteArrayOutputStream()
                    connection.inputStream.use { input ->
                        val buffer = ByteArray(16 * 1024)
                        while (out.size() < MAX_BYTES) {
                            val n = input.read(buffer)
                            if (n < 0) break
                            out.write(buffer, 0, n)
                        }
                    }
                    val text = out.toString("UTF-8")
                    val parsed = PhotoRadar.parse(text, LocalDate.now().toString())
                    // An error page or an empty answer keeps the list we had.
                    if (!parsed.isNullOrEmpty()) {
                        cache(context).writeText(text)
                        _sites.value = parsed
                    }
                }
                else -> Log.w(TAG, "Server answered $code")
            }
        } catch (e: Exception) {
            Log.w(TAG, "Couldn't get the photo radar list", e)
        } finally {
            connection?.disconnect()
        }
    }
}
