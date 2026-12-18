package com.dannylombardo.gpstracker.share

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import com.dannylombardo.gpstracker.garage.Heatmap

/**
 * Draws the heatmap as a picture to share: just the lines on a dark card, with no map
 * under them, so no street names or labels are in it. Same shape as [DriveCard].
 */
object HeatmapCard {
    private const val MARGIN = 80f

    /** [colors] is one colour per heat level, coolest first. */
    fun render(result: Heatmap.Result, colors: List<Int>, appName: String, subtitle: String, footer: String): Bitmap {
        val w = DriveCard.WIDTH
        val h = DriveCard.HEIGHT
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawRect(
            0f, 0f, w.toFloat(), h.toFloat(),
            Paint().apply { shader = LinearGradient(0f, 0f, 0f, h.toFloat(), Color.rgb(16, 19, 27), Color.rgb(8, 9, 13), Shader.TileMode.CLAMP) },
        )
        fun text(size: Float, family: String, style: Int, color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = size
            typeface = Typeface.create(family, style)
            this.color = color
        }
        canvas.drawText(appName, MARGIN, MARGIN + 56f, text(64f, "sans-serif-black", Typeface.BOLD, colors.last()))
        canvas.drawText(subtitle, MARGIN, MARGIN + 116f, text(38f, "sans-serif-medium", Typeface.NORMAL, Color.argb(190, 255, 255, 255)))

        val panel = RectF(MARGIN, 250f, w - MARGIN, h - 170f)
        canvas.drawRoundRect(panel, 48f, 48f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(18, 255, 255, 255) })
        val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        // Coolest first, so the busiest roads end up on top; hotter lines are a little thicker.
        for (line in result.lines) {
            val path = Path()
            line.points.forEachIndexed { i, p ->
                val (x, y) = Heatmap.project(p, result, panel.width(), panel.height(), 60f)
                if (i == 0) path.moveTo(panel.left + x, panel.top + y) else path.lineTo(panel.left + x, panel.top + y)
            }
            stroke.color = colors[line.level.coerceIn(0, colors.size - 1)]
            stroke.strokeWidth = 3f + line.level * 1.5f
            canvas.drawPath(path, stroke)
        }
        canvas.drawText(footer, MARGIN, h - MARGIN, text(30f, "sans-serif", Typeface.NORMAL, Color.argb(150, 255, 255, 255)))
        return bitmap
    }
}
