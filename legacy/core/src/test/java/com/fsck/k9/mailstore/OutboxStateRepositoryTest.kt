package com.fsck.k9.mailstore

import android.database.sqlite.SQLiteDatabase
import androidx.core.content.contentValuesOf
import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isNull
import com.fsck.k9.K9RobolectricTest
import com.fsck.k9.Preferences
import com.fsck.k9.mail.AuthType
import com.fsck.k9.mail.ConnectionSecurity
import com.fsck.k9.mail.ServerSettings
import net.thunderbird.core.android.account.LegacyAccountDto
import org.junit.After
import org.junit.Test
import org.koin.core.component.inject

class OutboxStateRepositoryTest : K9RobolectricTest() {
    val preferences: Preferences by inject()
    val localStoreProvider: LocalStoreProvider by inject()

    val account: LegacyAccountDto = createAccount()
    val localStore: LocalStore = localStoreProvider.getInstance(account)
    val repository: OutboxStateRepository = localStore.outboxStateRepository

    @After
    fun tearDown() {
        preferences.deleteAccount(account)
    }

    @Test
    fun `setSent keeps that the server accepted the message and clears an earlier reason`() {
        createMessage(FAILED_ID)
        repository.initializeOutboxState(FAILED_ID)
        repository.incrementSendAttempts(FAILED_ID)
        repository.setLastError(FAILED_ID, "Read timed out")

        repository.setSent(FAILED_ID)

        val state = repository.getOutboxState(FAILED_ID)
        assertThat(state.sendState).isEqualTo(SendState.SENT)
        assertThat(state.sendError).isNull()
        assertThat(state.sendErrorTimestamp).isEqualTo(0L)
    }

    @Test
    fun `Send messages gives a failed message a fresh start but keeps a sent one sent`() {
        createMessage(FAILED_ID)
        createMessage(SENT_ID)
        repository.initializeOutboxState(FAILED_ID)
        repository.initializeOutboxState(SENT_ID)
        repository.incrementSendAttempts(FAILED_ID)
        repository.setSendAttemptError(FAILED_ID, "554 5.7.1 Message rejected")
        repository.incrementSendAttempts(SENT_ID)
        repository.setSent(SENT_ID)
        repository.setLastError(SENT_ID, "LocalFolder.open(): Folder not found: Sent (10)")

        repository.resetAll()

        assertThat(repository.getOutboxState(FAILED_ID)).isEqualTo(OutboxState(SendState.READY, 0, null, 0))
        assertThat(repository.getOutboxState(SENT_ID).sendState).isEqualTo(SendState.SENT)
    }

    private fun createMessage(id: Long) {
        dbOperation { db ->
            db.insertOrThrow(
                "messages",
                null,
                contentValuesOf("id" to id, "folder_id" to 1L, "uid" to "outbox-$id"),
            )
        }
    }

    private fun dbOperation(action: (SQLiteDatabase) -> Unit) = localStore.database.execute(false, action)

    private fun createAccount(): LegacyAccountDto {
        // As in K9BackendFolderTest: gets Preferences into a state where it's safe to call newAccount()
        preferences.clearAccounts()
        return preferences.newAccount().apply {
            incomingServerSettings = SERVER_SETTINGS
            outgoingServerSettings = SERVER_SETTINGS
        }
    }

    companion object {
        const val FAILED_ID = 1L
        const val SENT_ID = 2L

        private val SERVER_SETTINGS = ServerSettings(
            type = "irrelevant",
            host = "irrelevant",
            port = 993,
            connectionSecurity = ConnectionSecurity.SSL_TLS_REQUIRED,
            authenticationType = AuthType.PLAIN,
            username = "username",
            password = null,
            clientCertificateAlias = null,
        )
    }
}
