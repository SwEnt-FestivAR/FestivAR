// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.model.map.placedobject

import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/**
 * A [PlacedObjectsRepository] that keeps the objects of every event in memory, meant for tests and
 * previews. Each change replaces the whole list atomically, so it is safe to call from several
 * threads.
 */
class PlacedObjectsRepositoryLocal : PlacedObjectsRepository {
  private val objects = MutableStateFlow<List<PlacedObject>>(emptyList())

  override fun getNewId(): String = UUID.randomUUID().toString()

  override suspend fun getObjects(eventId: String): List<PlacedObject> =
      objects.value.filter { it.eventId == eventId }

  override fun observeObjects(eventId: String): Flow<List<PlacedObject>> =
      objects.map { all -> all.filter { it.eventId == eventId } }.distinctUntilChanged()

  override suspend fun addObject(obj: PlacedObject) {
    objects.update { all ->
      require(all.none { it.isSameObject(obj.eventId, obj.objectId) }) {
        "PlacedObjectsRepositoryLocal: object ${obj.objectId} already exists in ${obj.eventId}"
      }
      all + obj
    }
  }

  override suspend fun editObject(obj: PlacedObject) {
    objects.update { all ->
      requireExists(all, obj.eventId, obj.objectId)
      all.map { if (it.isSameObject(obj.eventId, obj.objectId)) obj else it }
    }
  }

  override suspend fun deleteObject(eventId: String, objectId: String) {
    objects.update { all ->
      requireExists(all, eventId, objectId)
      all.filterNot { it.isSameObject(eventId, objectId) }
    }
  }

  /** Whether this object is the one identified by [eventId] and [objectId]. */
  private fun PlacedObject.isSameObject(eventId: String, objectId: String) =
      this.eventId == eventId && this.objectId == objectId

  /** @throws NoSuchElementException If [all] holds no object [objectId] of [eventId]. */
  private fun requireExists(all: List<PlacedObject>, eventId: String, objectId: String) {
    if (all.none { it.isSameObject(eventId, objectId) }) {
      throw NoSuchElementException(
          "PlacedObjectsRepositoryLocal: object $objectId not found in $eventId"
      )
    }
  }
}
