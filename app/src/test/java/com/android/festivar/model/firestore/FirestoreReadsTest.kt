// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.model.firestore

import com.google.android.gms.tasks.Tasks
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.QuerySnapshot
import com.google.firebase.firestore.SnapshotMetadata
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Test

class FirestoreReadsTest {

  private fun queryAnswering(empty: Boolean, fromCache: Boolean): Pair<Query, QuerySnapshot> {
    val snapshot =
        mockk<QuerySnapshot> {
          every { isEmpty } returns empty
          every { metadata } returns
              mockk<SnapshotMetadata> { every { isFromCache } returns fromCache }
        }
    val query = mockk<Query> { every { get() } returns Tasks.forResult(snapshot) }
    return query to snapshot
  }

  private fun documentFailingWith(code: FirebaseFirestoreException.Code): DocumentReference =
      mockk {
        every { path } returns "events/e1"
        every { get() } returns Tasks.forException(FirebaseFirestoreException("failed", code))
      }

  /** Breaks if a query never loaded offline is returned as an empty list. */
  @Test
  fun query_emptyFromTheCache_isNotCached() {
    val (query, _) = queryAnswering(empty = true, fromCache = true)

    assertThrows(NotCachedException::class.java) { runBlocking { query.getOrThrowIfNotCached() } }
  }

  /** Breaks if an empty answer of the server is taken as not cached. */
  @Test
  fun query_emptyFromTheServer_isReturned() = runBlocking {
    val (query, snapshot) = queryAnswering(empty = true, fromCache = false)

    assertSame(snapshot, query.getOrThrowIfNotCached())
  }

  /** Breaks if cached results are refused offline. */
  @Test
  fun query_resultsFromTheCache_areReturned() = runBlocking {
    val (query, snapshot) = queryAnswering(empty = false, fromCache = true)

    assertSame(snapshot, query.getOrThrowIfNotCached())
  }

  /** Breaks if a document never loaded offline fails with the raw Firestore error. */
  @Test
  fun document_unavailable_isNotCached() {
    val document = documentFailingWith(FirebaseFirestoreException.Code.UNAVAILABLE)

    val error =
        assertThrows(NotCachedException::class.java) {
          runBlocking { document.getOrThrowIfNotCached() }
        }
    assertEquals("Document 'events/e1' is not cached.", error.message)
  }

  /** Breaks if any Firestore error is taken as not cached. */
  @Test
  fun document_otherError_isRethrown() {
    val document = documentFailingWith(FirebaseFirestoreException.Code.PERMISSION_DENIED)

    val error =
        assertThrows(FirebaseFirestoreException::class.java) {
          runBlocking { document.getOrThrowIfNotCached() }
        }
    assertEquals(FirebaseFirestoreException.Code.PERMISSION_DENIED, error.code)
  }

  /** Breaks if a read document is not returned. */
  @Test
  fun document_read_isReturned() = runBlocking {
    val snapshot = mockk<DocumentSnapshot>()
    val document = mockk<DocumentReference> { every { get() } returns Tasks.forResult(snapshot) }

    assertSame(snapshot, document.getOrThrowIfNotCached())
  }
}
