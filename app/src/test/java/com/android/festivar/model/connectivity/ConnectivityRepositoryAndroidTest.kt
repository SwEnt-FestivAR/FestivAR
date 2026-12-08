// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.model.connectivity

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.ProducerScope
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowNetworkCapabilities

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class ConnectivityRepositoryAndroidTest {

  private lateinit var context: Context
  private lateinit var connectivityManager: ConnectivityManager
  private lateinit var network: Network

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    connectivityManager = context.getSystemService(ConnectivityManager::class.java)
    network = connectivityManager.activeNetwork!!
  }

  /** Capabilities of a network that has [capabilities]. */
  private fun capabilities(vararg capabilities: Int): NetworkCapabilities =
      ShadowNetworkCapabilities.newInstance().also { caps ->
        capabilities.forEach { shadowOf(caps).addCapability(it) }
      }

  private fun validated() =
      capabilities(
          NetworkCapabilities.NET_CAPABILITY_INTERNET,
          NetworkCapabilities.NET_CAPABILITY_VALIDATED,
      )

  /** Makes the current default network have [caps]. */
  private fun setDefaultNetwork(caps: NetworkCapabilities) {
    shadowOf(connectivityManager).setNetworkCapabilities(network, caps)
  }

  /** Collects [ConnectivityRepository.isOnline] in the background, as a screen would. */
  private fun TestScope.listen(repository: ConnectivityRepository) {
    backgroundScope.launch { repository.isOnline.collect() }
    runCurrent()
  }

  private fun registeredCallback(): ConnectivityManager.NetworkCallback =
      shadowOf(connectivityManager).networkCallbacks.single()

  /** Breaks if a validated default network is not reported as online when the app starts. */
  @Test
  fun startsOnlineWhenTheDefaultNetworkReachesTheInternet() = runTest {
    setDefaultNetwork(validated())

    val repository = ConnectivityRepositoryAndroid(context, backgroundScope)

    assertTrue(repository.isOnline.value)
  }

  /** Breaks if the app starts online while the device has no network at all. */
  @Test
  fun startsOfflineWithoutAnyNetwork() = runTest {
    shadowOf(connectivityManager).setDefaultNetworkActive(false)

    val repository = ConnectivityRepositoryAndroid(context, backgroundScope)

    assertFalse(repository.isOnline.value)
  }

  /** Breaks if the app starts online on a network whose capabilities Android does not know. */
  @Test
  fun startsOfflineWhenTheCapabilitiesAreUnknown() = runTest {
    shadowOf(connectivityManager).setNetworkCapabilities(network, null)

    val repository = ConnectivityRepositoryAndroid(context, backgroundScope)

    assertFalse(repository.isOnline.value)
  }

  /**
   * Breaks if a network that Android did not validate (e.g. behind a login page) counts as online.
   */
  @Test
  fun aNetworkThatIsNotValidatedIsOffline() = runTest {
    setDefaultNetwork(capabilities(NetworkCapabilities.NET_CAPABILITY_INTERNET))

    val repository = ConnectivityRepositoryAndroid(context, backgroundScope)
    listen(repository)

    assertFalse(repository.isOnline.value)
  }

  /** Breaks if the state does not follow the network when it is lost and when it comes back. */
  @Test
  fun followsTheNetworkWhenItIsLostAndComesBack() = runTest {
    setDefaultNetwork(validated())
    val repository = ConnectivityRepositoryAndroid(context, backgroundScope)
    listen(repository)

    registeredCallback().onLost(network)
    runCurrent()
    assertFalse(repository.isOnline.value)

    registeredCallback().onCapabilitiesChanged(network, validated())
    runCurrent()
    assertTrue(repository.isOnline.value)
  }

  /** Breaks if the repository keeps listening to the network once no screen collects it. */
  @Test
  fun stopsListeningAfterTheLastCollectorLeft() = runTest {
    setDefaultNetwork(validated())
    val repository = ConnectivityRepositoryAndroid(context, backgroundScope)
    val collector = backgroundScope.launch { repository.isOnline.collect() }
    runCurrent()
    assertEquals(1, shadowOf(connectivityManager).networkCallbacks.size)

    collector.cancel()
    advanceTimeBy(ConnectivityRepositoryAndroid.STOP_TIMEOUT_MS + 1)
    runCurrent()

    assertTrue(shadowOf(connectivityManager).networkCallbacks.isEmpty())
  }

  /**
   * Breaks if a collector that comes back reads the state left by the previous one, not the current
   * one.
   */
  @Test
  fun readsTheCurrentStateWhenListeningAgain() = runTest {
    setDefaultNetwork(validated())
    val repository = ConnectivityRepositoryAndroid(context, backgroundScope)
    val collector = backgroundScope.launch { repository.isOnline.collect() }
    runCurrent()
    collector.cancel()
    advanceTimeBy(ConnectivityRepositoryAndroid.STOP_TIMEOUT_MS + 1)
    runCurrent()

    shadowOf(connectivityManager).setDefaultNetworkActive(false)
    listen(repository)

    assertFalse(repository.isOnline.value)
  }

  /**
   * Breaks if the callback stays registered when the listening ends while it is being registered.
   */
  @Test
  fun stopsListeningWhenItEndsWhileRegistering() = runTest {
    val manager = mockk<ConnectivityManager>(relaxed = true)
    every { manager.activeNetwork } returns null
    every { manager.registerDefaultNetworkCallback(any()) } answers
        {
          // The flow of the callback, the only thing the callback keeps.
          val flow =
              firstArg<Any>().javaClass.declaredFields.single {
                ProducerScope::class.java.isAssignableFrom(it.type)
              }
          flow.isAccessible = true
          (flow.get(firstArg()) as ProducerScope<*>).close()
        }
    val appContext =
        mockk<Context> {
          every { getSystemService(ConnectivityManager::class.java) } returns manager
        }
    val context = mockk<Context> { every { applicationContext } returns appContext }

    listen(ConnectivityRepositoryAndroid(context, backgroundScope))

    verify { manager.unregisterNetworkCallback(any<ConnectivityManager.NetworkCallback>()) }
  }
}
