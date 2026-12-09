// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.model.connectivity

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * A [ConnectivityRepository] that does not listen to the device: its state only changes when
 * [setOnline] is called. It is used until [ConnectivityRepositoryProvider.init], and by tests and
 * previews.
 *
 * @param online Whether the app starts online.
 */
class ConnectivityRepositoryLocal(online: Boolean = true) : ConnectivityRepository {
  private val _isOnline = MutableStateFlow(online)

  override val isOnline: StateFlow<Boolean> = _isOnline.asStateFlow()

  /** Sets whether the app is online; the readers of [isOnline] see it at once. */
  fun setOnline(online: Boolean) {
    _isOnline.value = online
  }
}
