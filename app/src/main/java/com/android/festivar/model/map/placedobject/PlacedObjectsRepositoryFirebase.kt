// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.model.map.placedobject

import android.util.Log
import com.android.festivar.model.firestore.getOrThrowIfNotCached
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import java.util.UUID
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.tasks.await

/** The collection holding one document per event, each with the objects of its site. */
const val MAP_CONTENTS_COLLECTION_PATH = "mapContents"

/** The collection, under each event document, holding one document per placed object. */
const val PLACED_OBJECTS_COLLECTION_PATH = "objects"

private const val TAG = "PlacedObjectsRepositoryFirebase"

/**
 * Firestore-backed [PlacedObjectsRepository]. Each object is its own document at
 * `mapContents/{eventId}/objects/{objectId}`, so that two organizers moving two objects never
 * overwrite each other.
 *
 * A stored document that cannot be read is skipped and logged when listing or watching objects, so
 * that it does not hide the others.
 *
 * @param db Firestore instance used to access the object documents.
 */
class PlacedObjectsRepositoryFirebase(private val db: FirebaseFirestore) : PlacedObjectsRepository {

  /** The collection holding the objects of [eventId]. */
  private fun objectsOf(eventId: String): CollectionReference =
      db.collection(MAP_CONTENTS_COLLECTION_PATH)
          .document(eventId)
          .collection(PLACED_OBJECTS_COLLECTION_PATH)

  override fun getNewId(): String = UUID.randomUUID().toString()

  override suspend fun getObjects(eventId: String): List<PlacedObject> =
      objectsOf(eventId).getOrThrowIfNotCached().documents.mapNotNull { readOrNull(it) }

  override fun observeObjects(eventId: String): Flow<List<PlacedObject>> = callbackFlow {
    val registration =
        objectsOf(eventId).addSnapshotListener { snapshot, error ->
          if (error != null) {
            Log.e(TAG, "Watching the objects of event '$eventId' failed", error)
            close(error)
          } else if (snapshot != null) {
            trySend(snapshot.documents.mapNotNull { readOrNull(it) })
          }
        }
    awaitClose { registration.remove() }
  }
      // As the local repository: a notification that changes no object emits nothing.
      .distinctUntilChanged()

  override suspend fun addObject(obj: PlacedObject) {
    val document = objectsOf(obj.eventId).document(obj.objectId)
    db.runTransaction { transaction ->
          if (transaction.get(document).exists()) {
            Log.e(TAG, "Object '${obj.objectId}' already exists in event '${obj.eventId}'")
            throw IllegalArgumentException(
                "An object with objectId '${obj.objectId}' already exists in event " +
                    "'${obj.eventId}'."
            )
          }
          transaction.set(document, obj.toMap())
        }
        .await()
  }

  override suspend fun editObject(obj: PlacedObject) {
    val document = objectsOf(obj.eventId).document(obj.objectId)
    db.runTransaction { transaction ->
          requireExists(transaction.get(document), obj.eventId, obj.objectId)
          // An update keeps the fields it is not given: an object moved back to the default area
          // must lose the area it had.
          val areaCleared =
              if (obj.areaId == null) mapOf(PlacedObject.AREA_ID to FieldValue.delete())
              else emptyMap()
          transaction.update(document, obj.toMap() + areaCleared)
        }
        .await()
  }

  override suspend fun deleteObject(eventId: String, objectId: String) {
    val document = objectsOf(eventId).document(objectId)
    db.runTransaction { transaction ->
          requireExists(transaction.get(document), eventId, objectId)
          transaction.delete(document)
        }
        .await()
  }

  /** @throws NoSuchElementException If [snapshot] does not exist. */
  private fun requireExists(snapshot: DocumentSnapshot, eventId: String, objectId: String) {
    if (!snapshot.exists()) {
      Log.e(TAG, "Object '$objectId' does not exist in event '$eventId'")
      throw NoSuchElementException("Object '$objectId' does not exist in event '$eventId'.")
    }
  }

  /** The object stored in [document], or null, logged, if it cannot be read. */
  private fun readOrNull(document: DocumentSnapshot): PlacedObject? =
      try {
        PlacedObject.fromMap(document.data.orEmpty())
      } catch (e: IllegalArgumentException) {
        Log.e(TAG, "Skipping unreadable object '${document.reference.path}'", e)
        null
      }
}
