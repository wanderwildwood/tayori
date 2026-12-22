package com.fsck.k9.controller

/**
 * Which accounts have a send waiting or running on the controller's thread, so a job can keep the
 * app awake until it is over instead of starting another one next to it.
 */
internal class OutboxSendTracker {
    private val lock = Object()
    private val unfinishedSends = mutableMapOf<String, Int>()
    private val connectionFailed = mutableMapOf<String, Boolean>()

    fun onQueued(accountUuid: String) {
        synchronized(lock) {
            unfinishedSends[accountUuid] = (unfinishedSends[accountUuid] ?: 0) + 1
        }
    }

    /**
     * [connectionFailed]: the send left a message ready because its connection failed. That comes from
     * the send itself, not from the network at its end: the phone may be on another network by then.
     */
    fun onFinished(accountUuid: String, connectionFailed: Boolean) {
        synchronized(lock) {
            val left = (unfinishedSends[accountUuid] ?: 0) - 1
            if (left > 0) unfinishedSends[accountUuid] = left else unfinishedSends.remove(accountUuid)
            this.connectionFailed[accountUuid] = connectionFailed
            lock.notifyAll()
        }
    }

    /**
     * True when nothing is queued and there may be something left to send: the app was restarted
     * since the last try, or that try lost its connection before the server can have had a whole
     * message. A try that failed for any other reason is left alone, its reason is in the Outbox.
     */
    fun needsSend(accountUuid: String): Boolean = synchronized(lock) {
        accountUuid !in unfinishedSends && connectionFailed[accountUuid] != false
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
