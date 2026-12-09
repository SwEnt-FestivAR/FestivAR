// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.model.map.placedobject

import com.android.festivar.model.firestore.NotCachedException
import kotlinx.coroutines.flow.Flow

/**
 * Stores the [PlacedObject]s of each event. An object is identified by its event and its
 * [PlacedObject.objectId], and the lists it returns are in no particular order.
 */
interface PlacedObjectsRepository {

  /** Generates and returns a new unique identifier for a placed object. */
  fun getNewId(): String

  /**
   * Retrieves the objects placed on the site of an event.
   *
   * @param eventId The unique identifier of the event.
   * @return The objects of that event only, empty if it has none.
   * @throws NotCachedException if the app is offline and the list was never loaded.
   */
  suspend fun getObjects(eventId: String): List<PlacedObject>

  /**
   * Watches the objects placed on the site of an event, so that a screen can stay up to date.
   *
   * @param eventId The unique identifier of the event.
   * @return A flow that emits the current objects of the event, then the new list after every
   *   change.
   */
  fun observeObjects(eventId: String): Flow<List<PlacedObject>>

  /**
   * Adds a new object.
   *
   * @param obj The object to add. Its [PlacedObject.objectId] must not be used yet in its event.
   * @throws IllegalArgumentException If the event already has an object with that identifier.
   */
  suspend fun addObject(obj: PlacedObject)

  /**
   * Replaces an existing object by [obj], found by its event and its identifier.
   *
   * @param obj The new value of the object.
   * @throws NoSuchElementException If the event has no object with that identifier.
   */
  suspend fun editObject(obj: PlacedObject)

  /**
   * Deletes an object.
   *
   * @param eventId The unique identifier of the event the object belongs to.
   * @param objectId The unique identifier of the object to delete.
   * @throws NoSuchElementException If the event has no object with that identifier.
   */
  suspend fun deleteObject(eventId: String, objectId: String)
}
