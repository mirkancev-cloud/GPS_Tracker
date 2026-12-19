package com.dannylombardo.gpstracker.garage

import com.dannylombardo.gpstracker.data.Words
import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.format.DateTimeFormatter

/**
 * A one-page PDF of [InsuranceReport]'s figures, in the same look as [PdfReport]. It is
 * a summary only: no list of drives, no routes, places, addresses or times.
 */
object InsuranceReportPdf {
    private const val W = 595 // A4 in points
    private const val H = 842
    private const val M = 40f

    suspend fun write(context: Context, uri: Uri, title: String, s: InsuranceReport.Summary) = withContext(Dispatchers.IO) {
        val doc = PdfDocument()
        val big = Paint().apply { textSize = 22f; typeface = Typeface.DEFAULT_BOLD; color = Color.BLACK; isAntiAlias = true }
        val h2 = Paint().apply { textSize = 14f; typeface = Typeface.DEFAULT_BOLD; color = Color.BLACK; isAntiAlias = true }
        val value = Paint().apply { textSize = 11f; typeface = Typeface.DEFAULT_BOLD; color = Color.BLACK; isAntiAlias = true }
        val body = Paint().apply { textSize = 10.5f; color = Color.rgb(30, 30, 30); isAntiAlias = true }
        val muted = Paint().apply { textSize = 9f; color = Color.rgb(110, 110, 115); isAntiAlias = true }
        val rule = Paint().apply { color = Color.rgb(215, 40, 40); strokeWidth = 2f }
        val hair = Paint().apply { color = Color.rgb(225, 225, 230); strokeWidth = 0.6f }
        val day = DateTimeFormatter.ofPattern("d MMM yyyy")

        val page = doc.startPage(PdfDocument.PageInfo.Builder(W, H, 1).create())
        val c = page.canvas
        var y = M
        c.drawText(Words.get("lg_ins_title"), M, y + 18f, big)
        y += 34f
        c.drawText(Words.get("lg_ins_period", title, day.format(s.from), day.format(s.until.minusDays(1))), M, y, h2)
        y += 10f
        c.drawLine(M, y, W - M, y, rule)
        y += 26f
        InsuranceReport.lines(s).forEach { (label, text) ->
            c.drawText(label, M, y, body)
            c.drawText(text, M + 260f, y, value)
            y += 8f
            c.drawLine(M, y, W - M, y, hair)
            y += 18f
        }
        y += 10f
        listOf(
            Words.get("lg_ins_how"),
            Words.get("lg_ins_how_1"),
            Words.get("lg_ins_how_2", s.analysedDrives, s.drives),
            Words.get("lg_ins_how_3", DriveAnalysis.HARD_BRAKE, DriveAnalysis.HARD_ACCEL),
            Words.get("lg_ins_how_4"),
            Words.get("lg_ins_how_5"),
        ).forEachIndexed { i, line ->
            c.drawText(line, M, y, if (i == 0) h2 else muted)
            y += if (i == 0) 18f else 14f
        }
        c.drawText(Words.get("lg_ins_footer", day.format(java.time.LocalDate.now())), M, H - 20f, muted)
        doc.finishPage(page)
        try {
            val out = context.contentResolver.openOutputStream(uri, "wt") ?: error(Words.get("lg_cant_open_file"))
            out.use { doc.writeTo(it) }
        } finally {
            doc.close()
        }
    }
}
