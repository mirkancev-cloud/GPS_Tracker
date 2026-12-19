package com.dannylombardo.gpstracker.share

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import com.dannylombardo.gpstracker.racing.Metric
import com.dannylombardo.gpstracker.racing.Metrics
import com.dannylombardo.gpstracker.racing.RunVideo
import com.dannylombardo.gpstracker.racing.TracePoint
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.util.Locale

/**
 * Draws every frame of a run video at both sizes and fails if drawing crashes. It doesn't
 * look at the picture, and it doesn't make a video file: the encoder only exists on a phone.
 */
@RunWith(RobolectricTestRunner::class)
class RunVideoPainterTest {
    @Test
    fun everyFrameCanBeDrawnAtBothSizes() {
        val trace = (0..90).map { i -> TracePoint(i / 10.0, i / 10.0 * 100 / 6 / 3.6, i * 1.0) }
        val plan = RunVideo.plan(trace, Metrics.def("0-100kmh")!!, Metric("0-100kmh", 6.0), preferMph = false)!!
        val look = RunVideoLook(background = Color.BLACK, text = Color.WHITE, muted = Color.GRAY, accent = Color.RED)
        for ((car, locale) in listOf("M2" to Locale.CANADA, null to Locale.CANADA_FRENCH, "A very long car name that has to shrink to fit the frame".repeat(2) to Locale.CANADA)) {
            val words = RunVideoWords("Driven", car, "0-100 km/h", "km/h", "Timed by the phone's GPS. Not an official time.", locale)
            for (size in RunVideoEncoder.sizes) {
                val painter = RunVideoPainter(RunVideo.Layout(size.width, size.height), plan, look, words)
                val canvas = Canvas(Bitmap.createBitmap(size.width, size.height, Bitmap.Config.ARGB_8888))
                for (i in 0 until plan.frameCount step 15) painter.draw(canvas, RunVideo.frame(plan, trace, i))
                painter.draw(canvas, RunVideo.frame(plan, trace, plan.frameCount - 1))
            }
        }
        assertEquals(listOf(1080 to 1920, 720 to 1280), RunVideoEncoder.sizes.map { it.width to it.height })
    }
}
