// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.model.map.area

import com.android.festivar.model.firestore.NotCachedException
import kotlinx.coroutines.flow.Flow

/**
 * Stores the [SiteArea]s of each event. An area is identified by its event and its
 * [SiteArea.areaId], and the lists it returns are in no particular order. It does not check that
 * the names of an event differ, nor delete the objects of an area: the data repository of the app
 * does both.
 */
interface SiteAreasRepository {

  /** Generates and returns a new unique identifier for an area. */
  fun getNewId(): String

  /**
   * Retrieves the areas of an event.
   *
   * @param eventId The unique identifier of the event.
   * @return The areas of that event only, empty if it has none.
   * @throws NotCachedException if the app is offline and the list was never loaded.
   */
  suspend fun getAreas(eventId: String): List<SiteArea>

  /**
   * Watches the areas of an event, so that a screen can stay up to date.
   *
   * @param eventId The unique identifier of the event.
   * @return A flow that emits the current areas of the event, then the new list after every change.
   */
  fun observeAreas(eventId: String): Flow<List<SiteArea>>

  /**
   * Adds a new area.
   *
   * @param area The area to add. Its [SiteArea.areaId] must not be used yet in its event.
   * @throws IllegalArgumentException If the event already has an area with that identifier.
   */
  suspend fun addArea(area: SiteArea)

  /**
   * Gives an existing area a new name.
   *
   * @param eventId The unique identifier of the event the area belongs to.
   * @param areaId The unique identifier of the area.
   * @param name The new name, which follows the rules of [SiteArea].
   * @throws IllegalArgumentException If [name] breaks the rules of [SiteArea].
   * @throws NoSuchElementException If the event has no area with that identifier.
   */
  suspend fun renameArea(eventId: String, areaId: String, name: String)

  /**
   * Deletes an area, and nothing else.
   *
   * @param eventId The unique identifier of the event the area belongs to.
   * @param areaId The unique identifier of the area to delete.
   * @throws NoSuchElementException If the event has no area with that identifier.
   */
  suspend fun deleteArea(eventId: String, areaId: String)
}
