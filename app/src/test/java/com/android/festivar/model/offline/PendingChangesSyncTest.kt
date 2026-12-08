// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.model.offline

import com.android.festivar.model.connectivity.ConnectivityRepositoryLocal
import java.io.IOException
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.TestScope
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

  /**
   * Sends the changes of the tasks, with the answer [answer] gives, and records what it sent and
   * how many times it tried.
   */
  private class FakeReplayer(
      var answer: suspend (PendingChange) -> ReplayResult = { ReplayResult.Applied }
  ) : PendingChangeReplayer {
    override val collection = "tasks"
    val sent = mutableListOf<PendingChange>()
    var tries = 0

    override suspend fun replay(change: PendingChange): ReplayResult {
      tries++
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

    val sync = startSync(store, ConnectivityRepositoryLocal(online = true), replayer)

    assertEquals(listOf(RefusedChange(first, "changed")), sync.refused.value)
    assertEquals(listOf(first, second), replayer.sent)
    assertTrue(store.changes.value.isEmpty())
  }

  /**
   * Breaks if a change refused before anyone reads the refused changes is lost, or if a refused
   * change cannot be forgotten once the user was told.
   */
  @Test
  fun aRefusedChange_staysUntilItIsForgotten() = runTest {
    val store = storeWith(first, second)
    val sync =
        startSync(
            store,
            ConnectivityRepositoryLocal(online = true),
            FakeReplayer { ReplayResult.Refused("deleted") },
        )

    // Read only after the sync, as a screen opened later would.
    val refused = sync.refused.value
    assertEquals(listOf(first, second), refused.map { it.change })

    sync.forgetRefused(refused.first())

    assertEquals(listOf(RefusedChange(second, "deleted")), sync.refused.value)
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

  /**
   * Breaks if a change made while the one of its document is sent is lost, waits for the next
   * reconnect, or is still compared with the document as it was before the sent change.
   */
  @Test
  fun aChangeMergedWhileItsDocumentIsSent_isSentNextAsAnEditOfTheSentData() = runTest {
    val store = storeWith(first)
    val later = first.copy(id = "c3", data = mapOf("title" to "later"))
    var merged = false
    val replayer = FakeReplayer {
      if (!merged) {
        merged = true
        store.add(later)
      }
      ReplayResult.Applied
    }

    startSync(store, ConnectivityRepositoryLocal(online = true), replayer)

    assertEquals(
        listOf(first, first.copy(data = later.data, baseData = first.data)),
        replayer.sent,
    )
    assertTrue(store.changes.value.isEmpty())
  }

  /** Breaks if a change kept while the app is online waits for the next reconnect. */
  @Test
  fun aChangeKeptWhileOnline_isSentAtOnce() = runTest {
    val store = PendingChangesStore()
    val replayer = FakeReplayer()
    startSync(store, ConnectivityRepositoryLocal(online = true), replayer)

    store.add(first)
    runCurrent()

    assertEquals(listOf(first), replayer.sent)
    assertTrue(store.changes.value.isEmpty())
  }

  /**
   * Breaks if the sync tries again in a loop when the server cannot be reached, or does not try
   * again, in order, when a change is kept later.
   */
  @Test
  fun anUnreachableServer_isTriedAgainAtTheNextChange_notInALoop() = runTest {
    val store = storeWith(first)
    val replayer = FakeReplayer { throw IOException("unreachable") }

    startSync(store, ConnectivityRepositoryLocal(online = true), replayer)
    assertEquals(1, replayer.tries)

    replayer.answer = { ReplayResult.Applied }
    store.add(second)
    runCurrent()

    assertEquals(listOf(first, second), replayer.sent)
    assertTrue(store.changes.value.isEmpty())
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
