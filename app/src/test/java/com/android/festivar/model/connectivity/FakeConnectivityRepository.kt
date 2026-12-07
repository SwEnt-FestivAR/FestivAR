// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.model.connectivity

import kotlinx.coroutines.flow.MutableStateFlow

/** A [ConnectivityRepository] whose state a test switches by hand with [isOnline]. */
class FakeConnectivityRepository(online: Boolean = true) : ConnectivityRepository {
  override val isOnline = MutableStateFlow(online)
}
