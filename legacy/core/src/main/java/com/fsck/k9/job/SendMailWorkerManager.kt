package com.fsck.k9.job

import android.os.Build
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import androidx.work.workDataOf
import java.util.concurrent.TimeUnit
import net.thunderbird.core.android.account.LegacyAccountDto
import net.thunderbird.legacy.logging.Log

/**
 * Schedules the job that keeps the app running while an account's Outbox is sent. Without it the
 * system may freeze the app soon after it is left, with the mail half sent.
 */
class SendMailWorkerManager(private val workManager: WorkManager) {

    /** Call after the send was queued with the controller: the job waits for it. */
    fun scheduleSend(account: LegacyAccountDto) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val request = OneTimeWorkRequestBuilder<SendMailWorker>()
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, INITIAL_BACKOFF_DELAY_SECONDS, TimeUnit.SECONDS)
            .setInputData(workDataOf(SendMailWorker.EXTRA_ACCOUNT_UUID to account.uuid))
            .apply {
                // Before Android 12 this would need a foreground notification.
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                }
            }
            .build()

        try {
            // Replacing only ends the older job's wait, never the send itself, and the new job waits for both.
            workManager.enqueueUniqueWork("$SEND_MAIL_TAG:${account.uuid}", ExistingWorkPolicy.REPLACE, request)
        } catch (e: IllegalStateException) {
            // The send is queued all the same.
            Log.e(e, "Could not schedule the send job")
        }
    }

    private companion object {
        const val SEND_MAIL_TAG = "SendMail"
        const val INITIAL_BACKOFF_DELAY_SECONDS = 30L
    }
}
