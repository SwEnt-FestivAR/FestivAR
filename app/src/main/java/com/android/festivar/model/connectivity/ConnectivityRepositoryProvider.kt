// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.model.connectivity

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Provides a single instance of the [ConnectivityRepository] in the app, so that every screen and
 * view model shares the same state. `repository` is mutable for testing purposes.
 */
object ConnectivityRepositoryProvider {

  // @Volatile: the repository can be set on one thread (for example a test) and read on another.
  @Volatile private var android: ConnectivityRepository? = null
  @Volatile private var override: ConnectivityRepository? = null

  /**
   * Builds the repository that listens to the network of the device. MainActivity calls it before
   * showing any screen; the next calls do nothing.
   */
  @Synchronized
  fun init(context: Context) {
    if (android == null) {
      android =
          ConnectivityRepositoryAndroid(
              context,
              CoroutineScope(SupervisorJob() + Dispatchers.Default),
          )
    }
  }

  /**
   * The repository in use: the one that was set, else the one built by [init], else one that is
   * always online (for example in a test that does not care about the network).
   */
  var repository: ConnectivityRepository
    get() = override ?: android ?: AlwaysOnline
    set(value) {
      override = value
    }

  /** Forgets the repository that was set. Tests call it to undo an assignment. */
  fun reset() {
    override = null
  }
}

/**
 * A [ConnectivityRepository] that is always online, used until
 * [ConnectivityRepositoryProvider.init].
 */
private object AlwaysOnline : ConnectivityRepository {
  override val isOnline: StateFlow<Boolean> = MutableStateFlow(true)
}
