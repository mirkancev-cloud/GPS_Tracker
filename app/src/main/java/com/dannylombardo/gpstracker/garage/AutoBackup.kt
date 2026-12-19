package com.dannylombardo.gpstracker.garage

import com.dannylombardo.gpstracker.data.Words
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.edit
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.dannylombardo.gpstracker.R
import com.dannylombardo.gpstracker.tracking.Permissions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.LocalDateTime
import java.util.concurrent.TimeUnit

/**
 * Automatic weekly backup: once you pick a folder (on the phone, an SD card, or a cloud
 * drive's folder such as Google Drive), a backup in the usual [Backup] format is saved there
 * every week, and only the newest [AutoBackupPlan.KEEP] automatic ones are kept.
 *
 * Android's WorkManager runs the weekly job, so it survives restarts and runs when the phone
 * isn't low on battery. If the folder can't be reached any more (deleted, SD card removed,
 * access taken away), the Data page says so and one notification asks you to pick it again.
 */
object AutoBackup {
    private const val TAG = "AutoBackup"
    private const val FILE = "auto_backup"
    private const val KEY_FOLDER = "folder_uri"
    private const val KEY_FOLDER_NAME = "folder_name"
    private const val KEY_LAST_AT = "last_backup_at"
    private const val KEY_PROBLEM = "problem"
    private const val KEY_PROBLEM_NOTIFIED = "problem_notified"

    private const val WORK_NAME = "weekly-backup"
    private const val CHANNEL = "backup"
    private const val NOTIFICATION_ID = 7_900

    private const val FOLDER_GONE = "Can't reach the backup folder. It may have been deleted or its storage removed. Pick a folder again."

    /** What the Data page shows. [folderUri] is null while automatic backup is off. */
    data class Status(
        val folderUri: String? = null,
        val folderName: String? = null,
        val lastBackupAt: Long? = null,
        /** Why the last automatic backup didn't happen, until the next one works. */
        val problem: String? = null,
    ) {
        val isOn: Boolean get() = folderUri != null
    }

    /** How one run went, with a line to show the user. */
    sealed interface Outcome {
        val message: String

        data class Saved(val drives: Int, val fillUps: Int) : Outcome {
            override val message get() = Words.get("lg_backup_saved", drives, fillUps)
        }

        data object NoFolder : Outcome {
            override val message get() = Words.get("lg_backup_no_folder")
        }

        /** The folder is gone or access to it was lost: trying again won't help until a new one is picked. */
        data object FolderGone : Outcome {
            override val message get() = FOLDER_GONE
        }

        /** Something that may work next time (a full disk, a provider hiccup). */
        data class Failed(override val message: String) : Outcome
    }

    private val status = MutableStateFlow(Status())
    @Volatile
    private var loaded = false
    private val runLock = Mutex()

    private fun prefs(context: Context) = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    /** The current state, kept up to date as backups run (in the app or from the weekly job). */
    fun observe(context: Context): StateFlow<Status> {
        if (!loaded) {
            loaded = true
            status.value = read(context)
        }
        return status.asStateFlow()
    }

    private fun read(context: Context): Status {
        val p = prefs(context)
        return Status(
            folderUri = p.getString(KEY_FOLDER, null),
            folderName = p.getString(KEY_FOLDER_NAME, null),
            lastBackupAt = p.getLong(KEY_LAST_AT, -1).takeIf { it > 0 },
            problem = p.getString(KEY_PROBLEM, null),
        )
    }

    private fun publish(context: Context) {
        status.value = read(context)
    }

    /**
     * Uses the folder picked with ACTION_OPEN_DOCUMENT_TREE: keeps access to it across
     * restarts, then makes sure the weekly job is scheduled. Throws if access can't be kept.
     */
    suspend fun chooseFolder(context: Context, treeUri: Uri) = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        try {
            resolver.takePersistableUriPermission(treeUri, flags)
        } catch (e: SecurityException) {
            throw IllegalStateException(Words.get("lg_backup_folder_refused"), e)
        }
        val previous = prefs(context).getString(KEY_FOLDER, null)
        if (previous != null && previous != treeUri.toString()) releaseQuietly(context, Uri.parse(previous))
        prefs(context).edit {
            putString(KEY_FOLDER, treeUri.toString())
            putString(KEY_FOLDER_NAME, folderName(context, treeUri))
            remove(KEY_PROBLEM)
            remove(KEY_PROBLEM_NOTIFIED)
        }
        publish(context)
        schedule(context, ExistingPeriodicWorkPolicy.UPDATE)
    }

    /** Stops the weekly job and lets go of the folder. Backups already saved stay where they are. */
    fun turnOff(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
        prefs(context).getString(KEY_FOLDER, null)?.let { releaseQuietly(context, Uri.parse(it)) }
        prefs(context).edit { clear() }
        NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)
        publish(context)
    }

    /** Puts the weekly job back if it went missing; does nothing when it's off or already scheduled. */
    fun ensureScheduled(context: Context) {
        if (prefs(context).getString(KEY_FOLDER, null) == null) return
        schedule(context, ExistingPeriodicWorkPolicy.KEEP)
    }

    private fun schedule(context: Context, policy: ExistingPeriodicWorkPolicy) {
        val request = PeriodicWorkRequestBuilder<AutoBackupWorker>(7, TimeUnit.DAYS)
            .setConstraints(
                Constraints.Builder()
                    .setRequiresBatteryNotLow(true)
                    .setRequiresStorageNotLow(true)
                    .build(),
            )
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(WORK_NAME, policy, request)
    }

    /**
     * Saves a dated backup in the folder and deletes the oldest automatic ones beyond
     * [AutoBackupPlan.KEEP]. [fromSchedule] runs (nobody watching) post a notification
     * the first time the folder can't be reached.
     */
    suspend fun runNow(context: Context, fromSchedule: Boolean = false): Outcome = runLock.withLock {
        val outcome = withContext(Dispatchers.IO) { writeBackup(context) }
        prefs(context).edit {
            when (outcome) {
                is Outcome.Saved -> {
                    putLong(KEY_LAST_AT, System.currentTimeMillis())
                    remove(KEY_PROBLEM)
                    remove(KEY_PROBLEM_NOTIFIED)
                }
                Outcome.FolderGone, is Outcome.Failed -> putString(KEY_PROBLEM, outcome.message)
                Outcome.NoFolder -> Unit
            }
        }
        if (outcome is Outcome.Saved) NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)
        if (fromSchedule && outcome == Outcome.FolderGone && !prefs(context).getBoolean(KEY_PROBLEM_NOTIFIED, false)) {
            notifyFolderGone(context)
            prefs(context).edit { putBoolean(KEY_PROBLEM_NOTIFIED, true) }
        }
        publish(context)
        outcome
    }

    private suspend fun writeBackup(context: Context): Outcome {
        val tree = prefs(context).getString(KEY_FOLDER, null)?.let(Uri::parse) ?: return Outcome.NoFolder
        val resolver = context.contentResolver
        val stillAllowed = resolver.persistedUriPermissions.any { it.uri == tree && it.isWritePermission }
        if (!stillAllowed) return Outcome.FolderGone

        val folder = try {
            DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        } catch (e: IllegalArgumentException) {
            return Outcome.FolderGone
        }
        val name = AutoBackupPlan.fileName(LocalDateTime.now())
        val file = try {
            DocumentsContract.createDocument(resolver, folder, "application/json", name)
        } catch (e: Exception) {
            // The provider throws when the folder no longer exists or the storage was removed.
            Log.w(TAG, "Couldn't create the backup file", e)
            null
        } ?: return Outcome.FolderGone

        val result = try {
            Backup.write(context, file)
        } catch (e: Exception) {
            Log.w(TAG, "Automatic backup failed", e)
            // Don't leave a half-written file that looks like a good backup.
            runCatching { DocumentsContract.deleteDocument(resolver, file) }
            return Outcome.Failed(Words.get("lg_backup_failed", e.message ?: Words.get("lg_unknown_error")))
        }
        deleteOldBackups(context, tree)
        return Outcome.Saved(result.drives, result.fillUps)
    }

    /** Deletes the automatic backups past the newest few. A failure here is harmless, so it's only logged. */
    private fun deleteOldBackups(context: Context, tree: Uri) {
        val resolver = context.contentResolver
        try {
            val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
            val files = mutableMapOf<String, String>()
            resolver.query(
                children,
                arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME),
                null,
                null,
                null,
            )?.use { c ->
                while (c.moveToNext()) {
                    val id = c.getString(0) ?: continue
                    val name = c.getString(1) ?: continue
                    files[name] = id
                }
            }
            for (name in AutoBackupPlan.toDelete(files.keys.toList())) {
                val id = files[name] ?: continue
                DocumentsContract.deleteDocument(resolver, DocumentsContract.buildDocumentUriUsingTree(tree, id))
            }
        } catch (e: Exception) {
            Log.w(TAG, "Couldn't tidy old automatic backups", e)
        }
    }

    /** The folder's name as the user knows it, for the Data page. */
    private fun folderName(context: Context, tree: Uri): String? = try {
        val folder = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        context.contentResolver.query(folder, arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)
            ?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
    } catch (e: Exception) {
        null
    }

    private fun releaseQuietly(context: Context, uri: Uri) {
        try {
            context.contentResolver.releasePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
            )
        } catch (e: SecurityException) {
            // Already gone; nothing to let go of.
        }
    }

    @SuppressLint("MissingPermission")
    private fun notifyFolderGone(context: Context) {
        if (!Permissions.hasNotifications(context)) return
        val manager = context.getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(CHANNEL) == null) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL, Words.get("lg_backup_channel"), NotificationManager.IMPORTANCE_DEFAULT).apply {
                    description = Words.get("lg_backup_channel_detail")
                },
            )
        }
        val open = PendingIntent.getActivity(
            context,
            NOTIFICATION_ID,
            GarageIntents.openData(context),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_car)
            .setContentTitle(Words.get("lg_backup_failed_title"))
            .setContentText(FOLDER_GONE)
            .setStyle(NotificationCompat.BigTextStyle().bigText(FOLDER_GONE))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
    }
}
