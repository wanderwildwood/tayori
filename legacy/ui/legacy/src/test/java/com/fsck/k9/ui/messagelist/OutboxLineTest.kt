package com.fsck.k9.ui.messagelist

import com.fsck.k9.mailstore.OutboxState
import com.fsck.k9.mailstore.OutboxStateRepository
import com.fsck.k9.mailstore.SendState
import com.fsck.k9.ui.R
import kotlin.test.Test
import kotlin.test.assertEquals

class OutboxLineTest {
    @Test
    fun `a message the server accepted but not yet filed says it was sent`() {
        assertEquals(
            OutboxLine(R.string.outbox_sent_not_filed),
            OutboxLine.of(OutboxState(SendState.SENT, 1, null, 0)),
        )
    }

    @Test
    fun `a sent message whose filing failed still says it was sent, not why it was not`() {
        assertEquals(
            OutboxLine(R.string.outbox_sent_not_filed),
            OutboxLine.of(OutboxState(SendState.SENT, 1, "LocalFolder.open(): Folder not found: Sent (10)", 1000L)),
        )
    }

    @Test
    fun `a message not yet tried is waiting to send`() {
        assertEquals(OutboxLine(R.string.outbox_waiting), OutboxLine.of(OutboxState(SendState.READY, 0, null, 0)))
    }

    @Test
    fun `a failed try says why`() {
        assertEquals(
            OutboxLine(R.string.outbox_not_sent, "554 5.7.1 Message rejected"),
            OutboxLine.of(OutboxState(SendState.ERROR, 1, "554 5.7.1 Message rejected", 1000L)),
        )
        assertEquals(
            OutboxLine(R.string.outbox_not_sent_timeout),
            OutboxLine.of(OutboxState(SendState.READY, 1, "Read timed out", 1000L)),
        )
        assertEquals(
            OutboxLine(R.string.outbox_not_sent_no_reason),
            OutboxLine.of(OutboxState(SendState.RETRIES_EXCEEDED, 5, null, 1000L)),
        )
    }

    @Test
    fun `a message handed over whole before the connection was lost may have arrived`() {
        assertEquals(
            OutboxLine(R.string.outbox_may_have_arrived),
            OutboxLine.of(OutboxState(SendState.ERROR, 1, OutboxStateRepository.MAY_HAVE_BEEN_SENT, 1000L)),
        )
    }
}
