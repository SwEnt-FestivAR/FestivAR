// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.model.event

import org.junit.After
import org.junit.Assert.assertSame
import org.junit.Test

class EventsRepositoryProviderTest {
  // The provider is process-wide: undo the assignment so other tests do not inherit it.
  @After fun tearDown() = EventsRepositoryProvider.reset()

  /**
   * Breaks if assigning or reading the repository builds the Firestore one, or does not return the
   * assigned repository.
   */
  @Test
  fun repository_canBeSwappedWithoutTouchingFirestore() {
    val local = EventsRepositoryLocal()

    EventsRepositoryProvider.repository = local

    assertSame(local, EventsRepositoryProvider.repository)
  }

  /** Breaks if a later assignment of the repository does not replace the earlier one. */
  @Test
  fun repository_canBeSwappedAgain() {
    val first = EventsRepositoryLocal()
    val second = EventsRepositoryLocal()

    EventsRepositoryProvider.repository = first
    EventsRepositoryProvider.repository = second

    assertSame(second, EventsRepositoryProvider.repository)
  }
}
