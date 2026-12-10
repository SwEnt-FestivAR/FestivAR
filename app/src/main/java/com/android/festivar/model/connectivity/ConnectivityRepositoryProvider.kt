// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.model.connectivity

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/**
 * Provides a single instance of the [ConnectivityRepository] in the app, so that every screen and
 * view model shares the same state. `repository` is mutable for testing purposes.
 *
 * Unlike the other providers, it cannot build its repository by itself: the Android one needs a
 * [Context], so MainActivity builds it with [init]. Until then, it uses a
 * [ConnectivityRepositoryLocal] that is always online.
 */
object ConnectivityRepositoryProvider {

  // @Volatile: the repository can be set on one thread (for example a test) and read on another
  // (the main thread). It makes a write visible to every thread right away, so no thread keeps
  // using a stale repository.
  @Volatile private var androidRepository: ConnectivityRepository? = null
  @Volatile private var override: ConnectivityRepository? = null
  private val local: ConnectivityRepository = ConnectivityRepositoryLocal()

  /**
   * Builds the repository that listens to the network of the device. MainActivity calls it before
   * showing any screen; the next calls do nothing.
   */
  @Synchronized
  fun init(context: Context) {
    if (androidRepository == null) {
      androidRepository =
          ConnectivityRepositoryAndroid(
              context,
              CoroutineScope(SupervisorJob() + Dispatchers.Default),
          )
    }
  }

  /**
   * The repository in use: the one that was set, else the one built by [init], else the local one,
   * always online (for example in a test that does not care about the network).
   */
  var repository: ConnectivityRepository
    get() = override ?: androidRepository ?: local
    set(value) {
      override = value
    }

  /**
   * Goes back to the repository built by [init] (or the local one). Tests call it to undo an
   * assignment.
   */
  fun reset() {
    override = null
  }
}
