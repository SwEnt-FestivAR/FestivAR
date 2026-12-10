// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.model.firestore

import com.android.festivar.model.connectivity.ConnectivityRepositoryLocal
import com.android.festivar.model.connectivity.ConnectivityRepositoryProvider
import com.google.android.gms.tasks.Task
import com.google.android.gms.tasks.Tasks
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.QuerySnapshot
import com.google.firebase.firestore.SnapshotMetadata
import com.google.firebase.firestore.Source
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Test

class FirestoreReadsTest {

  @After fun tearDown() = ConnectivityRepositoryProvider.reset()

  private val online = { true }
  private val offline = { false }

  private fun snapshotOf(empty: Boolean, fromCache: Boolean): QuerySnapshot = mockk {
    every { isEmpty } returns empty
    every { metadata } returns mockk<SnapshotMetadata> { every { isFromCache } returns fromCache }
  }

  /** A query whose normal read answers [snapshot]; its read of the cache is not stubbed. */
  private fun queryAnswering(empty: Boolean, fromCache: Boolean): Pair<Query, QuerySnapshot> {
    val snapshot = snapshotOf(empty, fromCache)
    val query = mockk<Query> { every { get() } returns Tasks.forResult(snapshot) }
    return query to snapshot
  }

  /** A query whose read of the cache answers [snapshot]; its normal read is not stubbed. */
  private fun queryAnsweringFromTheCache(empty: Boolean): Pair<Query, QuerySnapshot> {
    val snapshot = snapshotOf(empty, fromCache = true)
    val query = mockk<Query> { every { get(Source.CACHE) } returns Tasks.forResult(snapshot) }
    return query to snapshot
  }

  private fun failingWith(code: FirebaseFirestoreException.Code): Task<DocumentSnapshot> =
      Tasks.forException(FirebaseFirestoreException("failed", code))

  /** A document whose normal read fails with [code]; its read of the cache is not stubbed. */
  private fun documentFailingWith(code: FirebaseFirestoreException.Code): DocumentReference =
      mockk {
        every { path } returns "events/e1"
        every { get() } returns failingWith(code)
      }

  /** A document whose read of the cache answers [snapshot]; its normal read is not stubbed. */
  private fun documentInTheCache(snapshot: DocumentSnapshot): DocumentReference = mockk {
    every { get(Source.CACHE) } returns Tasks.forResult(snapshot)
  }

  // ---- Online: the normal read ----

  /** Breaks if a query never loaded offline is returned as an empty list. */
  @Test
  fun query_emptyFromTheCache_isNotCached() {
    val (query, _) = queryAnswering(empty = true, fromCache = true)

    assertThrows(NotCachedException::class.java) {
      runBlocking { query.getOrThrowIfNotCached(online) }
    }
  }

  /** Breaks if an empty answer of the server is taken as not cached. */
  @Test
  fun query_emptyFromTheServer_isReturned() = runBlocking {
    val (query, snapshot) = queryAnswering(empty = true, fromCache = false)

    assertSame(snapshot, query.getOrThrowIfNotCached(online))
  }

  /** Breaks if cached results are refused offline. */
  @Test
  fun query_resultsFromTheCache_areReturned() = runBlocking {
    val (query, snapshot) = queryAnswering(empty = false, fromCache = true)

    assertSame(snapshot, query.getOrThrowIfNotCached(online))
  }

  /** Breaks if a document never loaded offline fails with the raw Firestore error. */
  @Test
  fun document_unavailable_isNotCached() {
    val document = documentFailingWith(FirebaseFirestoreException.Code.UNAVAILABLE)

    val error =
        assertThrows(NotCachedException::class.java) {
          runBlocking { document.getOrThrowIfNotCached(online) }
        }
    assertEquals("Document 'events/e1' is not cached.", error.message)
  }

  /** Breaks if any Firestore error is taken as not cached. */
  @Test
  fun document_otherError_isRethrown() {
    val document = documentFailingWith(FirebaseFirestoreException.Code.PERMISSION_DENIED)

    val error =
        assertThrows(FirebaseFirestoreException::class.java) {
          runBlocking { document.getOrThrowIfNotCached(online) }
        }
    assertEquals(FirebaseFirestoreException.Code.PERMISSION_DENIED, error.code)
  }

  /** Breaks if a read document is not returned. */
  @Test
  fun document_read_isReturned() = runBlocking {
    val snapshot = mockk<DocumentSnapshot>()
    val document = mockk<DocumentReference> { every { get() } returns Tasks.forResult(snapshot) }

    assertSame(snapshot, document.getOrThrowIfNotCached(online))
  }

  // ---- Offline: the read of the cache ----

  /** Breaks if a query offline waits for the server instead of reading the cache at once. */
  @Test
  fun query_offline_readsTheCache() = runBlocking {
    val (query, snapshot) = queryAnsweringFromTheCache(empty = false)

    assertSame(snapshot, query.getOrThrowIfNotCached(offline))
    verify(exactly = 0) { query.get() }
  }

  /** Breaks if a query never loaded is returned as an empty list when read from the cache. */
  @Test
  fun query_offline_emptyCache_isNotCached() {
    val (query, _) = queryAnsweringFromTheCache(empty = true)

    assertThrows(NotCachedException::class.java) {
      runBlocking { query.getOrThrowIfNotCached(offline) }
    }
  }

  /** Breaks if a document offline waits for the server instead of reading the cache at once. */
  @Test
  fun document_offline_readsTheCache() = runBlocking {
    val snapshot = mockk<DocumentSnapshot>()
    val document = documentInTheCache(snapshot)

    assertSame(snapshot, document.getOrThrowIfNotCached(offline))
    verify(exactly = 0) { document.get() }
  }

  /** Breaks if a document missing from the cache fails with the raw Firestore error. */
  @Test
  fun document_offline_notInTheCache_isNotCached() {
    val document =
        mockk<DocumentReference> {
          every { path } returns "events/e1"
          every { get(Source.CACHE) } returns
              failingWith(FirebaseFirestoreException.Code.UNAVAILABLE)
        }

    val error =
        assertThrows(NotCachedException::class.java) {
          runBlocking { document.getOrThrowIfNotCached(offline) }
        }
    assertEquals("Document 'events/e1' is not cached.", error.message)
  }

  // ---- The connectivity of the app, used by default ----

  /** Breaks if the reads do not follow the connectivity of the app when it is offline. */
  @Test
  fun reads_followTheAppConnectivity_offline() = runBlocking {
    ConnectivityRepositoryProvider.repository = ConnectivityRepositoryLocal(online = false)
    val (query, querySnapshot) = queryAnsweringFromTheCache(empty = false)
    val documentSnapshot = mockk<DocumentSnapshot>()
    val document = documentInTheCache(documentSnapshot)

    assertSame(querySnapshot, query.getOrThrowIfNotCached())
    assertSame(documentSnapshot, document.getOrThrowIfNotCached())
  }

  /** Breaks if the reads go to the cache while the app is online. */
  @Test
  fun reads_followTheAppConnectivity_online() = runBlocking {
    ConnectivityRepositoryProvider.repository = ConnectivityRepositoryLocal(online = true)
    val (query, querySnapshot) = queryAnswering(empty = false, fromCache = false)
    val documentSnapshot = mockk<DocumentSnapshot>()
    val document =
        mockk<DocumentReference> { every { get() } returns Tasks.forResult(documentSnapshot) }

    assertSame(querySnapshot, query.getOrThrowIfNotCached())
    assertSame(documentSnapshot, document.getOrThrowIfNotCached())
  }
}
