package com.fsck.k9.controller

/**
 * Which accounts have a send waiting or running on the controller's thread, so a job can keep the
 * app awake until it is over instead of starting another one next to it.
 */
internal class OutboxSendTracker {
    private val lock = Object()
    private val unfinishedSends = mutableMapOf<String, Int>()
    private val endedOnline = mutableMapOf<String, Boolean>()

    fun onQueued(accountUuid: String) {
        synchronized(lock) {
            unfinishedSends[accountUuid] = (unfinishedSends[accountUuid] ?: 0) + 1
        }
    }

    fun onFinished(accountUuid: String, isOnline: Boolean) {
        synchronized(lock) {
            val left = (unfinishedSends[accountUuid] ?: 0) - 1
            if (left > 0) unfinishedSends[accountUuid] = left else unfinishedSends.remove(accountUuid)
            endedOnline[accountUuid] = isOnline
            lock.notifyAll()
        }
    }

    /**
     * True when nothing is queued and the last try cannot have reached the server: the app was
     * restarted since, or the phone had no network. A try that failed online is left alone, its
     * reason is in the Outbox and it has its own limit of tries.
     */
    fun needsSend(accountUuid: String): Boolean = synchronized(lock) {
        accountUuid !in unfinishedSends && endedOnline[accountUuid] != true
    }

    /** Blocks until the account has no send waiting or running, or until [isStopped]. */
    fun awaitFinished(accountUuid: String, isStopped: () -> Boolean) {
        synchronized(lock) {
            while (accountUuid in unfinishedSends && !isStopped()) {
                lock.wait(STOP_CHECK_INTERVAL_MS)
            }
        }
    }

    private companion object {
        const val STOP_CHECK_INTERVAL_MS = 1000L
    }
}
