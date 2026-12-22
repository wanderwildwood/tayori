package com.fsck.k9.job

import android.content.Context
import androidx.work.Worker
import androidx.work.WorkerParameters
import com.fsck.k9.Preferences
import com.fsck.k9.controller.MessagingController
import net.thunderbird.legacy.logging.Log

/** Keeps the app running until the controller is done sending an account's Outbox. */
// IMPORTANT: Update K9WorkerFactory when moving this class and the FQCN no longer starts with "com.fsck.k9".
class SendMailWorker(
    private val messagingController: MessagingController,
    private val preferences: Preferences,
    context: Context,
    parameters: WorkerParameters,
) : Worker(context, parameters) {

    override fun doWork(): Result {
        val accountUuid = requireNotNull(inputData.getString(EXTRA_ACCOUNT_UUID))

        val account = preferences.getAccount(accountUuid)
        if (account == null) {
            Log.d("Account %s is gone. Nothing to send.", accountUuid)
            return Result.success()
        }

        val isDone = messagingController.finishPendingSends(account) { isStopped }

        return if (isDone || runAttemptCount >= MAX_RETRIES) Result.success() else Result.retry()
    }

    companion object {
        const val EXTRA_ACCOUNT_UUID = "accountUuid"
        private const val MAX_RETRIES = 3
    }
}
