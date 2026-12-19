package com.dannylombardo.gpstracker.share

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.media.Image
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaFormat
import android.media.MediaMuxer
import androidx.core.content.FileProvider
import androidx.core.graphics.ColorUtils
import com.dannylombardo.gpstracker.racing.RunVideo
import com.dannylombardo.gpstracker.racing.TracePoint
import kotlinx.coroutines.ensureActive
import java.io.File
import java.util.Locale
import kotlin.coroutines.coroutineContext

/** The colours a run video is drawn in: the app's current theme. */
data class RunVideoLook(val background: Int, val text: Int, val muted: Int, val accent: Int)

/** The words on a run video, already in the app's language. */
data class RunVideoWords(
    val appName: String,
    val car: String?,
    /** The figure being measured, like "0-100 km/h". */
    val figure: String,
    /** The gauge's unit, "km/h" or "mph". */
    val unit: String,
    val footer: String,
    val locale: Locale,
)

/**
 * Draws one frame of the run video: the gauge with its needle, the speed, the figure being
 * measured, the timer and, at the end, the result. Where things go and what they show comes
 * from [RunVideo]; this only puts paint on a Canvas.
 */
class RunVideoPainter(private val layout: RunVideo.Layout, private val plan: RunVideo.Plan, private val look: RunVideoLook, private val words: RunVideoWords) {
    private val arc = RectF(
        layout.gaugeCenterX - layout.gaugeRadius, layout.gaugeCenterY - layout.gaugeRadius,
        layout.gaugeCenterX + layout.gaugeRadius, layout.gaugeCenterY + layout.gaugeRadius,
    )
    private val faint = ColorUtils.setAlphaComponent(look.muted, 60)

    /** Everything that never moves, drawn once. */
    private val still: Bitmap = Bitmap.createBitmap(layout.width, layout.height, Bitmap.Config.ARGB_8888).also { bitmap ->
        val canvas = Canvas(bitmap)
        canvas.drawColor(look.background)
        canvas.drawText(words.appName, layout.margin, layout.appNameBaseline, text(layout.appNameSize, "sans-serif-black", Typeface.BOLD, look.accent, Paint.Align.LEFT))
        words.car?.let { car ->
            val paint = text(layout.carSize, "sans-serif-medium", Typeface.NORMAL, look.text, Paint.Align.LEFT)
            fit(paint, car, layout.width - 2 * layout.margin)
            canvas.drawText(car, layout.margin, layout.carBaseline, paint)
        }
        canvas.drawArc(arc, layout.gaugeStartAngle, layout.gaugeSweep, false, stroke(layout.gaugeStroke, faint))
        // Numbered marks inside the arc.
        val label = text(layout.tickLabelSize, "sans-serif-medium", Typeface.NORMAL, look.muted, Paint.Align.CENTER)
        val mark = stroke(layout.gaugeStroke / 6f, look.muted)
        var value = 0
        while (value <= plan.gaugeMax) {
            val angle = layout.angle(value.toDouble() / plan.gaugeMax)
            val (x0, y0) = layout.onGauge(angle, layout.gaugeRadius - layout.gaugeStroke)
            val (x1, y1) = layout.onGauge(angle, layout.gaugeRadius - layout.gaugeStroke * 1.7f)
            canvas.drawLine(x0, y0, x1, y1, mark)
            val (tx, ty) = layout.onGauge(angle, layout.gaugeRadius - layout.gaugeStroke * 3.2f)
            canvas.drawText(value.toString(), tx, ty + layout.tickLabelSize * 0.35f, label)
            value += plan.gaugeStep
        }
        canvas.drawText(words.unit, layout.gaugeCenterX, layout.unitBaseline, text(layout.unitSize, "sans-serif-medium", Typeface.NORMAL, look.muted, Paint.Align.CENTER))
        val figure = text(layout.figureSize, "sans-serif-medium", Typeface.NORMAL, look.muted, Paint.Align.CENTER)
        fit(figure, words.figure, layout.width - 2 * layout.margin)
        canvas.drawText(words.figure, layout.gaugeCenterX, layout.figureBaseline, figure)
        canvas.drawRoundRect(progressBar(1.0), layout.progressHeight / 2, layout.progressHeight / 2, fill(faint))
        val footer = text(layout.footerSize, "sans-serif", Typeface.NORMAL, look.muted, Paint.Align.CENTER)
        fit(footer, words.footer, layout.width - 2 * layout.margin)
        canvas.drawText(words.footer, layout.gaugeCenterX, layout.footerBaseline, footer)
    }

    private val sweepPaint = stroke(layout.gaugeStroke, look.accent)
    private val needlePaint = stroke(layout.gaugeStroke / 3f, look.text)
    private val speedPaint = text(layout.speedSize, "sans-serif-black", Typeface.BOLD, look.text, Paint.Align.CENTER)
    private val timerPaint = text(layout.timerSize, "sans-serif-black", Typeface.BOLD, look.text, Paint.Align.CENTER)
    private val barPaint = fill(look.accent)

    fun draw(canvas: Canvas, frame: RunVideo.Frame) {
        canvas.drawBitmap(still, 0f, 0f, null)
        val angle = layout.angle(frame.needle)
        canvas.drawArc(arc, layout.gaugeStartAngle, angle - layout.gaugeStartAngle, false, sweepPaint)
        val (x0, y0) = layout.onGauge(angle, layout.gaugeRadius - layout.gaugeStroke * 0.9f)
        val (x1, y1) = layout.onGauge(angle, layout.gaugeRadius + layout.gaugeStroke * 0.9f)
        canvas.drawLine(x0, y0, x1, y1, needlePaint)
        canvas.drawText(String.format(words.locale, "%.0f", frame.speed), layout.gaugeCenterX, layout.speedBaseline, speedPaint)

        // The timer takes the accent colour as the result comes in.
        timerPaint.color = ColorUtils.blendARGB(look.text, look.accent, frame.result.toFloat())
        val timer = RunVideo.timerText(frame.timer, words.locale) + " s"
        canvas.drawText(timer, layout.gaugeCenterX, layout.timerBaseline, timerPaint)
        if (frame.progress > 0.0) canvas.drawRoundRect(progressBar(frame.progress), layout.progressHeight / 2, layout.progressHeight / 2, barPaint)
    }

    private fun progressBar(fraction: Double) = RectF(
        layout.margin, layout.progressTop,
        layout.margin + (layout.width - 2 * layout.margin) * fraction.toFloat(), layout.progressTop + layout.progressHeight,
    )

    private fun text(size: Float, family: String, style: Int, color: Int, align: Paint.Align) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = size
        typeface = Typeface.create(family, style)
        this.color = color
        textAlign = align
    }

    private fun stroke(width: Float, color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = width
        strokeCap = Paint.Cap.ROUND
        this.color = color
    }

    private fun fill(color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }

    /** Shrinks the text until it fits [maxWidth]. */
    private fun fit(paint: Paint, value: String, maxWidth: Float) {
        while (paint.textSize > 16f && paint.measureText(value) > maxWidth) paint.textSize -= 2f
    }
}

/**
 * Makes the MP4 of a run video on the phone: each frame is drawn on a Canvas, turned into
 * the encoder's colour format and handed to the phone's own H.264 encoder (MediaCodec),
 * and MediaMuxer writes the file. No sound track. Nothing here uses the network.
 *
 * NOT COVERED BY UNIT TESTS: MediaCodec and MediaMuxer only exist on a real phone. This file
 * is kept thin for that reason; the timing, layout and colour maths it relies on are in
 * [RunVideo] and are tested.
 */
object RunVideoEncoder {
    private const val MIME = MediaFormat.MIMETYPE_VIDEO_AVC
    private const val WAIT_US = 10_000L

    /** Give up when the encoder hasn't taken or given a frame for this many waits in a row (about 5 seconds). */
    private const val MAX_WAITS = 500

    /** A size to try, with a bit rate that keeps flat colours and thin lines clean. */
    data class Size(val width: Int, val height: Int, val bitRate: Int)

    /** Full HD first; smaller when the phone's encoder won't do that upright. */
    val sizes = listOf(Size(1080, 1920, 8_000_000), Size(720, 1280, 4_500_000))

    /**
     * Writes the video to [file] and returns the size it was made at. Slow: call it off the main
     * thread. Cancelling the coroutine stops it within a frame and removes the half-made file.
     * [onProgress] gets 0 to 1. Throws when no size works on this phone.
     */
    suspend fun encode(
        file: File,
        plan: RunVideo.Plan,
        trace: List<TracePoint>,
        look: RunVideoLook,
        words: RunVideoWords,
        onProgress: (Float) -> Unit,
    ): Size {
        var failure: Exception? = null
        for (size in sizes) {
            try {
                if (!supported(size)) throw IllegalStateException("No encoder for ${size.width}x${size.height}")
                encodeAt(size, file, plan, trace, look, words, onProgress)
                return size
            } catch (e: kotlinx.coroutines.CancellationException) {
                file.delete()
                throw e
            } catch (e: Exception) {
                // The encoder refused this size or broke part-way: start again with the next one.
                file.delete()
                failure = e
            }
        }
        throw IllegalStateException("This phone's video encoder couldn't make the run video", failure)
    }

    private fun format(size: Size) = MediaFormat.createVideoFormat(MIME, size.width, size.height).apply {
        setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible)
        setInteger(MediaFormat.KEY_BIT_RATE, size.bitRate)
        setInteger(MediaFormat.KEY_FRAME_RATE, RunVideo.FPS)
        setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
        // The colour maths RunVideo.toYuv uses.
        setInteger(MediaFormat.KEY_COLOR_STANDARD, MediaFormat.COLOR_STANDARD_BT709)
        setInteger(MediaFormat.KEY_COLOR_RANGE, MediaFormat.COLOR_RANGE_LIMITED)
        setInteger(MediaFormat.KEY_COLOR_TRANSFER, MediaFormat.COLOR_TRANSFER_SDR_VIDEO)
    }

    private fun supported(size: Size): Boolean =
        MediaCodecList(MediaCodecList.REGULAR_CODECS).findEncoderForFormat(MediaFormat.createVideoFormat(MIME, size.width, size.height)) != null

    private suspend fun encodeAt(
        size: Size,
        file: File,
        plan: RunVideo.Plan,
        trace: List<TracePoint>,
        look: RunVideoLook,
        words: RunVideoWords,
        onProgress: (Float) -> Unit,
    ) {
        val w = size.width
        val h = size.height
        val painter = RunVideoPainter(RunVideo.Layout(w, h), plan, look, words)
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val pixels = IntArray(w * h)
        val y = ByteArray(w * h)
        val u = ByteArray(w * h / 4)
        val v = ByteArray(w * h / 4)

        val codec = MediaCodec.createEncoderByType(MIME)
        var muxer: MediaMuxer? = null
        var muxing = false
        try {
            codec.configure(format(size), null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            codec.start()
            val out = MediaMuxer(file.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            muxer = out
            var track = -1
            val info = MediaCodec.BufferInfo()

            /** Moves whatever the encoder has finished into the file. True once it has handed over the last frame. */
            fun drain(): Boolean {
                while (true) {
                    val index = codec.dequeueOutputBuffer(info, WAIT_US)
                    when {
                        index == MediaCodec.INFO_TRY_AGAIN_LATER -> return false
                        index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            track = out.addTrack(codec.outputFormat)
                            out.start()
                            muxing = true
                        }
                        index >= 0 -> {
                            val data = codec.getOutputBuffer(index)
                            // The encoder's set-up data is already in the track's format.
                            val setup = info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0
                            if (data != null && !setup && info.size > 0 && muxing) out.writeSampleData(track, data, info)
                            codec.releaseOutputBuffer(index, false)
                            if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return true
                        }
                    }
                }
            }

            /** A free input slot, emptying the encoder's output while waiting for one. */
            fun input(): Int {
                repeat(MAX_WAITS) {
                    val index = codec.dequeueInputBuffer(WAIT_US)
                    if (index >= 0) return index
                    drain()
                }
                throw IllegalStateException("The encoder stopped taking frames")
            }

            for (i in 0 until plan.frameCount) {
                coroutineContext.ensureActive()
                painter.draw(canvas, RunVideo.frame(plan, trace, i))
                bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
                RunVideo.toYuv(pixels, w, h, y, u, v)
                val index = input()
                val image = codec.getInputImage(index) ?: throw IllegalStateException("The encoder gave no frame to fill")
                fill(image.planes[0], y, w, h)
                fill(image.planes[1], u, w / 2, h / 2)
                fill(image.planes[2], v, w / 2, h / 2)
                codec.queueInputBuffer(index, 0, w * h * 3 / 2, i * 1_000_000L / RunVideo.FPS, 0)
                drain()
                onProgress((i + 1f) / plan.frameCount)
            }
            codec.queueInputBuffer(input(), 0, 0, plan.frameCount * 1_000_000L / RunVideo.FPS, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
            var waits = 0
            while (!drain()) {
                coroutineContext.ensureActive()
                if (++waits > MAX_WAITS) throw IllegalStateException("The encoder never finished")
            }
            if (!muxing) throw IllegalStateException("The encoder produced no video")
        } finally {
            runCatching { codec.stop() }
            runCatching { codec.release() }
            // Stopping a muxer that never started, or has no frames, throws; the caller deletes the file then.
            if (muxing) runCatching { muxer?.stop() }
            runCatching { muxer?.release() }
            bitmap.recycle()
        }
    }

    /** Copies one plane into the encoder's frame, whatever row and pixel spacing this phone uses. */
    private fun fill(plane: Image.Plane, data: ByteArray, width: Int, height: Int) {
        val buffer = plane.buffer
        val rowStride = plane.rowStride
        val pixelStride = plane.pixelStride
        for (row in 0 until height) {
            if (pixelStride == 1) {
                buffer.position(row * rowStride)
                buffer.put(data, row * width, width)
            } else {
                // The two colour planes share memory, every other byte each: write only our own bytes.
                var at = row * rowStride
                val from = row * width
                for (col in 0 until width) {
                    buffer.put(at, data[from + col])
                    at += pixelStride
                }
            }
        }
    }

    /** The share sheet for a finished video. The file must be in the folder [folder] gives. */
    fun shareIntent(context: Context, file: File, title: String): Intent {
        val uri = FileProvider.getUriForFile(context, DriveSharing.authority(context), file)
        val send = Intent(Intent.ACTION_SEND)
            .setType("video/mp4")
            .putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        send.clipData = ClipData.newRawUri(null, uri)
        return Intent.createChooser(send, title).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }

    /** Where run videos are kept until shared: the app's cache, in the one folder other apps can be handed files from. */
    fun folder(context: Context): File = File(context.cacheDir, "shared").apply { mkdirs() }
}
