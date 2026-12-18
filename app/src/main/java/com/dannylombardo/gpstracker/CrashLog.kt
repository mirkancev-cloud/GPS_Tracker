package com.dannylombardo.gpstracker

import android.content.Context
import android.os.Build
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Crash reports that never leave the phone on their own. When the app crashes, the stack
 * trace and what it was running on are written to a small text file in the app's private
 * storage; Settings > Report a problem shows the newest and lets you share it yourself.
 * Only the newest [KEEP] are kept. No network, no third-party SDK.
 */
object CrashLog {
    const val KEEP = 5
    private const val DIR = "crashes"
    private const val PREFIX = "crash-"
    private const val SUFFIX = ".txt"

    /** One saved report: its file and when the crash happened. */
    data class Entry(val file: File, val time: Long)

    fun fileName(time: Long) = "$PREFIX$time$SUFFIX"

    /** When the crash in [name] happened, or null if it isn't one of ours. */
    fun timeOf(name: String): Long? =
        name.takeIf { it.startsWith(PREFIX) && it.endsWith(SUFFIX) }
            ?.removePrefix(PREFIX)?.removeSuffix(SUFFIX)?.toLongOrNull()

    /** Which of [names] to delete so only the newest [keep] reports are left. Other files are left alone. */
    fun toDelete(names: List<String>, keep: Int = KEEP): List<String> =
        names.mapNotNull { name -> timeOf(name)?.let { name to it } }
            .sortedByDescending { it.second }
            .drop(keep)
            .map { it.first }

    /** The text of one report: when, which app version on which phone, then the stack trace. */
    fun report(
        time: Long,
        threadName: String,
        error: Throwable,
        appVersion: String,
        androidVersion: String,
        device: String,
        zone: ZoneId = ZoneId.systemDefault(),
    ): String {
        val trace = StringWriter().also { error.printStackTrace(PrintWriter(it)) }.toString()
        val stamp = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss Z", Locale.US).format(Instant.ofEpochMilli(time).atZone(zone))
        return buildString {
            appendLine("Driven crash report")
            appendLine("Time: $stamp")
            appendLine("App version: $appVersion")
            appendLine("Android: $androidVersion")
            appendLine("Device: $device")
            appendLine("Thread: $threadName")
            appendLine()
            append(trace)
        }
    }

    private fun dir(context: Context) = File(context.filesDir, DIR)

    /**
     * Records crashes from here on. Whatever handler was there before (Android's own, which
     * shows "Driven keeps stopping" and ends the app) still runs afterwards.
     */
    fun install(context: Context) {
        val app = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            // Never let writing the report get in the way of the crash itself.
            runCatching { save(app, thread.name, error) }
            previous?.uncaughtException(thread, error)
        }
    }

    private fun save(context: Context, threadName: String, error: Throwable) {
        val now = System.currentTimeMillis()
        val version = runCatching {
            val info = context.packageManager.getPackageInfo(context.packageName, 0)
            "${info.versionName} (${info.longVersionCode})"
        }.getOrDefault("unknown")
        val text = report(
            time = now,
            threadName = threadName,
            error = error,
            appVersion = version,
            androidVersion = "${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
            device = "${Build.MANUFACTURER} ${Build.MODEL}",
        )
        val folder = dir(context).apply { mkdirs() }
        File(folder, fileName(now)).writeText(text)
        toDelete(folder.list().orEmpty().toList()).forEach { File(folder, it).delete() }
    }

    /** The newest report, or null when the app hasn't crashed (or the reports were cleared). */
    fun latest(context: Context): Entry? =
        dir(context).listFiles().orEmpty()
            .mapNotNull { file -> timeOf(file.name)?.let { Entry(file, it) } }
            .maxByOrNull { it.time }

    /** How many reports are saved. */
    fun count(context: Context): Int = dir(context).list().orEmpty().count { timeOf(it) != null }

    fun clear(context: Context) {
        dir(context).listFiles().orEmpty().filter { timeOf(it.name) != null }.forEach { it.delete() }
    }
}
