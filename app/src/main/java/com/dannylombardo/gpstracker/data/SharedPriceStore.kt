package com.dannylombardo.gpstracker.data

import android.content.Context
import android.content.pm.PackageManager
import android.util.Log
import androidx.core.content.edit
import com.dannylombardo.gpstracker.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.security.SecureRandom

/**
 * Reads and sends drivers' price reports ([SharedPrices]) over Firestore's plain web
 * interface. There's no Firebase or Google SDK in the app for this: no analytics, no
 * crash reporting, no advertising id, no sign-in. Each request carries the app's own name
 * and signing fingerprint (the same for every copy of the app, so they identify Driven,
 * not you) and, like any internet request, comes from the phone's IP address.
 *
 * Off until turned on in Settings, and missing entirely from a build made without the
 * project's config file (a clone of the public repo): then [isConfigured] is false and no
 * screen shows it.
 */
object SharedPriceStore {
    private const val TAG = "SharedPrices"
    private const val FILE = "shared_prices"
    private const val KEY_ON = "on"
    private const val KEY_TERMS = "terms_accepted"
    private const val KEY_LAST_FETCH = "last_fetch"
    private const val KEY_LAST_REPORT = "last_report"
    private const val KEY_REPORTS = "reports"
    private const val MAX_BYTES = 2 * 1024 * 1024

    enum class Sent { OK, TOO_SOON, REFUSED, FAILED }

    private val lock = Mutex()
    private val _reports = MutableStateFlow<List<SharedPrices.Report>?>(null)

    /** The reports last read, or null before any have been. */
    val reports: StateFlow<List<SharedPrices.Report>?> = _reports.asStateFlow()

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    private fun project(context: Context) = context.getString(R.string.shared_prices_project)

    private fun key(context: Context) = context.getString(R.string.shared_prices_key)

    /** Whether this build was made with the Firebase project's config. */
    fun isConfigured(context: Context) = SharedPrices.ENABLED && project(context).isNotBlank() && key(context).isNotBlank()

    /** The Settings switch. Off by default. */
    fun isOn(context: Context) = isConfigured(context) && prefs(context).getBoolean(KEY_ON, false)

    fun setOn(context: Context, on: Boolean) {
        prefs(context).edit { putBoolean(KEY_ON, on) }
        if (!on) _reports.value = null
    }

    /** The short terms have been read and agreed to on this phone. */
    fun termsAccepted(context: Context) = prefs(context).getBoolean(KEY_TERMS, false)

    fun acceptTerms(context: Context) = prefs(context).edit { putBoolean(KEY_TERMS, true) }

    /** Called when the Fuel tab opens: shows what's saved, then asks for the newest reports if an hour has passed. */
    suspend fun refreshIfDue(context: Context, now: Long = System.currentTimeMillis()) = withContext(Dispatchers.IO) {
        if (!isOn(context)) return@withContext
        lock.withLock {
            val prefs = prefs(context)
            if (_reports.value == null) _reports.value = SharedPrices.decode(prefs.getString(KEY_REPORTS, null))
            if (!SharedPrices.shouldFetch(prefs.getLong(KEY_LAST_FETCH, 0), now)) return@withLock
            // Counted whether or not it works, so a failing connection can't become a stream of requests.
            prefs.edit { putLong(KEY_LAST_FETCH, now) }
            val answer = post(context, SharedPrices.queryUrl(project(context), key(context)), SharedPrices.queryBody())
            val read = answer.second?.let(SharedPrices::parseQuery)
            if (answer.first == HttpURLConnection.HTTP_OK && read != null) {
                val current = read.filter { SharedPrices.isCurrent(it, now) }
                prefs.edit { putString(KEY_REPORTS, SharedPrices.encode(current)) }
                _reports.value = current
            } else {
                Log.w(TAG, "Couldn't read shared prices (${answer.first})")
            }
        }
    }

    /** Sends one report. The caller has already checked it with [SharedPrices.problem]. */
    suspend fun report(context: Context, stationId: String, grade: FuelGrade, price: Int, now: Long = System.currentTimeMillis()): Sent = withContext(Dispatchers.IO) {
        if (!isOn(context) || !termsAccepted(context)) return@withContext Sent.FAILED
        if (SharedPrices.problem(grade, price, null) != null) return@withContext Sent.REFUSED
        val prefs = prefs(context)
        if (!SharedPrices.canReport(prefs.getLong(KEY_LAST_REPORT, 0), now)) return@withContext Sent.TOO_SOON
        val body = SharedPrices.commitBody(project(context), SharedPrices.documentId(SecureRandom()), stationId, grade, price, now)
        val (code, _) = post(context, SharedPrices.commitUrl(project(context), key(context)), body)
        when (code) {
            HttpURLConnection.HTTP_OK -> {
                prefs.edit { putLong(KEY_LAST_REPORT, now) }
                // Show it straight away rather than after the next hourly read.
                val mine = SharedPrices.Report(stationId, grade, price, now)
                val all = listOf(mine) + _reports.value.orEmpty()
                prefs.edit { putString(KEY_REPORTS, SharedPrices.encode(all)) }
                _reports.value = all
                Sent.OK
            }
            HttpURLConnection.HTTP_BAD_REQUEST, HttpURLConnection.HTTP_FORBIDDEN -> Sent.REFUSED
            else -> Sent.FAILED
        }
    }

    /** One JSON request; returns the status (0 when it never got there) and the answer's text. */
    private fun post(context: Context, url: String, body: String): Pair<Int, String?> {
        var connection: HttpURLConnection? = null
        return try {
            connection = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 10_000
                readTimeout = 15_000
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("User-Agent", "Driven (Android)")
                // Lets the project's key be limited to this app. The same for every copy of the app.
                setRequestProperty("X-Android-Package", context.packageName)
                signingFingerprint(context)?.let { setRequestProperty("X-Android-Cert", it) }
            }
            connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.use { input ->
                val out = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(16 * 1024)
                while (out.size() < MAX_BYTES) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    out.write(buffer, 0, n)
                }
                out.toString("UTF-8")
            }
            code to text
        } catch (e: Exception) {
            // The address holds the key, so only the kind of failure is logged.
            Log.w(TAG, "Shared prices request failed: ${e.javaClass.simpleName}")
            0 to null
        } finally {
            connection?.disconnect()
        }
    }

    /** The SHA-1 of the certificate the app is signed with, as Google's key restrictions expect it. */
    private fun signingFingerprint(context: Context): String? = runCatching {
        val info = context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
        val signature = info.signingInfo?.apkContentsSigners?.firstOrNull() ?: return null
        MessageDigest.getInstance("SHA-1").digest(signature.toByteArray()).joinToString("") { "%02X".format(it) }
    }.getOrNull()
}
