// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.model.offline

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.android.festivar.model.connectivity.ConnectivityRepositoryLocal
import com.android.festivar.model.event.MEMBER_ACTIONS_COLLECTION
import com.android.festivar.model.task.TASK_ACTIONS_COLLECTION
import com.android.festivar.model.task.TASK_COLLECTION_PATH
import com.google.firebase.FirebaseApp
import io.mockk.mockk
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Under Robolectric, since the store turns the changes into JSON with the `org.json` of Android.
 */
@RunWith(RobolectricTestRunner::class)
class PendingChangesSyncProviderTest {

  /** Sends the changes of the tasks, and records what it sent. */
  private class RecordingReplayer : PendingChangeReplayer {
    override val collection = "tasks"
    val sent = mutableListOf<PendingChange>()

    override suspend fun replay(change: PendingChange): ReplayResult {
      sent += change
      return ReplayResult.Applied
    }
  }

  private val change =
      PendingChange("c1", "tasks", "t1", PendingChangeKind.EDIT, mapOf("title" to "Edited"))

  @Before
  fun setUp() {
    PendingChangesSyncProvider.reset()
  }

  @After
  fun tearDown() {
    PendingChangesSyncProvider.reset()
  }

  /** Breaks if the sync is said to run before it was started. */
  @Test
  fun beforeStart_thereIsNoSync() {
    assertNull(PendingChangesSyncProvider.sync)
  }

  /** Breaks if a second start runs a second sync, which would send each change twice at once. */
  @Test
  fun startTwice_runsOneSync() = runTest {
    var built = 0
    val replayers = {
      built++
      listOf<PendingChangeReplayer>(RecordingReplayer())
    }
    val connectivity = ConnectivityRepositoryLocal()

    val first =
        PendingChangesSyncProvider.start(
            connectivity,
            PendingChangesStore(),
            replayers,
            backgroundScope,
        )
    val second =
        PendingChangesSyncProvider.start(
            connectivity,
            PendingChangesStore(),
            replayers,
            backgroundScope,
        )

    assertSame(first, second)
    assertSame(first, PendingChangesSyncProvider.sync)
    assertEquals(1, built)
  }

  /** Breaks if the started sync does not send the changes waiting once the app is online. */
  @Test
  fun start_sendsTheChangesWaitingOnceOnline() = runTest {
    val store = PendingChangesStore().apply { add(change) }
    val replayer = RecordingReplayer()
    val connectivity = ConnectivityRepositoryLocal(online = false)

    PendingChangesSyncProvider.start(connectivity, store, { listOf(replayer) }, backgroundScope)
    runCurrent()
    assertTrue(replayer.sent.isEmpty())

    connectivity.setOnline(true)
    runCurrent()

    assertEquals(listOf(change), replayer.sent)
    assertTrue(store.changes.value.isEmpty())
  }

  /**
   * Breaks if the sync of the app stops sending the task edits or the task actions, or does not
   * send the actions on members.
   */
  @Test
  fun theReplayersOfTheApp_sendTheTaskEditsAndTheActions() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    if (FirebaseApp.getApps(context).isEmpty()) FirebaseApp.initializeApp(context)

    val replayers = PendingChangesSyncProvider.replayersOf(mockk(relaxed = true))

    assertEquals(
        listOf(TASK_COLLECTION_PATH, TASK_ACTIONS_COLLECTION, MEMBER_ACTIONS_COLLECTION),
        replayers.map { it.collection },
    )
  }
}
