// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.model.connectivity

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.stateIn

/**
 * [ConnectivityRepository] backed by the [ConnectivityManager] of the device.
 *
 * It listens to the default network, the one the app uses, while someone collects [isOnline], and
 * stops listening [STOP_TIMEOUT_MS] after the last collector left (for example when the app goes
 * to the background).
 *
 * A network counts as online only once Android validated that it reaches the internet: a Wi-Fi
 * behind a login page is offline. On a network that blocks the validation check of Android, the
 * app therefore stays offline.
 *
 * @param context Any context; only its application context is kept.
 * @param scope The scope that shares [isOnline]; it must live as long as the app.
 */
class ConnectivityRepositoryAndroid(context: Context, scope: CoroutineScope) :
    ConnectivityRepository {

  private val connectivityManager: ConnectivityManager =
      context.applicationContext.getSystemService(ConnectivityManager::class.java)

  override val isOnline: StateFlow<Boolean> =
      callbackFlow {
            val callback =
                object : ConnectivityManager.NetworkCallback() {
                  override fun onCapabilitiesChanged(
                      network: Network,
                      networkCapabilities: NetworkCapabilities,
                  ) {
                    trySend(networkCapabilities.reachesInternet())
                  }

                  override fun onLost(network: Network) {
                    trySend(false)
                  }
                }
            // Without any network the callback is never called: start from the current state.
            trySend(isOnlineNow())
            connectivityManager.registerDefaultNetworkCallback(callback)
            awaitClose { connectivityManager.unregisterNetworkCallback(callback) }
          }
          .distinctUntilChanged()
          .stateIn(scope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), isOnlineNow())

  /** Whether the current default network reaches the internet. */
  private fun isOnlineNow(): Boolean {
    val network = connectivityManager.activeNetwork ?: return false
    return connectivityManager.getNetworkCapabilities(network)?.reachesInternet() ?: false
  }

  companion object {
    /** How long the network is still listened to after the last collector of [isOnline] left. */
    const val STOP_TIMEOUT_MS = 5_000L
  }
}

/**
 * Whether a network with these capabilities reaches the internet: it says so, and Android checked
 * it.
 */
internal fun NetworkCapabilities.reachesInternet(): Boolean =
    hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
        hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
