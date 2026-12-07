// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.model.connectivity

import kotlinx.coroutines.flow.StateFlow

/**
 * Tells whether the app can reach the network, and follows the changes.
 *
 * Every screen and view model reads the same [isOnline], so they all agree on when the app is
 * offline.
 *
 * [ConnectivityRepositoryAndroid] follows the network of the device; [ConnectivityRepositoryLocal]
 * is set by hand, for tests and previews.
 */
interface ConnectivityRepository {
  /** True while the device has a network that reaches the internet. */
  val isOnline: StateFlow<Boolean>
}
