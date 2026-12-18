package com.dannylombardo.gpstracker.garage

import android.content.Context
import android.database.Cursor
import androidx.room.RoomDatabase
import com.dannylombardo.gpstracker.data.AppDatabase
import com.dannylombardo.gpstracker.data.TripRepository
import com.dannylombardo.gpstracker.racing.RacingDatabase
import kotlinx.coroutines.flow.first
import java.io.OutputStream
import java.time.ZoneId
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Everything the app holds, in formats any other tool can open: one ZIP with every
 * database table as a CSV file (exactly as stored: metric units, times in milliseconds
 * since 1970 UTC) and every recorded drive's route as a GPX track. It's your data; this is
 * the way out that doesn't depend on Driven.
 *
 * Tables are read straight from the databases by name, so a table added later is included
 * without anyone remembering to add it here. Receipt photos aren't in it: the backup has those.
 */
object OpenExport {
    private const val README = """Driven: full export

tables/   every database table as CSV, one file per table, in three folders:
          drives (drives, route points, fill-ups, cars), garage (specs, upkeep, places,
          drive analysis) and racing (sessions and runs).
          Values are as stored: metres, metres per second, litres, and times in
          milliseconds since 1970-01-01 UTC. Empty cells are empty values.
gpx/      each recorded drive's route as a GPX 1.1 track (times in UTC).

Made on your phone; nothing was uploaded.
"""

    /** Writes the ZIP to [out] and returns how many tables and routes went in. Does file work: call off the main thread. */
    suspend fun write(context: Context, out: OutputStream, zone: ZoneId): Pair<Int, Int> {
        var tables = 0
        var routes = 0
        ZipOutputStream(out.buffered()).use { zip ->
            zip.putNextEntry(ZipEntry("README.txt"))
            zip.write(README.toByteArray())
            zip.closeEntry()
            val databases: List<Pair<String, RoomDatabase>> = listOf(
                "drives" to AppDatabase.get(context),
                "garage" to GarageDatabase.get(context),
                "racing" to RacingDatabase.get(context),
            )
            for ((folder, database) in databases) {
                val db = database.openHelper.readableDatabase
                val names = db.query("SELECT name FROM sqlite_master WHERE type = 'table' ORDER BY name").use { c ->
                    generateSequence { if (c.moveToNext()) c.getString(0) else null }.toList()
                }.filter { !it.startsWith("sqlite_") && it != "android_metadata" && it != "room_master_table" }
                for (table in names) {
                    zip.putNextEntry(ZipEntry("tables/$folder/$table.csv"))
                    db.query("SELECT * FROM `$table`").use { c -> writeCsv(c, zip) }
                    zip.closeEntry()
                    tables++
                }
            }
            val repository = TripRepository.get(context)
            for (trip in repository.observeFinishedTrips().first().sortedBy { it.startTime }) {
                if (trip.isManual) continue
                val points = repository.routePoints(trip.id)
                if (points.size < 2) continue
                zip.putNextEntry(ZipEntry(Gpx.fileName(trip.id, trip.startTime, zone)))
                zip.write(
                    Gpx.write("Drive ${trip.id}", points.map { Gpx.Point(it.latitude, it.longitude, it.time, it.speedMetersPerSecond) })
                        .toByteArray(Charsets.UTF_8),
                )
                zip.closeEntry()
                routes++
            }
        }
        return tables to routes
    }

    private fun writeCsv(cursor: Cursor, out: OutputStream) {
        val columns = cursor.columnCount
        out.write(((0 until columns).joinToString(",") { CsvExport.escape(cursor.getColumnName(it)) } + "\r\n").toByteArray(Charsets.UTF_8))
        val line = StringBuilder()
        while (cursor.moveToNext()) {
            line.setLength(0)
            for (i in 0 until columns) {
                if (i > 0) line.append(',')
                when (cursor.getType(i)) {
                    Cursor.FIELD_TYPE_NULL -> Unit
                    Cursor.FIELD_TYPE_BLOB -> line.append("(binary, ${cursor.getBlob(i).size} bytes)")
                    // Numbers as SQLite prints them, so nothing is rounded.
                    else -> line.append(CsvExport.escape(cursor.getString(i)))
                }
            }
            line.append("\r\n")
            out.write(line.toString().toByteArray(Charsets.UTF_8))
        }
    }
}
