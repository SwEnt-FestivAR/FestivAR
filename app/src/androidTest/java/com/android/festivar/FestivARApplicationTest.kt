// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.festivar.model.firestore.FIRESTORE_CACHE_SIZE_BYTES
import com.google.firebase.Firebase
import com.google.firebase.firestore.PersistentCacheSettings
import com.google.firebase.firestore.firestore
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FestivARApplicationTest {
  /** Breaks if the app no longer sets the Firestore cache when it starts. */
  @Test
  fun theAppStartsWithTheFirestoreCacheSet() {
    val cache = Firebase.firestore.firestoreSettings.cacheSettings as PersistentCacheSettings

    assertEquals(FIRESTORE_CACHE_SIZE_BYTES, cache.sizeBytes)
  }
}
