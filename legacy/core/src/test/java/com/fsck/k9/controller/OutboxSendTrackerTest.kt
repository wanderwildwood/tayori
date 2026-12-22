package com.fsck.k9.controller

import assertk.assertThat
import assertk.assertions.isFalse
import assertk.assertions.isTrue
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import org.junit.Test

class OutboxSendTrackerTest {
    private val tracker = OutboxSendTracker()

    @Test
    fun aFreshStartNeedsASend() {
        assertThat(tracker.needsSend(ACCOUNT)).isTrue()
    }

    @Test
    fun aQueuedSendIsNotJoinedByAnother() {
        tracker.onQueued(ACCOUNT)

        assertThat(tracker.needsSend(ACCOUNT)).isFalse()
        assertThat(tracker.needsSend("other-account")).isTrue()
    }

    @Test
    fun aSendThatReachedTheServerIsNotRepeated() {
        tracker.onQueued(ACCOUNT)
        tracker.onFinished(ACCOUNT, connectionFailed = false)

        assertThat(tracker.needsSend(ACCOUNT)).isFalse()
    }

    @Test
    fun aSendThatLostItsConnectionIsNeededAgain() {
        tracker.onQueued(ACCOUNT)
        tracker.onFinished(ACCOUNT, connectionFailed = true)

        assertThat(tracker.needsSend(ACCOUNT)).isTrue()
    }

    @Test
    fun aLaterSendThatReachedTheServerSettlesIt() {
        tracker.onQueued(ACCOUNT)
        tracker.onFinished(ACCOUNT, connectionFailed = true)
        tracker.onQueued(ACCOUNT)
        tracker.onFinished(ACCOUNT, connectionFailed = false)

        assertThat(tracker.needsSend(ACCOUNT)).isFalse()
    }

    @Test
    fun waitingLastsUntilEveryQueuedSendIsOver() {
        tracker.onQueued(ACCOUNT)
        tracker.onQueued(ACCOUNT)
        val waiter = thread(isDaemon = true) { tracker.awaitFinished(ACCOUNT) { false } }

        tracker.onFinished(ACCOUNT, connectionFailed = false)
        waiter.join(SHORT_WAIT_MS)
        assertThat(waiter.isAlive).isTrue()

        tracker.onFinished(ACCOUNT, connectionFailed = false)
        waiter.join(TimeUnit.SECONDS.toMillis(5))
        assertThat(waiter.isAlive).isFalse()
    }

    @Test
    fun waitingEndsWhenTheJobIsStopped() {
        tracker.onQueued(ACCOUNT)

        tracker.awaitFinished(ACCOUNT) { true }

        assertThat(tracker.needsSend(ACCOUNT)).isFalse()
    }

    private companion object {
        const val ACCOUNT = "ada-account"
        const val SHORT_WAIT_MS = 200L
    }
}
