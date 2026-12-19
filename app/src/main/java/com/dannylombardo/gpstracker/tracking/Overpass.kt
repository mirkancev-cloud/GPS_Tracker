package com.dannylombardo.gpstracker.tracking

import android.util.Log
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * The one place that talks to OpenStreetMap's public Overpass API (no account or key).
 * The main server is often busy, so a second public server with the same data is tried
 * before giving up. Used for gas stations and for posted speed limits.
 */
object Overpass {
    private const val TAG = "Overpass"

    /** The main Overpass server first, then a public mirror with the same data. */
    val endpoints = listOf(
        "https://overpass-api.de/api/interpreter",
        "https://overpass.kumi.systems/api/interpreter",
    )

    /**
     * Overpass servers sometimes answer "200 OK" with an HTML page saying the database is
     * unavailable (seen from the mirror). Read as data that would look like "nothing found",
     * so it is treated as a failed lookup and the next server, or a later retry, gets a go.
     * Real answers here are CSV or JSON and never start with markup.
     */
    fun isErrorPage(body: String): Boolean {
        val start = body.trimStart().take(200).lowercase()
        return start.startsWith("<?xml") || start.startsWith("<!doctype") || start.startsWith("<html")
    }

    /** Sends [query] and returns the answer's text, or null if every server failed (no network, busy, or down). */
    fun post(query: String): String? {
        for (endpoint in endpoints) {
            postTo(endpoint, query)?.let { return it }
        }
        return null
    }

    // Short timeouts so both servers together stay under a minute: Overpass itself gives up
    // after the timeout written in the query, so a healthy server answers well within them.
    private fun postTo(endpoint: String, query: String): String? {
        val connection = try {
            URL(endpoint).openConnection() as HttpURLConnection
        } catch (e: IOException) {
            Log.w(TAG, "Couldn't reach $endpoint", e)
            return null
        }
        return try {
            connection.requestMethod = "POST"
            connection.connectTimeout = 8_000
            connection.readTimeout = 17_000
            connection.doOutput = true
            connection.setRequestProperty("User-Agent", "GPS-Tracker-Android/1.0 (personal drive log)")
            connection.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
            val body = "data=" + URLEncoder.encode(query, "UTF-8")
            connection.outputStream.use { it.write(body.toByteArray()) }
            if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                Log.w(TAG, "$endpoint answered ${connection.responseCode}")
                return null
            }
            val text = connection.inputStream.bufferedReader().use { it.readText() }
            if (isErrorPage(text)) {
                Log.w(TAG, "$endpoint answered with an error page")
                return null
            }
            text
        } catch (e: IOException) {
            Log.w(TAG, "Lookup at $endpoint failed", e)
            null
        } finally {
            connection.disconnect()
        }
    }
}
