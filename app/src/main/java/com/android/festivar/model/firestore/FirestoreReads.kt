// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.model.firestore

import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.QuerySnapshot
import kotlinx.coroutines.tasks.await

/**
 * Reads the query, from the cache when offline.
 *
 * Offline, Firestore answers a query never loaded with an empty result, as for a query with no
 * match: an empty result from the cache is taken as not cached.
 *
 * @throws NotCachedException if the app is offline and nothing was ever loaded for the query.
 */
suspend fun Query.getOrThrowIfNotCached(): QuerySnapshot {
  val snapshot = get().await()
  if (snapshot.isEmpty && snapshot.metadata.isFromCache) {
    throw NotCachedException("No cached data for this query.")
  }
  return snapshot
}

/**
 * Reads the document, from the cache when offline.
 *
 * @throws NotCachedException if the app is offline and the document was never loaded.
 */
suspend fun DocumentReference.getOrThrowIfNotCached(): DocumentSnapshot =
    try {
      get().await()
    } catch (e: FirebaseFirestoreException) {
      // Offline, Firestore fails a document that is not in the cache as unavailable.
      if (e.code == FirebaseFirestoreException.Code.UNAVAILABLE) {
        throw NotCachedException("Document '$path' is not cached.")
      }
      throw e
    }
