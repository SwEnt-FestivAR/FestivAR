// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.model.map.area

import org.junit.After
import org.junit.Assert.assertSame
import org.junit.Test

class SiteAreasRepositoryProviderTest {
  // The provider is process wide: undo the assignment so other tests do not inherit it.
  @After fun tearDown() = SiteAreasRepositoryProvider.reset()

  // No FirebaseApp exists in a plain unit test: if setting or reading the repository built the
  // Firestore one, this would throw.
  /**
   * Breaks if an assigned repository is not the one returned, if a later assignment does not
   * replace it, or if assigning touches Firestore.
   */
  @Test
  fun repository_canBeSwappedWithoutTouchingFirestore() {
    val second = SiteAreasRepositoryLocal()

    SiteAreasRepositoryProvider.repository = SiteAreasRepositoryLocal()
    SiteAreasRepositoryProvider.repository = second

    assertSame(second, SiteAreasRepositoryProvider.repository)
  }
}
