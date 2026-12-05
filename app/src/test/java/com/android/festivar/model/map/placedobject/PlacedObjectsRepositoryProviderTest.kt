// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.model.map.placedobject

import org.junit.After
import org.junit.Assert.assertSame
import org.junit.Test

class PlacedObjectsRepositoryProviderTest {
  // The provider is process wide: undo the assignment so other tests do not inherit it.
  @After fun tearDown() = PlacedObjectsRepositoryProvider.reset()

  // No FirebaseApp exists in a plain unit test: if setting or reading the repository built the
  // Firestore one, these would throw.
  /**
   * Breaks if an assigned repository is not the one returned, or if assigning touches Firestore.
   */
  @Test
  fun repository_canBeSwappedWithoutTouchingFirestore() {
    val local = PlacedObjectsRepositoryLocal()

    PlacedObjectsRepositoryProvider.repository = local

    assertSame(local, PlacedObjectsRepositoryProvider.repository)
  }

  /** Breaks if a later assignment does not replace the earlier one. */
  @Test
  fun repository_canBeSwappedAgain() {
    val second = PlacedObjectsRepositoryLocal()

    PlacedObjectsRepositoryProvider.repository = PlacedObjectsRepositoryLocal()
    PlacedObjectsRepositoryProvider.repository = second

    assertSame(second, PlacedObjectsRepositoryProvider.repository)
  }
}
