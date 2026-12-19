package com.dannylombardo.gpstracker.share

import com.dannylombardo.gpstracker.R
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.core.content.FileProvider
import java.io.File

/**
 * Hands a drive picture to Android's share sheet. The picture is saved in the app's cache
 * (only the latest one is kept) and shared through our FileProvider, so the app picked in
 * the share sheet can read that one file and nothing else.
 */
object DriveSharing {
    private const val FOLDER = "shared"

    /** Matches the provider's authority in AndroidManifest.xml. */
    fun authority(context: Context) = "${context.packageName}.files"

    /** Saves [bitmap] as a PNG and returns the share intent for it, with [title] on the share sheet. Does file work: call off the main thread. */
    fun prepare(context: Context, bitmap: Bitmap, name: String, title: String = context.getString(R.string.drv_share_drive)): Intent {
        val folder = File(context.cacheDir, FOLDER).apply { mkdirs() }
        // Old pictures aren't needed once shared; keep the cache from filling up.
        folder.listFiles()?.forEach { it.delete() }
        val file = File(folder, name)
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val uri = FileProvider.getUriForFile(context, authority(context), file)
        val send = Intent(Intent.ACTION_SEND)
            .setType("image/png")
            .putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        // Lets the share sheet show the picture as its preview.
        send.clipData = ClipData.newRawUri(null, uri)
        return Intent.createChooser(send, title).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
}
