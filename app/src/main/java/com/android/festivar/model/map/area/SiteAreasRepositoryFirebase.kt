// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.model.map.area

import android.util.Log
import com.android.festivar.model.firestore.getOrThrowIfNotCached
import com.android.festivar.model.map.placedobject.MAP_CONTENTS_COLLECTION_PATH
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import java.util.UUID
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.tasks.await

/** The collection, under each event document of the map contents, holding one document per area. */
const val SITE_AREAS_COLLECTION_PATH = "areas"

private const val TAG = "SiteAreasRepositoryFirebase"

/**
 * Firestore-backed [SiteAreasRepository]. Each area is its own document at
 * `mapContents/{eventId}/areas/{areaId}`, beside the placed objects of the event.
 *
 * A stored document that cannot be read is skipped and logged when listing or watching areas, so
 * that it does not hide the others.
 *
 * @param db Firestore instance used to access the area documents.
 */
class SiteAreasRepositoryFirebase(private val db: FirebaseFirestore) : SiteAreasRepository {

  /** The collection holding the areas of [eventId]. */
  private fun areasOf(eventId: String): CollectionReference =
      db.collection(MAP_CONTENTS_COLLECTION_PATH)
          .document(eventId)
          .collection(SITE_AREAS_COLLECTION_PATH)

  override fun getNewId(): String = UUID.randomUUID().toString()

  override suspend fun getAreas(eventId: String): List<SiteArea> =
      areasOf(eventId).getOrThrowIfNotCached().documents.mapNotNull { readOrNull(it) }

  override fun observeAreas(eventId: String): Flow<List<SiteArea>> = callbackFlow {
    val registration =
        areasOf(eventId).addSnapshotListener { snapshot, error ->
          if (error != null) {
            Log.e(TAG, "Watching the areas of event '$eventId' failed", error)
            close(error)
          } else if (snapshot != null) {
            trySend(snapshot.documents.mapNotNull { readOrNull(it) })
          }
        }
    awaitClose { registration.remove() }
  }
      // As the local repository: a notification that changes no area emits nothing.
      .distinctUntilChanged()

  override suspend fun addArea(area: SiteArea) {
    val document = areasOf(area.eventId).document(area.areaId)
    db.runTransaction { transaction ->
          if (transaction.get(document).exists()) {
            Log.e(TAG, "Area '${area.areaId}' already exists in event '${area.eventId}'")
            throw IllegalArgumentException(
                "An area with areaId '${area.areaId}' already exists in event '${area.eventId}'."
            )
          }
          transaction.set(document, area.toMap())
        }
        .await()
  }

  override suspend fun renameArea(eventId: String, areaId: String, name: String) {
    // Built first, so that a name breaking the rules writes nothing.
    val renamed = SiteArea(areaId, eventId, name)
    val document = areasOf(eventId).document(areaId)
    db.runTransaction { transaction ->
          requireExists(transaction.get(document), eventId, areaId)
          transaction.set(document, renamed.toMap())
        }
        .await()
  }

  override suspend fun deleteArea(eventId: String, areaId: String) {
    val document = areasOf(eventId).document(areaId)
    db.runTransaction { transaction ->
          requireExists(transaction.get(document), eventId, areaId)
          transaction.delete(document)
        }
        .await()
  }

  /** @throws NoSuchElementException If [snapshot] does not exist. */
  private fun requireExists(snapshot: DocumentSnapshot, eventId: String, areaId: String) {
    if (!snapshot.exists()) {
      Log.e(TAG, "Area '$areaId' does not exist in event '$eventId'")
      throw NoSuchElementException("Area '$areaId' does not exist in event '$eventId'.")
    }
  }

  /** The area stored in [document], or null, logged, if it cannot be read. */
  private fun readOrNull(document: DocumentSnapshot): SiteArea? =
      try {
        SiteArea.fromMap(document.data.orEmpty())
      } catch (e: IllegalArgumentException) {
        Log.e(TAG, "Skipping unreadable area '${document.reference.path}'", e)
        null
      }
}
