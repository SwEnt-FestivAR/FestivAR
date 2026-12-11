// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.model.map.area

/** The longest name an area may have, in characters. */
const val SITE_AREA_NAME_MAX_LENGTH = 40

/**
 * One part of the site of an event with a layout of its own, such as a room, a hall or the
 * courtyard. Each area is anchored on its own in AR. The objects that name no area belong to the
 * default area of the event, which is not stored.
 *
 * The area is immutable. Rules, checked in `init`: [areaId], [eventId] and [name] are not blank,
 * and [name] has at most [SITE_AREA_NAME_MAX_LENGTH] characters. Two areas of one event never have
 * the same [nameKey]; the repositories that write areas do not check it, the data repository of the
 * app does.
 *
 * @property areaId Unique identifier of the area within its event.
 * @property eventId Unique identifier of the event the area belongs to.
 * @property name Name shown for the area.
 */
data class SiteArea(val areaId: String, val eventId: String, val name: String) {
  init {
    require(areaId.isNotBlank()) { "The areaId cannot be empty." }
    require(eventId.isNotBlank()) { "The eventId cannot be empty." }
    require(name.isNotBlank()) { "The name cannot be empty." }
    require(name.length <= SITE_AREA_NAME_MAX_LENGTH) {
      "The name cannot exceed $SITE_AREA_NAME_MAX_LENGTH characters."
    }
  }

  /** The name as two areas are compared: "Hall " and "hall" are the same name. */
  val nameKey: String
    get() = areaNameKey(name)

  /**
   * The area as a Firestore document, one entry per property. [fromMap] reads it back.
   *
   * @return The fields of the document.
   */
  fun toMap(): Map<String, Any> = mapOf(AREA_ID to areaId, EVENT_ID to eventId, NAME to name)

  companion object {
    private const val AREA_ID = "areaId"
    private const val EVENT_ID = "eventId"
    private const val NAME = "name"

    /**
     * Reads an area as [toMap] stores it.
     *
     * @param map The stored area.
     * @return The [SiteArea] of [map].
     * @throws IllegalArgumentException If a field is missing or is not a string, or if a value
     *   breaks the rules of [SiteArea].
     */
    fun fromMap(map: Map<*, *>): SiteArea {
      fun string(field: String): String =
          requireNotNull(map[field] as? String) { "'$field' must be a string." }

      return SiteArea(areaId = string(AREA_ID), eventId = string(EVENT_ID), name = string(NAME))
    }
  }
}

/** The key two area names are compared by: trimmed, case ignored. */
fun areaNameKey(name: String): String = name.trim().lowercase()
