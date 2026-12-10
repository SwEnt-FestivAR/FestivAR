// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.model.offline

import com.android.festivar.model.task.TASK_ACTION_FIELDS
import com.android.festivar.model.task.TASK_COLLECTION_PATH
import com.android.festivar.model.task.TaskRepositoryFirebase
import com.google.android.gms.tasks.Tasks
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.FirebaseFirestoreException.Code
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.Transaction
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * The rules of the replayer, on the task edits, with a fake Firestore whose answers are ready at
 * once. The instrumented tests of [TaskRepositoryFirebase] check the same rules with the Firebase
 * emulator.
 */
class EditReplayerTest {
  private val base = mapOf("title" to "Before", "maxAssign" to 2L)
  private val change =
      PendingChange(
          "c1",
          TASK_COLLECTION_PATH,
          "t1",
          PendingChangeKind.EDIT,
          data = mapOf("title" to "After", "maxAssign" to 2L),
          baseData = base,
      )

  private val db = mockk<FirebaseFirestore>(relaxed = true)
  private val document = mockk<DocumentReference>(relaxed = true)
  private val transaction = mockk<Transaction>(relaxed = true)

  init {
    every { db.collection(TASK_COLLECTION_PATH).document("t1") } returns document
    every { document.get(Source.SERVER) } returns Tasks.forResult(mockk(relaxed = true))
  }

  /** The server holds [server] for the task, or no task if it is null. */
  private fun serverHolds(server: Map<String, Any?>?) {
    val snapshot = mockk<DocumentSnapshot>(relaxed = true)
    every { snapshot.data } returns server
    every { transaction.get(document) } returns snapshot
    every { db.runTransaction(any<Transaction.Function<ReplayResult>>()) } answers
        {
          Tasks.forResult(firstArg<Transaction.Function<ReplayResult>>().apply(transaction))
        }
  }

  /** The transaction fails with [error], as Firestore does. */
  private fun transactionFailsWith(error: FirebaseFirestoreException) {
    every { db.runTransaction(any<Transaction.Function<ReplayResult>>()) } returns
        Tasks.forException(error)
  }

  private fun replayer() = EditReplayer(db, TASK_COLLECTION_PATH, TASK_ACTION_FIELDS, "task")

  /**
   * Breaks if an edit is written over a task deleted or changed since the phone had it, or if an
   * edit is not written over a task left as it was.
   */
  @Test
  fun replay_writesTheEditOnlyOverTheTaskAsThePhoneHadIt() = runTest {
    serverHolds(null)
    assertEquals(ReplayResult.Refused("The task was deleted."), replayer().replay(change))

    serverHolds(base + ("title" to "Changed by someone else"))
    assertEquals(ReplayResult.Refused("The task changed on the server."), replayer().replay(change))

    serverHolds(base)
    assertEquals(ReplayResult.Applied, replayer().replay(change))
    verify(exactly = 1) { transaction.update(document, change.data) }
  }

  /**
   * Breaks if an edit is refused because an action changed the assignees or the completion of the
   * task since, or writes back the ones the phone had, erasing that action.
   */
  @Test
  fun replay_leavesTheFieldsOfTheActions() = runTest {
    val actionFields =
        mapOf(
            "assignees" to listOf("user-1"),
            "takenAt" to emptyMap<String, Any?>(),
            "completed" to false,
        )
    val edit = change.copy(data = change.data + actionFields, baseData = base + actionFields)
    serverHolds(
        base +
            mapOf(
                "assignees" to listOf("user-1", "user-2"),
                "takenAt" to mapOf("user-2" to "2026-07-01T10:00Z"),
                "completed" to true,
            )
    )

    assertEquals(ReplayResult.Applied, replayer().replay(edit))
    verify(exactly = 1) { transaction.update(document, change.data) }
  }

  /**
   * Breaks if an edit kept without the task as the phone had it is written over a task that differs
   * from it, since nothing tells whether someone changed it in the meantime.
   */
  @Test
  fun replay_editWithoutTheTaskAsThePhoneHadIt_isRefused() = runTest {
    serverHolds(base)

    assertEquals(
        ReplayResult.Refused("The task changed on the server."),
        replayer().replay(change.copy(baseData = null)),
    )
    verify(exactly = 0) { transaction.update(any<DocumentReference>(), any<Map<String, Any?>>()) }
  }

  /** Breaks if an edit the server already has is written again, or refused as a change. */
  @Test
  fun replay_editTheServerAlreadyHas_countsAsWrittenWithoutWriting() = runTest {
    serverHolds(change.data + ("ownerId" to "owner-1"))

    assertEquals(ReplayResult.Applied, replayer().replay(change))
    verify(exactly = 0) { transaction.update(any<DocumentReference>(), any<Map<String, Any?>>()) }
  }

  /** Breaks if the task is not read back from the server once its edit is written. */
  @Test
  fun replay_written_readsTheTaskBackFromTheServer() = runTest {
    serverHolds(base)

    replayer().replay(change)

    verify(exactly = 1) { document.get(Source.SERVER) }
  }

  /** Breaks if a refused edit reads the task back, as if it had been written. */
  @Test
  fun replay_refused_doesNotReadTheTaskBack() = runTest {
    serverHolds(null)

    replayer().replay(change)

    verify(exactly = 0) { document.get(Source.SERVER) }
  }

  /** Breaks if a written edit counts as not written when the task cannot be read back. */
  @Test
  fun replay_writtenButNotReadBack_stillCountsAsWritten() = runTest {
    serverHolds(base)
    every { document.get(Source.SERVER) } returns
        Tasks.forException<DocumentSnapshot>(FirebaseFirestoreException("Down", Code.UNAVAILABLE))

    assertEquals(ReplayResult.Applied, replayer().replay(change))
  }

  /** Breaks if a sync stopped while it reads the task back goes on instead of stopping. */
  @Test
  fun replay_readBackCancelled_stops() = runTest {
    serverHolds(base)
    every { document.get(Source.SERVER) } returns Tasks.forCanceled<DocumentSnapshot>()

    try {
      replayer().replay(change)
      fail("Expected the replay to stop")
    } catch (_: CancellationException) {}
  }

  /**
   * Breaks if an edit sent while the server is out of reach is refused, and so lost, instead of
   * being sent again later.
   */
  @Test
  fun replay_serverOutOfReach_throwsSoTheEditIsSentLater() = runTest {
    for (code in listOf(Code.UNAVAILABLE, Code.DEADLINE_EXCEEDED, Code.ABORTED)) {
      val error = FirebaseFirestoreException("Out of reach", code)
      transactionFailsWith(error)
      try {
        replayer().replay(change)
        fail("Expected the $code error to be thrown")
      } catch (thrown: FirebaseFirestoreException) {
        assertSame(error, thrown)
      }
    }
  }

  /**
   * Breaks if an edit the server will never accept is sent again forever, holding back the rest.
   */
  @Test
  fun replay_editTheServerNeverAccepts_isRefused() = runTest {
    transactionFailsWith(FirebaseFirestoreException("Denied", Code.PERMISSION_DENIED))

    assertTrue(replayer().replay(change) is ReplayResult.Refused)
  }
}
