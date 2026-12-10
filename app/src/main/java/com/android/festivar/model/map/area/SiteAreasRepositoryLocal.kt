// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.model.map.area

import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/**
 * A [SiteAreasRepository] that keeps the areas of every event in memory, meant for tests and
 * previews. Each change replaces the whole list atomically, so it is safe to call from several
 * threads.
 */
class SiteAreasRepositoryLocal : SiteAreasRepository {
  private val areas = MutableStateFlow<List<SiteArea>>(emptyList())

  override fun getNewId(): String = UUID.randomUUID().toString()

  override suspend fun getAreas(eventId: String): List<SiteArea> =
      areas.value.filter { it.eventId == eventId }

  override fun observeAreas(eventId: String): Flow<List<SiteArea>> =
      areas.map { all -> all.filter { it.eventId == eventId } }.distinctUntilChanged()

  override suspend fun addArea(area: SiteArea) {
    areas.update { all ->
      require(all.none { it.isSameArea(area.eventId, area.areaId) }) {
        "SiteAreasRepositoryLocal: area ${area.areaId} already exists in ${area.eventId}"
      }
      all + area
    }
  }

  override suspend fun renameArea(eventId: String, areaId: String, name: String) {
    val renamed = SiteArea(areaId, eventId, name)
    areas.update { all ->
      requireExists(all, eventId, areaId)
      all.map { if (it.isSameArea(eventId, areaId)) renamed else it }
    }
  }

  override suspend fun deleteArea(eventId: String, areaId: String) {
    areas.update { all ->
      requireExists(all, eventId, areaId)
      all.filterNot { it.isSameArea(eventId, areaId) }
    }
  }

  /** Whether this area is the one identified by [eventId] and [areaId]. */
  private fun SiteArea.isSameArea(eventId: String, areaId: String) =
      this.eventId == eventId && this.areaId == areaId

  /** @throws NoSuchElementException If [all] holds no area [areaId] of [eventId]. */
  private fun requireExists(all: List<SiteArea>, eventId: String, areaId: String) {
    if (all.none { it.isSameArea(eventId, areaId) }) {
      throw NoSuchElementException("SiteAreasRepositoryLocal: area $areaId not found in $eventId")
    }
  }
}
