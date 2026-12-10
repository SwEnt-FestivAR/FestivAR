// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.model.map.placedobject

import com.android.festivar.model.map.geometry.LocalPosition
import com.android.festivar.model.map.geometry.normalizeDegrees

/** The longest name a placed object may have, in characters. */
const val PLACED_OBJECT_NAME_MAX_LENGTH = 40

/** The largest width, depth or height a placed object may have, in metres. */
const val PLACED_OBJECT_MAX_SIZE_METERS = 100.0

/** One full turn, in degrees: a stored rotation is always below it. */
private const val FULL_TURN_DEGREES = 360.0

/**
 * An object placed on the site of an event, such as a stage or a tent.
 *
 * The object is immutable. Rules, checked in `init`: [objectId], [eventId] and [name] are not
 * blank, [name] has at most [PLACED_OBJECT_NAME_MAX_LENGTH] characters, each size is finite,
 * greater than 0 and at most [PLACED_OBJECT_MAX_SIZE_METERS], and [rotationDegrees] is within 0
 * (included) and 360 (excluded), and [areaId] is null or not blank.
 *
 * A rotation is counted in degrees clockwise from north, as on a compass: at 90 the front of the
 * object faces east. The constructor rejects a rotation outside 0 to 360, so that [copy] stays
 * public and a stored object always has one rotation for one direction. Bring any finite rotation
 * back within range with [normalizeDegrees] before building the object.
 *
 * @property objectId Unique identifier of the object within its event.
 * @property eventId Unique identifier of the event the object belongs to.
 * @property name Name shown for the object.
 * @property kind What the object is.
 * @property position The centre of the object on the ground, in metres from the origin of the site.
 * @property widthMeters Size of the object along its own x axis, in metres.
 * @property depthMeters Size of the object along its own y axis, in metres.
 * @property heightMeters Height of the object above the ground, in metres.
 * @property rotationDegrees Rotation of the object in degrees, clockwise from north.
 * @property areaId The area of the event the object stands in, `null` for the default area: every
 *   object stored before the event had areas belongs to it.
 */
data class PlacedObject(
    val objectId: String,
    val eventId: String,
    val name: String,
    val kind: PlacedObjectKind,
    val position: LocalPosition,
    val widthMeters: Double,
    val depthMeters: Double,
    val heightMeters: Double,
    val rotationDegrees: Double,
    val areaId: String? = null,
) {
  init {
    require(objectId.isNotBlank()) { "The objectId cannot be empty." }
    require(eventId.isNotBlank()) { "The eventId cannot be empty." }
    require(name.isNotBlank()) { "The name cannot be empty." }
    require(name.length <= PLACED_OBJECT_NAME_MAX_LENGTH) {
      "The name cannot exceed $PLACED_OBJECT_NAME_MAX_LENGTH characters."
    }
    requireSize("width", widthMeters)
    requireSize("depth", depthMeters)
    requireSize("height", heightMeters)
    require(rotationDegrees >= 0.0 && rotationDegrees < FULL_TURN_DEGREES) {
      "The rotation must be within 0 and 360 degrees: use normalizeDegrees first."
    }
    require(areaId == null || areaId.isNotBlank()) { "The areaId cannot be blank." }
  }

  /**
   * The object as a Firestore document: one entry per property, the position as its `x` and `y`,
   * and the kind by its name, so that reordering the kinds does not change what is stored. The area
   * is written only when there is one, so that an object of the default area is stored as before
   * areas existed. [fromMap] reads it back.
   *
   * @return The fields of the document.
   */
  fun toMap(): Map<String, Any> =
      mapOf(
          OBJECT_ID to objectId,
          EVENT_ID to eventId,
          NAME to name,
          KIND to kind.name,
          X to position.x,
          Y to position.y,
          WIDTH to widthMeters,
          DEPTH to depthMeters,
          HEIGHT to heightMeters,
          ROTATION to rotationDegrees,
      ) + listOfNotNull(areaId?.let { AREA_ID to it })

  companion object {
    private const val OBJECT_ID = "objectId"
    private const val EVENT_ID = "eventId"
    private const val NAME = "name"
    private const val KIND = "kind"
    private const val X = "x"
    private const val Y = "y"
    private const val WIDTH = "widthMeters"
    private const val DEPTH = "depthMeters"
    private const val HEIGHT = "heightMeters"
    private const val ROTATION = "rotationDegrees"

    /** The field of the area, absent from the document of an object of the default area. */
    const val AREA_ID = "areaId"

    /**
     * Reads an object as [toMap] stores it. A kind name this version does not know becomes
     * [PlacedObjectKind.OTHER], since a newer version of the app may add kinds. A missing or null
     * area is the default area.
     *
     * @param map The stored object.
     * @return The [PlacedObject] of [map], its rotation brought back within 0 and 360.
     * @throws IllegalArgumentException If a field is missing or has the wrong type, if the stored
     *   rotation is not finite, or if a value breaks the rules of [PlacedObject].
     */
    fun fromMap(map: Map<*, *>): PlacedObject {
      fun string(field: String): String =
          requireNotNull(map[field] as? String) { "'$field' must be a string." }

      fun number(field: String): Double =
          requireNotNull(map[field] as? Number) { "'$field' must be a number." }.toDouble()

      val kindName = string(KIND)
      return PlacedObject(
          objectId = string(OBJECT_ID),
          eventId = string(EVENT_ID),
          name = string(NAME),
          kind =
              PlacedObjectKind.entries.firstOrNull { it.name == kindName }
                  ?: PlacedObjectKind.OTHER,
          position = LocalPosition(number(X), number(Y)),
          widthMeters = number(WIDTH),
          depthMeters = number(DEPTH),
          heightMeters = number(HEIGHT),
          rotationDegrees = normalizeDegrees(number(ROTATION)),
          areaId =
              map[AREA_ID]?.let {
                requireNotNull(it as? String) { "'$AREA_ID' must be a string." }
              },
      )
    }
  }
}

/**
 * Checks one size of a [PlacedObject].
 *
 * @throws IllegalArgumentException If [value] is not finite, not above 0 or above
 *   [PLACED_OBJECT_MAX_SIZE_METERS].
 */
private fun requireSize(label: String, value: Double) {
  require(value.isFinite() && value > 0.0 && value <= PLACED_OBJECT_MAX_SIZE_METERS) {
    "The $label must be greater than 0 and at most $PLACED_OBJECT_MAX_SIZE_METERS metres."
  }
}
