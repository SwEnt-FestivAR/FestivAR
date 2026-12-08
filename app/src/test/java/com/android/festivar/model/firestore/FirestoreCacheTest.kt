// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.model.firestore

import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.PersistentCacheSettings
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.runs
import io.mockk.slot
import org.junit.Assert.assertEquals
import org.junit.Test

class FirestoreCacheTest {
  /** Breaks if the cache is no longer kept on the disk with 250 MB. */
  @Test
  fun init_keepsTheCacheOnTheDiskWith250MB() {
    val settings = slot<FirebaseFirestoreSettings>()
    val db = mockk<FirebaseFirestore> { every { firestoreSettings = capture(settings) } just runs }

    FirestoreCache.init(db)

    val cache = settings.captured.cacheSettings as PersistentCacheSettings
    assertEquals(250L * 1024 * 1024, cache.sizeBytes)
  }
}
