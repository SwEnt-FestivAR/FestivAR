// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.model.connectivity

import kotlinx.coroutines.flow.MutableStateFlow

/**
 * A [ConnectivityRepository] that does not listen to the device: its state only changes when
 * [isOnline] is set by hand. It is used until [ConnectivityRepositoryProvider.init], and by tests and
 * previews.
 *
 * @param online Whether the app starts online.
 */
class ConnectivityRepositoryLocal(online: Boolean = true) : ConnectivityRepository {
  override val isOnline: MutableStateFlow<Boolean> = MutableStateFlow(online)
}
