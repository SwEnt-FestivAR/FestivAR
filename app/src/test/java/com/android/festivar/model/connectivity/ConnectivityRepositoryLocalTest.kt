// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.model.connectivity

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ConnectivityRepositoryLocalTest {

  /** Breaks if the local repository does not start online by default. */
  @Test
  fun startsOnlineByDefault() {
    assertTrue(ConnectivityRepositoryLocal().isOnline.value)
  }

  /** Breaks if the local repository ignores the state it is built with. */
  @Test
  fun startsInTheGivenState() {
    assertFalse(ConnectivityRepositoryLocal(online = false).isOnline.value)
  }

  /** Breaks if setting the state by hand is not seen by the readers of [isOnline]. */
  @Test
  fun followsTheStateSetByHand() {
    val repository = ConnectivityRepositoryLocal()

    repository.isOnline.value = false

    assertFalse(repository.isOnline.value)
  }
}
