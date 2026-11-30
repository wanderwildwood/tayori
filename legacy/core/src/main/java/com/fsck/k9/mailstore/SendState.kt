package com.fsck.k9.mailstore

enum class SendState(val databaseName: String) {
    READY("ready"),
    RETRIES_EXCEEDED("retries_exceeded"),
    ERROR("error"),

    /**
     * The mail server has accepted the message, so it counts as sent and is never sent again: only
     * filing it in the Sent folder (or taking it out of the Outbox) is still to be done.
     */
    SENT("sent"),
    ;

    companion object {
        @JvmStatic
        fun fromDatabaseName(databaseName: String): SendState {
            return entries.firstOrNull { it.databaseName == databaseName }
                ?: throw IllegalArgumentException("Unknown value: $databaseName")
        }
    }
}
