// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.model.offline

import com.android.festivar.model.connectivity.ConnectivityRepositoryLocal
import java.io.IOException
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Under Robolectric, since the store turns the changes into JSON with the `org.json` of Android.
 */
@RunWith(RobolectricTestRunner::class)
class PendingChangesSyncTest {
  private val first = change("c1", "t1")
  private val second = change("c2", "t2")

  /** Sends the changes of the tasks, with the answer [answer] gives, and records what it sent. */
  private class FakeReplayer(
      var answer: suspend (PendingChange) -> ReplayResult = { ReplayResult.Applied }
  ) : PendingChangeReplayer {
    override val collection = "tasks"
    val sent = mutableListOf<PendingChange>()

    override suspend fun replay(change: PendingChange): ReplayResult {
      val result = answer(change)
      sent += change
      return result
    }
  }

  private fun change(id: String, documentId: String, collection: String = "tasks") =
      PendingChange(id, collection, documentId, PendingChangeKind.EDIT, mapOf("title" to id))

  private suspend fun storeWith(vararg changes: PendingChange) =
      PendingChangesStore().apply { changes.forEach { add(it) } }

  private fun TestScope.startSync(
      store: PendingChangesStore,
      connectivity: ConnectivityRepositoryLocal,
      replayer: FakeReplayer,
  ): PendingChangesSync =
      PendingChangesSync(store, connectivity, listOf(replayer), backgroundScope).also {
        it.start()
        runCurrent()
      }

  /** Breaks if the changes waiting are not sent when the app starts online, or not in order. */
  @Test
  fun start_online_sendsTheWaitingChangesInOrder() = runTest {
    val store = storeWith(first, second)
    val replayer = FakeReplayer()

    startSync(store, ConnectivityRepositoryLocal(online = true), replayer)

    assertEquals(listOf(first, second), replayer.sent)
    assertTrue(store.changes.value.isEmpty())
  }

  /** Breaks if a change is sent offline, or not sent once the connection comes back. */
  @Test
  fun start_offline_sendsOnceTheConnectionComesBack() = runTest {
    val store = storeWith(first)
    val connectivity = ConnectivityRepositoryLocal(online = false)
    val replayer = FakeReplayer()

    startSync(store, connectivity, replayer)
    assertTrue(replayer.sent.isEmpty())

    connectivity.setOnline(true)
    runCurrent()

    assertEquals(listOf(first), replayer.sent)
    assertTrue(store.changes.value.isEmpty())
  }

  /** Breaks if a change made offline after a first sync is not sent at the next reconnect. */
  @Test
  fun aChangeMadeOfflineLater_isSentAtTheNextReconnect() = runTest {
    val store = PendingChangesStore()
    val connectivity = ConnectivityRepositoryLocal(online = true)
    val replayer = FakeReplayer()
    startSync(store, connectivity, replayer)

    connectivity.setOnline(false)
    runCurrent()
    store.add(first)
    connectivity.setOnline(true)
    runCurrent()

    assertEquals(listOf(first), replayer.sent)
  }

  /** Breaks if a refused change is kept, is not reported, or holds back the next ones. */
  @Test
  fun aRefusedChange_isForgottenAndReported() = runTest {
    val store = storeWith(first, second)
    val replayer = FakeReplayer {
      if (it == first) ReplayResult.Refused("changed") else ReplayResult.Applied
    }
    val refused = mutableListOf<RefusedChange>()
    val sync =
        PendingChangesSync(store, ConnectivityRepositoryLocal(), listOf(replayer), backgroundScope)
    backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { sync.refused.toList(refused) }

    sync.start()
    runCurrent()

    assertEquals(listOf(RefusedChange(first, "changed")), refused)
    assertEquals(listOf(first, second), replayer.sent)
    assertTrue(store.changes.value.isEmpty())
  }

  /**
   * Breaks if a change that could not be sent is forgotten, or if the next ones are sent before it.
   */
  @Test
  fun anUnreachableServer_stopsTheSyncAndKeepsTheOrder() = runTest {
    val store = storeWith(first, second)
    val connectivity = ConnectivityRepositoryLocal(online = true)
    val replayer = FakeReplayer { throw IOException("unreachable") }

    startSync(store, connectivity, replayer)

    assertTrue(replayer.sent.isEmpty())
    assertEquals(listOf(first, second), store.changes.value)

    replayer.answer = { ReplayResult.Applied }
    connectivity.setOnline(false)
    runCurrent()
    connectivity.setOnline(true)
    runCurrent()

    assertEquals(listOf(first, second), replayer.sent)
    assertTrue(store.changes.value.isEmpty())
  }

  /** Breaks if a sync stopped while it sends a change forgets that change. */
  @Test
  fun aSyncStoppedWhileItSends_keepsTheChange() = runTest {
    val store = storeWith(first)
    val replayer = FakeReplayer { awaitCancellation() }
    val sync =
        PendingChangesSync(store, ConnectivityRepositoryLocal(), listOf(replayer), backgroundScope)
    val job = sync.start()
    runCurrent()

    job.cancel()
    runCurrent()

    assertEquals(listOf(first), store.changes.value)
  }

  /** Breaks if a change made offline while the one of its document is sent is lost. */
  @Test
  fun aChangeMergedWhileItsDocumentIsSent_isKept() = runTest {
    val store = storeWith(first)
    val later = first.copy(id = "c3", data = mapOf("title" to "later"))
    val replayer = FakeReplayer {
      store.add(later)
      ReplayResult.Applied
    }

    startSync(store, ConnectivityRepositoryLocal(online = true), replayer)

    assertEquals(listOf(first), replayer.sent)
    assertEquals(listOf(first.copy(data = later.data)), store.changes.value)
  }

  /** Breaks if a change of a collection nothing sends is lost, or holds back the others. */
  @Test
  fun aChangeWithoutReplayer_waitsWithoutHoldingBackTheOthers() = runTest {
    val event = change("c3", "e1", collection = "events")
    val store = storeWith(event, first)
    val replayer = FakeReplayer()

    startSync(store, ConnectivityRepositoryLocal(online = true), replayer)

    assertEquals(listOf(first), replayer.sent)
    assertEquals(listOf(event), store.changes.value)
  }
}
