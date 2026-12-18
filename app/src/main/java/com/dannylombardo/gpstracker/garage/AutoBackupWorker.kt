package com.dannylombardo.gpstracker.garage

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters

/** The weekly job behind [AutoBackup]: saves one backup to the picked folder. */
class AutoBackupWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result =
        when (AutoBackup.runNow(applicationContext, fromSchedule = true)) {
            is AutoBackup.Outcome.Saved, AutoBackup.Outcome.NoFolder -> Result.success()
            // Retrying won't bring the folder back; the weekly schedule carries on regardless,
            // so once a folder is picked again (or the SD card is back) backups resume.
            AutoBackup.Outcome.FolderGone -> Result.failure()
            // A passing problem: try again later today, a few times, before waiting for next week.
            is AutoBackup.Outcome.Failed -> if (runAttemptCount < MAX_RETRIES) Result.retry() else Result.failure()
        }

    private companion object {
        const val MAX_RETRIES = 3
    }
}
