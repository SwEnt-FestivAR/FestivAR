// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.model.event

import com.android.festivar.model.firestore.NotCachedException
import com.google.android.gms.tasks.Tasks
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.QuerySnapshot
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Test

class EventRepositoryFirebaseTest {
  /**
   * Breaks if a storage failure, a read offline of what was never cached or a cancellation while
   * one event is read is swallowed like a malformed document, so the overview shows fewer events
   * and no error.
   */
  @Test
  fun getEventsForUser_rethrowsAStorageFailureAndACancellation() {
    val document = mockk<DocumentSnapshot>()
    every { document.exists() } returns true
    every { document.id } returns "e1"
    every { document.getString("ownerId") } returns "u1"
    every { document.get("tasks") } returns null
    every { document.get("members") } returns listOf("u1")
    every { document.data } returns mapOf("ownerId" to "u1", "members" to listOf("u1"))
    val snapshot = mockk<QuerySnapshot>()
    every { snapshot.documents } returns listOf(document)
    every { snapshot.isEmpty } returns false
    val failures =
        listOf(
            FirebaseFirestoreException("refused", FirebaseFirestoreException.Code.INTERNAL),
            NotCachedException("not cached"),
            CancellationException("canceled"),
        )
    for (failure in failures) {
      val db = mockk<FirebaseFirestore>()
      every { db.collection("events").whereArrayContains("members", "u1").get() } returns
          Tasks.forResult(snapshot)
      every { db.collection("users").document("u1").get() } returns Tasks.forException(failure)

      val thrown =
          assertThrows(Exception::class.java) {
            runBlocking { EventRepositoryFirebase(db).getEventsForUser("u1") }
          }

      assertSame(failure, thrown)
    }
  }
}
