package com.dannylombardo.gpstracker.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Receipt photos for fill-ups. Each one is shrunk to [MAX_EDGE] pixels on its long side and
 * saved as a JPEG in the app's private files, so a phone camera's 12 MB photo costs a few
 * hundred kilobytes and no other app can read it. A fill-up keeps only the file's name
 * ([FuelUp.receiptFile]); the backup file copies tables, not these images.
 *
 * The sizing and housekeeping rules are plain functions so they can be unit tested; the
 * rest is the Android file and bitmap work around them.
 */
object Receipts {
    /** Long edge of a saved receipt: sharp enough to read the small print, small on disk. */
    const val MAX_EDGE = 1600
    const val JPEG_QUALITY = 80

    /** Files younger than this are never swept, so a photo picked a moment ago isn't lost. */
    const val SWEEP_GRACE_MILLIS = 60 * 60 * 1000L

    private const val DIR = "receipts"
    private const val CAMERA_DIR = "camera"
    private const val PREFIX = "receipt-"
    private const val SUFFIX = ".jpg"

    /** Only names this app made, so a stored name can never point outside the receipts folder. */
    private val NAME = Regex("""^receipt-\d+-[0-9a-f]{8}\.jpg$""")

    fun isReceiptName(name: String): Boolean = NAME.matches(name)

    fun newName(now: Long): String =
        PREFIX + now + "-" + UUID.randomUUID().toString().replace("-", "").take(8) + SUFFIX

    /**
     * The size to save a [width] x [height] photo at: shrunk so its long edge is [maxEdge],
     * keeping its shape. Photos already that small keep their size.
     */
    fun scaledSize(width: Int, height: Int, maxEdge: Int = MAX_EDGE): Pair<Int, Int> {
        val longest = max(width, height)
        if (longest <= maxEdge || longest <= 0) return width to height
        val scale = maxEdge.toDouble() / longest
        return (width * scale).roundToInt().coerceAtLeast(1) to (height * scale).roundToInt().coerceAtLeast(1)
    }

    /**
     * The largest power-of-two step that still decodes the photo at least [maxEdge] on its
     * long side, so a huge camera photo is never loaded into memory at full size.
     */
    fun sampleSize(width: Int, height: Int, maxEdge: Int = MAX_EDGE): Int {
        var sample = 1
        while (max(width, height) / (sample * 2) >= maxEdge) sample *= 2
        return sample
    }

    /**
     * Which saved files no fill-up points to any more (one deleted with its car, or replaced
     * by a restored backup), leaving alone anything changed in the last [SWEEP_GRACE_MILLIS].
     * [files] are names with their last-modified time.
     */
    fun orphans(files: List<Pair<String, Long>>, referenced: Set<String>, now: Long): List<String> =
        files.filter { (name, modified) ->
            isReceiptName(name) && name !in referenced && now - modified > SWEEP_GRACE_MILLIS
        }.map { it.first }

    private fun dir(context: Context) = File(context.filesDir, DIR).apply { mkdirs() }

    /** The saved photo for [name], or null if it isn't on this phone (say, after restoring a backup). */
    fun file(context: Context, name: String?): File? {
        if (name == null || !isReceiptName(name)) return null
        return File(dir(context), name).takeIf { it.isFile }
    }

    fun delete(context: Context, names: Collection<String>) {
        names.forEach { name -> file(context, name)?.delete() }
    }

    fun delete(context: Context, name: String?) {
        if (name != null) delete(context, listOf(name))
    }

    /** Removes receipt files that no fill-up uses any more. */
    fun sweep(context: Context, referenced: Set<String>, now: Long) {
        val files = dir(context).listFiles().orEmpty().map { it.name to it.lastModified() }
        delete(context, orphans(files, referenced, now))
    }

    /**
     * Where the camera app writes a new photo: a file in the app's cache, shared through the
     * app's FileProvider. Only one is kept: each new photo replaces the last.
     */
    fun cameraTarget(context: Context): Uri {
        val folder = File(context.cacheDir, CAMERA_DIR).apply { mkdirs() }
        val file = File(folder, "capture.jpg")
        file.delete()
        return FileProvider.getUriForFile(context, "${context.packageName}.files", file)
    }

    /** Throws away the camera's full-size photo once it has been saved as a receipt. */
    fun clearCamera(context: Context) {
        File(context.cacheDir, CAMERA_DIR).listFiles()?.forEach { it.delete() }
    }

    /**
     * Reads the photo at [source] (from the gallery or the camera), turns it upright, shrinks
     * it and saves it as a new receipt. Returns the new file's name, or null if it couldn't
     * be read as a picture.
     */
    suspend fun save(context: Context, source: Uri, now: Long = System.currentTimeMillis()): String? =
        withContext(Dispatchers.IO) {
            runCatching {
                val resolver = context.contentResolver
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                resolver.openInputStream(source)?.use { BitmapFactory.decodeStream(it, null, bounds) }
                if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
                val options = BitmapFactory.Options().apply { inSampleSize = sampleSize(bounds.outWidth, bounds.outHeight) }
                val decoded = resolver.openInputStream(source)?.use { BitmapFactory.decodeStream(it, null, options) }
                    ?: return@runCatching null
                // Phone cameras save the picture sideways and note the turn in its EXIF data.
                val rotation = resolver.openInputStream(source)?.use { stream ->
                    when (ExifInterface(stream).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                        ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                        ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                        ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                        else -> 0f
                    }
                } ?: 0f
                val (w, h) = scaledSize(decoded.width, decoded.height)
                val matrix = Matrix().apply {
                    postScale(w.toFloat() / decoded.width, h.toFloat() / decoded.height)
                    postRotate(rotation)
                }
                val upright = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
                val name = newName(now)
                FileOutputStream(File(dir(context), name)).use { out ->
                    upright.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
                }
                if (upright !== decoded) upright.recycle()
                decoded.recycle()
                name
            }.getOrNull()
        }

    /** Loads a saved receipt for showing, shrunk to about [maxEdge] pixels. */
    suspend fun load(context: Context, name: String?, maxEdge: Int): Bitmap? = withContext(Dispatchers.IO) {
        val file = file(context, name) ?: return@withContext null
        runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.path, bounds)
            val options = BitmapFactory.Options().apply { inSampleSize = sampleSize(bounds.outWidth, bounds.outHeight, maxEdge) }
            BitmapFactory.decodeFile(file.path, options)
        }.getOrNull()
    }
}
