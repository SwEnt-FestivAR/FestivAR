// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.festivar.model.firestore.FIRESTORE_CACHE_SIZE_BYTES
import com.android.festivar.model.offline.PendingChange
import com.android.festivar.model.offline.PendingChangeKind
import com.android.festivar.model.offline.PendingChangesStoreProvider
import com.google.firebase.Firebase
import com.google.firebase.firestore.PersistentCacheSettings
import com.google.firebase.firestore.firestore
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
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

  /**
   * Breaks if the app does not open the pending changes store on its file when it starts, so the
   * changes made offline would be lost when the app restarts.
   */
  @Test
  fun theAppStartsWithThePendingChangesKeptInTheirFile() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val file = File(context.filesDir, PendingChangesStoreProvider.FILE_NAME)
    val store = PendingChangesStoreProvider.store
    val change =
        PendingChange(
            id = "application-test",
            // A collection no replayer sends, so that the sync the app runs leaves it in the file.
            collection = "application-test",
            documentId = "application-test-task",
            kind = PendingChangeKind.EDIT,
            data = mapOf("title" to "Kept"),
        )

    store.add(change)
    try {
      assertTrue(file.readText().contains("application-test-task"))
    } finally {
      store.remove(change)
    }
  }
}
