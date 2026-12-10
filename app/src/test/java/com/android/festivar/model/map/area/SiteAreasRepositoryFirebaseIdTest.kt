// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.model.map.area

import io.mockk.mockk
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The identifiers of [SiteAreasRepositoryFirebase], which need no Firestore call. */
class SiteAreasRepositoryFirebaseIdTest {

  /** Breaks if getNewId returns a blank identifier, or the same one twice. */
  @Test
  fun getNewId_returnsUniqueNonBlankIds() {
    val repository = SiteAreasRepositoryFirebase(mockk(relaxed = true))

    val first = repository.getNewId()

    assertTrue(first.isNotBlank())
    assertNotEquals(first, repository.getNewId())
  }
}
