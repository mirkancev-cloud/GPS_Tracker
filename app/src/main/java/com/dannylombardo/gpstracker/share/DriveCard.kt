package com.dannylombardo.gpstracker.share

import com.dannylombardo.gpstracker.tracking.Words
import com.dannylombardo.gpstracker.R
import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.core.graphics.ColorUtils
import com.dannylombardo.gpstracker.ui.LatLon

/**
 * Draws the picture for sharing a drive: the route line on its own (no map, so no streets
 * or names), the drive's numbers, the date and the app's name. Portrait 4:5, the shape
 * social apps show best.
 */
object DriveCard {
    const val WIDTH = 1080
    const val HEIGHT = 1350

    /** What goes on the card, already formatted for the reader. */
    data class Content(
        val date: String,
        val distance: String,
        val duration: String,
        /** The drive's smoothness score out of 100, when it has one. */
        val score: Int?,
        /** The route with its ends already trimmed off; empty when there's nothing safe to draw. */
        val route: List<LatLon>,
    )

    private const val MARGIN = 80f

    /** [accent] is the app's theme colour; the route is drawn in it. */
    fun render(content: Content, accent: Int, appName: String, words: Words = Words.app): Bitmap {
        val bitmap = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        // A dark accent would vanish on the dark card, so lift it towards white.
        val line = if (ColorUtils.calculateLuminance(accent) < 0.35) ColorUtils.blendARGB(accent, Color.WHITE, 0.45f) else accent

        // Background: a deep night gradient with a hint of the accent.
        val background = Paint().apply {
            shader = LinearGradient(
                0f, 0f, 0f, HEIGHT.toFloat(),
                ColorUtils.blendARGB(Color.rgb(14, 17, 24), line, 0.10f),
                Color.rgb(8, 9, 13),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(0f, 0f, WIDTH.toFloat(), HEIGHT.toFloat(), background)

        // App name and date at the top.
        val title = textPaint(64f, Typeface.create("sans-serif-black", Typeface.BOLD), line)
        canvas.drawText(appName, MARGIN, MARGIN + 56f, title)
        val date = textPaint(38f, Typeface.create("sans-serif-medium", Typeface.NORMAL), Color.argb(190, 255, 255, 255))
        canvas.drawText(content.date, MARGIN, MARGIN + 116f, date)

        // The route panel.
        val panel = RectF(MARGIN, 260f, WIDTH - MARGIN, 960f)
        canvas.drawRoundRect(panel, 48f, 48f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(18, 255, 255, 255) })
        drawRoute(canvas, content.route, panel, line, words)

        // The numbers along the bottom.
        val stats = buildList {
            add(content.distance to words.get(R.string.drv_card_distance))
            add(content.duration to words.get(R.string.drv_card_time))
            content.score?.let { add("$it" to words.get(R.string.drv_card_score)) }
        }
        val columnWidth = (WIDTH - 2 * MARGIN) / stats.size
        val value = textPaint(76f, Typeface.create("sans-serif", Typeface.BOLD), Color.WHITE)
        val label = textPaint(34f, Typeface.create("sans-serif-medium", Typeface.NORMAL), Color.argb(160, 255, 255, 255))
        stats.forEachIndexed { i, (number, name) ->
            val x = MARGIN + i * columnWidth
            value.textSize = 76f
            fitText(value, number, columnWidth - 24f)
            canvas.drawText(number, x, 1110f, value)
            canvas.drawText(name, x, 1162f, label)
        }

        val footer = textPaint(28f, Typeface.create("sans-serif", Typeface.NORMAL), Color.argb(120, 255, 255, 255))
        canvas.drawText(words.get(R.string.drv_card_privacy), MARGIN, HEIGHT - MARGIN, footer)
        return bitmap
    }

    private fun drawRoute(canvas: Canvas, route: List<LatLon>, panel: RectF, color: Int, words: Words) {
        if (route.size < 2) {
            val note = textPaint(40f, Typeface.create("sans-serif-medium", Typeface.NORMAL), Color.argb(150, 255, 255, 255))
            note.textAlign = Paint.Align.CENTER
            canvas.drawText(words.get(R.string.drv_card_route_hidden), panel.centerX(), panel.centerY() + 14f, note)
            return
        }
        val points = ShareRoute.project(route, panel.width(), panel.height(), padding = 70f)
        val path = Path()
        points.forEachIndexed { i, p ->
            val x = panel.left + p.x
            val y = panel.top + p.y
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        // A soft glow under a crisp line.
        val glow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 30f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            this.color = ColorUtils.setAlphaComponent(color, 90)
            maskFilter = BlurMaskFilter(22f, BlurMaskFilter.Blur.NORMAL)
        }
        canvas.drawPath(path, glow)
        val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 12f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            this.color = color
        }
        canvas.drawPath(path, stroke)
        val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = Color.WHITE }
        val first = points.first()
        val last = points.last()
        canvas.drawCircle(panel.left + first.x, panel.top + first.y, 14f, dot)
        canvas.drawCircle(panel.left + last.x, panel.top + last.y, 18f, dot)
        canvas.drawCircle(panel.left + last.x, panel.top + last.y, 9f, Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color })
    }

    private fun textPaint(size: Float, typeface: Typeface, color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = size
        this.typeface = typeface
        this.color = color
    }

    /** Shrinks the text until it fits [maxWidth], for long numbers like "1 h 45 min". */
    private fun fitText(paint: Paint, text: String, maxWidth: Float) {
        while (paint.textSize > 36f && paint.measureText(text) > maxWidth) paint.textSize -= 4f
    }
}
