package net.thunderbird.core.android.network

import android.content.Context
import android.net.ConnectivityManager.NetworkCallback
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Build
import assertk.assertThat
import assertk.assertions.isFalse
import assertk.assertions.isTrue
import net.thunderbird.core.logging.testing.TestLogger
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowNetworkCapabilities
import android.net.ConnectivityManager as SystemConnectivityManager

@RunWith(RobolectricTestRunner::class)
@Config(minSdk = Build.VERSION_CODES.S, maxSdk = Build.VERSION_CODES.S)
class ConnectivityManagerApi24Test {
    private val systemConnectivityManager = RuntimeEnvironment.getApplication()
        .getSystemService(Context.CONNECTIVITY_SERVICE) as SystemConnectivityManager
    private val testSubject = ConnectivityManagerApi24(systemConnectivityManager, TestLogger())
    private lateinit var network: Network

    @Before
    fun setUp() {
        network = requireNotNull(systemConnectivityManager.activeNetwork)
        val capabilities = ShadowNetworkCapabilities.newInstance()
        shadowOf(capabilities).addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        shadowOf(systemConnectivityManager).setNetworkCapabilities(network, capabilities)
    }

    @Test
    fun `callbacks decide while running`() {
        testSubject.start()

        networkCallback().onLost(network)

        assertThat(testSubject.isNetworkAvailable()).isFalse()
    }

    @Test
    fun `the last callback is forgotten when stopped`() {
        testSubject.start()
        networkCallback().onLost(network)

        testSubject.stop()

        assertThat(testSubject.isNetworkAvailable()).isTrue()
    }

    @Test
    fun `a callback arriving after stop is ignored`() {
        testSubject.start()
        val callback = networkCallback()
        testSubject.stop()

        callback.onLost(network)

        assertThat(testSubject.isNetworkAvailable()).isTrue()
    }

    private fun networkCallback(): NetworkCallback =
        shadowOf(systemConnectivityManager).networkCallbacks.single()
}
