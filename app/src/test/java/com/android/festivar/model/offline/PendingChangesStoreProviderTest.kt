// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.model.offline

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.File
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith

// Robolectric gives the Context that init needs, and the org.json of Android.
@RunWith(AndroidJUnit4::class)
class PendingChangesStoreProviderTest {
  private val context = ApplicationProvider.getApplicationContext<Context>()
  private val file
    get() = File(context.filesDir, PendingChangesStoreProvider.FILE_NAME)

  private val change =
      PendingChange(
          id = "c1",
          collection = "tasks",
          documentId = "t1",
          kind = PendingChangeKind.EDIT,
          data = mapOf("title" to "New title"),
          baseData = mapOf("title" to "Old title"),
      )

  // The provider is process-wide: undo the assignment so other tests do not inherit it.
  @After fun tearDown() = PendingChangesStoreProvider.reset()

  /**
   * Runs [block] as if init was never called, since the app or another test may have called it. The
   * store it built is put back after.
   */
  private suspend fun beforeInit(block: suspend () -> Unit) {
    val built =
        PendingChangesStoreProvider::class.java.getDeclaredField("fileStore").apply {
          isAccessible = true
        }
    val previous = built.get(PendingChangesStoreProvider)
    built.set(PendingChangesStoreProvider, null)
    try {
      block()
    } finally {
      built.set(PendingChangesStoreProvider, previous)
    }
  }

  /** Breaks if the provider gives a new store per read, so a change kept by one is not sent. */
  @Test
  fun store_isTheSameInstanceForAllUsers() {
    assertSame(PendingChangesStoreProvider.store, PendingChangesStoreProvider.store)
  }

  /** Breaks if a store assigned by a test is not the one returned. */
  @Test
  fun store_canBeReplaced() {
    val replacement = PendingChangesStore()

    PendingChangesStoreProvider.store = replacement

    assertSame(replacement, PendingChangesStoreProvider.store)
  }

  /** Breaks if reset does not bring back the store used before the assignment. */
  @Test
  fun reset_goesBackToTheSharedStore() {
    val shared = PendingChangesStoreProvider.store
    PendingChangesStoreProvider.store = PendingChangesStore()

    PendingChangesStoreProvider.reset()

    assertSame(shared, PendingChangesStoreProvider.store)
  }

  /** Breaks if, before init, a change kept is written to the file of the app. */
  @Test
  fun beforeInit_theChangesAreKeptInMemoryOnly() = runTest {
    file.delete()
    beforeInit {
      val store = PendingChangesStoreProvider.store
      store.add(change)
      store.remove(change)
    }

    assertFalse(file.exists())
  }

  /** Breaks if init does not read back the changes kept in the file before the app restarted. */
  @Test
  fun init_readsBackTheChangesKeptInTheFile() = runTest {
    file.delete()
    PendingChangesStore(file, UnconfinedTestDispatcher(testScheduler)).add(change)

    beforeInit {
      PendingChangesStoreProvider.init(context)

      assertEquals(listOf(change), PendingChangesStoreProvider.store.changes.value)
    }
    file.delete()
  }

  /** Breaks if a second init builds a second store, so two stores would write the same file. */
  @Test
  fun init_calledTwiceKeepsTheSameStore() = runTest {
    beforeInit {
      PendingChangesStoreProvider.init(context)
      val first = PendingChangesStoreProvider.store

      PendingChangesStoreProvider.init(context)

      assertSame(first, PendingChangesStoreProvider.store)
    }
  }
}
