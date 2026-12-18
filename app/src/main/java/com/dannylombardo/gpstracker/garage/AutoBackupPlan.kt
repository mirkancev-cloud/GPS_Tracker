package com.dannylombardo.gpstracker.garage

import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException

/**
 * Names and tidies the weekly automatic backups. Pure Kotlin so it can be tested; [AutoBackup]
 * does the file work.
 *
 * Each automatic backup gets a dated name that sorts by age, like
 * `driven-auto-backup-2026-12-17-093000.json`. Only files with exactly that kind of name are
 * ever deleted, so backups you saved by hand (`driven-backup-…`) or anything else in the
 * folder are never touched.
 */
object AutoBackupPlan {
    /** How many automatic backups to keep: about a month of weekly ones. */
    const val KEEP = 4

    private const val PREFIX = "driven-auto-backup-"
    private val stamp = DateTimeFormatter.ofPattern("yyyy-MM-dd-HHmmss")
    private val namePattern = Regex("""driven-auto-backup-(\d{4}-\d{2}-\d{2}-\d{6})\.json""")

    fun fileName(time: LocalDateTime): String = PREFIX + stamp.format(time) + ".json"

    /** When an automatic backup was made, from its name, or null if it isn't one of ours. */
    fun madeAt(name: String): LocalDateTime? {
        val match = namePattern.matchEntire(name) ?: return null
        return try {
            LocalDateTime.parse(match.groupValues[1], stamp)
        } catch (e: DateTimeParseException) {
            null
        }
    }

    /** The automatic backups to delete so only the newest [keep] remain. Other files are left alone. */
    fun toDelete(names: List<String>, keep: Int = KEEP): List<String> =
        names.mapNotNull { name -> madeAt(name)?.let { name to it } }
            .sortedByDescending { it.second }
            .drop(keep)
            .map { it.first }
}
