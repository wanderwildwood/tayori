package com.fsck.k9.job

import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequest
import androidx.work.WorkManager
import assertk.assertThat
import assertk.assertions.isEqualTo
import net.thunderbird.core.android.account.LegacyAccountDto
import net.thunderbird.core.android.testing.RobolectricTest
import org.junit.Test
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify

class SendMailWorkerManagerTest : RobolectricTest() {
    private val workManager = mock<WorkManager>()

    @Test
    fun `one job per account, only with a network`() {
        val account = LegacyAccountDto(uuid = "00000000-0000-4000-0000-000000000000")

        SendMailWorkerManager(workManager).scheduleSend(account)

        val request = argumentCaptor<OneTimeWorkRequest>()
        verify(workManager).enqueueUniqueWork(
            eq("SendMail:00000000-0000-4000-0000-000000000000"),
            eq(ExistingWorkPolicy.REPLACE),
            request.capture(),
        )
        val workSpec = request.firstValue.workSpec
        assertThat(workSpec.constraints.requiredNetworkType).isEqualTo(NetworkType.CONNECTED)
        assertThat(workSpec.input.getString(SendMailWorker.EXTRA_ACCOUNT_UUID)).isEqualTo("00000000-0000-4000-0000-000000000000")
    }
}
