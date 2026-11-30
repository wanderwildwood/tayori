package com.fsck.k9.ui.messagelist

import androidx.annotation.StringRes
import com.fsck.k9.mailstore.OutboxState
import com.fsck.k9.mailstore.SendState
import com.fsck.k9.ui.R

/**
 * The line an Outbox message shows in place of its preview: the string, and the server's own reason
 * when the string has a place for it.
 */
internal data class OutboxLine(@StringRes val text: Int, val reason: String? = null) {
    companion object {
        fun of(state: OutboxState): OutboxLine {
            // Accepted by the server, so it was sent: only filing it in the Sent folder is still to do.
            if (state.sendState == SendState.SENT) return OutboxLine(R.string.outbox_sent_not_filed)

            val reason = state.sendError?.trim()?.takeIf { it.isNotEmpty() }
            val failed = state.sendErrorTimestamp > 0 || state.sendState != SendState.READY
            return when {
                !failed -> OutboxLine(R.string.outbox_waiting)
                reason != null -> NotSentReason.of(reason)?.let { OutboxLine(it.text) }
                    ?: OutboxLine(R.string.outbox_not_sent, reason)
                else -> OutboxLine(R.string.outbox_not_sent_no_reason)
            }
        }
    }
}
