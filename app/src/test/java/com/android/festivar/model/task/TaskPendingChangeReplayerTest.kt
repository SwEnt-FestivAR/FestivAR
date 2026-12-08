// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.model.task

import com.android.festivar.model.offline.PendingChange
import com.android.festivar.model.offline.PendingChangeKind
import com.android.festivar.model.offline.ReplayResult
import com.google.android.gms.tasks.Tasks
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.FirebaseFirestoreException.Code
import com.google.firebase.firestore.Transaction
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class TaskPendingChangeReplayerTest {
  private val change =
      PendingChange("c1", TASK_COLLECTION_PATH, "t1", PendingChangeKind.EDIT, mapOf("title" to "A"))

  /** A replayer whose transaction fails with [error], as Firestore does. */
  private fun replayerFailingWith(error: FirebaseFirestoreException): TaskPendingChangeReplayer {
    val db = mockk<FirebaseFirestore>(relaxed = true)
    every { db.runTransaction(any<Transaction.Function<ReplayResult>>()) } returns
        Tasks.forException(error)
    return TaskPendingChangeReplayer(db)
  }

  /**
   * Breaks if an edit sent while the server is out of reach is refused, and so lost, instead of
   * being sent again later.
   */
  @Test
  fun replay_serverOutOfReach_throwsSoTheEditIsSentLater() = runTest {
    for (code in listOf(Code.UNAVAILABLE, Code.DEADLINE_EXCEEDED, Code.ABORTED)) {
      val error = FirebaseFirestoreException("Out of reach", code)
      try {
        replayerFailingWith(error).replay(change)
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
    val error = FirebaseFirestoreException("Denied", Code.PERMISSION_DENIED)

    assertTrue(replayerFailingWith(error).replay(change) is ReplayResult.Refused)
  }
}
