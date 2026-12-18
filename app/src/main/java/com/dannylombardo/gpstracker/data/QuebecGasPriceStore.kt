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
import java.io.ByteArrayInputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.GZIPInputStream

/**
 * Downloads and keeps the Régie's price file ([QuebecGasPrices]). The rules it keeps to:
 *
 * - The phone asks the Régie directly, and only when a fuel screen calls [refreshIfDue].
 * - At most once an hour, sending the saved ETag so an unchanged file isn't sent again.
 * - It says honestly who's asking: "Driven/<version> (Android)".
 * - If the Régie answers 401 or 403, it stops for good (until the app is updated): no
 *   retries, no other route.
 *
 * The last good file is kept in the app's private storage, so prices show offline too
 * (with their age), and nothing about you is sent: the request is the same for everyone.
 */
object QuebecGasPriceStore {
    private const val TAG = "QuebecGasPrices"
    private const val FILE = "quebec_gas_prices"
    private const val KEY_ON = "on"
    private const val KEY_ETAG = "etag"
    private const val KEY_LAST_ATTEMPT = "last_attempt"
    private const val KEY_BLOCKED_VERSION = "blocked_version"
    private const val MAX_BYTES = 20 * 1024 * 1024

    private val lock = Mutex()
    private val _feed = MutableStateFlow<QuebecGasPrices.Feed?>(null)

    /** The last file read, or null before one has been (or with prices off). */
    val feed: StateFlow<QuebecGasPrices.Feed?> = _feed.asStateFlow()

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    private fun cache(context: Context) = File(File(context.applicationContext.filesDir, FILE).apply { mkdirs() }, "stations.json")

    private fun version(context: Context): String =
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: "0"

    /** The Settings switch. On by default. */
    fun isOn(context: Context) = prefs(context).getBoolean(KEY_ON, true)

    /** Prices are shown only with the kill switch on and the Settings switch on. */
    fun isActive(context: Context) = QuebecGasPrices.ENABLED && isOn(context)

    fun setOn(context: Context, on: Boolean) {
        prefs(context).edit { putBoolean(KEY_ON, on) }
        if (!on) _feed.value = null
    }

    /** The Régie refused us (401/403) on this version of the app, so we no longer ask. */
    fun isBlocked(context: Context) = prefs(context).getString(KEY_BLOCKED_VERSION, null) == version(context)

    /**
     * Called when a fuel screen opens: shows the saved file straight away, then asks the
     * Régie for a newer one if an hour has passed since the last try.
     */
    suspend fun refreshIfDue(context: Context, now: Long = System.currentTimeMillis()) = withContext(Dispatchers.IO) {
        if (!isActive(context)) return@withContext
        lock.withLock {
            val file = cache(context)
            if (_feed.value == null && file.exists()) {
                _feed.value = runCatching { QuebecGasPrices.parse(file.readText()) }.getOrNull()
            }
            val prefs = prefs(context)
            if (isBlocked(context) || !QuebecGasPrices.shouldFetch(prefs.getLong(KEY_LAST_ATTEMPT, 0), now)) return@withLock
            // Counted whether or not it works, so a failing connection can't turn into a stream of requests.
            prefs.edit { putLong(KEY_LAST_ATTEMPT, now) }
            // The ETag only means something while we still have the file it describes.
            fetch(context, prefs.getString(KEY_ETAG, null).takeIf { file.exists() })
        }
    }

    private fun fetch(context: Context, etag: String?) {
        var connection: HttpURLConnection? = null
        try {
            connection = (URL(QuebecGasPrices.URL).openConnection() as HttpURLConnection).apply {
                connectTimeout = 10_000
                readTimeout = 20_000
                setRequestProperty("User-Agent", "Driven/${version(context)} (Android)")
                etag?.let { setRequestProperty("If-None-Match", it) }
            }
            when (val code = connection.responseCode) {
                HttpURLConnection.HTTP_NOT_MODIFIED -> Unit
                HttpURLConnection.HTTP_UNAUTHORIZED, HttpURLConnection.HTTP_FORBIDDEN -> {
                    // They don't want us asking. Stop, and don't look for another way in.
                    Log.w(TAG, "Régie answered $code; not asking again on this version")
                    prefs(context).edit { putString(KEY_BLOCKED_VERSION, version(context)) }
                }
                HttpURLConnection.HTTP_OK -> {
                    val bytes = connection.inputStream.use { it.readNBytesCompat(MAX_BYTES) }
                    // Android usually unzips for us; the file is also gzip on disk at their end.
                    val text = if (bytes.size > 2 && bytes[0] == 0x1f.toByte() && bytes[1] == 0x8b.toByte()) {
                        GZIPInputStream(ByteArrayInputStream(bytes)).use { it.readNBytesCompat(MAX_BYTES) }.toString(Charsets.UTF_8)
                    } else {
                        bytes.toString(Charsets.UTF_8)
                    }
                    val parsed = QuebecGasPrices.parse(text)
                    // A page that isn't the file (an error page, a captcha) is ignored, keeping what we had.
                    if (parsed != null && parsed.stations.isNotEmpty()) {
                        cache(context).writeText(text)
                        prefs(context).edit { putString(KEY_ETAG, connection.getHeaderField("ETag")) }
                        _feed.value = parsed
                    }
                }
                else -> Log.w(TAG, "Régie answered $code")
            }
        } catch (e: Exception) {
            Log.w(TAG, "Couldn't get gas prices", e)
        } finally {
            connection?.disconnect()
        }
    }

    private fun java.io.InputStream.readNBytesCompat(max: Int): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(16 * 1024)
        while (out.size() < max) {
            val n = read(buffer)
            if (n < 0) break
            out.write(buffer, 0, n)
        }
        return out.toByteArray()
    }
}
