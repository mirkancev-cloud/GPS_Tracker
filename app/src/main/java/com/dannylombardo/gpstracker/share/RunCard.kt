package com.dannylombardo.gpstracker.share

import com.dannylombardo.gpstracker.tracking.Words
import com.dannylombardo.gpstracker.R
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.core.graphics.ColorUtils
import com.dannylombardo.gpstracker.racing.RunCardContent

/**
 * Draws the picture for sharing a timed run: the time big in the middle, the run's other
 * figures, and the conditions that make it believable (slope, rollout, GPS accuracy and
 * update rate). Same shape and night look as [DriveCard]; no map, route or place on it.
 */
object RunCard {
    private const val MARGIN = 80f

    fun render(content: RunCardContent.Content, accent: Int, appName: String, words: Words = Words.app): Bitmap {
        val w = DriveCard.WIDTH
        val h = DriveCard.HEIGHT
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        // A dark accent would vanish on the dark card, so lift it towards white.
        val line = if (ColorUtils.calculateLuminance(accent) < 0.35) ColorUtils.blendARGB(accent, Color.WHITE, 0.45f) else accent
        canvas.drawRect(
            0f, 0f, w.toFloat(), h.toFloat(),
            Paint().apply {
                shader = LinearGradient(0f, 0f, 0f, h.toFloat(), ColorUtils.blendARGB(Color.rgb(14, 17, 24), line, 0.10f), Color.rgb(8, 9, 13), Shader.TileMode.CLAMP)
            },
        )
        val white = Color.WHITE
        val soft = Color.argb(190, 255, 255, 255)
        val faint = Color.argb(150, 255, 255, 255)

        canvas.drawText(appName, MARGIN, MARGIN + 56f, text(64f, "sans-serif-black", Typeface.BOLD, line))
        canvas.drawText(listOfNotNull(content.car, content.date).joinToString("  ·  "), MARGIN, MARGIN + 116f, text(38f, "sans-serif-medium", Typeface.NORMAL, soft))

        // The headline figure in a panel.
        val panel = RectF(MARGIN, 250f, w - MARGIN, 640f)
        canvas.drawRoundRect(panel, 48f, 48f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(18, 255, 255, 255) })
        canvas.drawText(content.figure.uppercase(), panel.left + 48f, panel.top + 92f, text(44f, "sans-serif-medium", Typeface.NORMAL, soft))
        val time = text(210f, "sans-serif-black", Typeface.BOLD, white)
        fit(time, content.time, panel.width() - 96f)
        canvas.drawText(content.time, panel.left + 44f, panel.bottom - 70f, time)

        // Up to four more figures in a row.
        if (content.others.isNotEmpty()) {
            val column = (w - 2 * MARGIN) / content.others.size
            content.others.forEachIndexed { i, (label, value) ->
                val x = MARGIN + i * column
                val v = text(60f, "sans-serif", Typeface.BOLD, white)
                fit(v, value, column - 20f)
                canvas.drawText(value, x, 760f, v)
                val l = text(30f, "sans-serif-medium", Typeface.NORMAL, faint)
                fit(l, label, column - 20f)
                canvas.drawText(label, x, 806f, l)
            }
        }

        // Conditions, two columns.
        canvas.drawText(words.get(R.string.drv_run_card_conditions, content.signal.uppercase()), MARGIN, 910f, text(30f, "sans-serif-medium", Typeface.BOLD, line))
        val half = (w - 2 * MARGIN) / 2
        content.conditions.forEachIndexed { i, (label, value) ->
            val x = MARGIN + (i % 2) * half
            val y = 980f + (i / 2) * 92f
            canvas.drawText(value, x, y, text(46f, "sans-serif", Typeface.BOLD, white))
            canvas.drawText(label, x, y + 38f, text(28f, "sans-serif-medium", Typeface.NORMAL, faint))
        }

        canvas.drawText(
            words.get(R.string.drv_run_card_footer),
            MARGIN, h - MARGIN + 20f, text(26f, "sans-serif", Typeface.NORMAL, Color.argb(120, 255, 255, 255)),
        )
        return bitmap
    }

    private fun text(size: Float, family: String, style: Int, color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = size
        typeface = Typeface.create(family, style)
        this.color = color
    }

    /** Shrinks the text until it fits [maxWidth]. */
    private fun fit(paint: Paint, value: String, maxWidth: Float) {
        while (paint.textSize > 24f && paint.measureText(value) > maxWidth) paint.textSize -= 4f
    }
}
