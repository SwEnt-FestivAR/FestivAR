// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.model.map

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
 * (included) and 360 (excluded).
 *
 * The constructor rejects a rotation outside that range, so that [copy] stays public and a stored
 * object always has one rotation for one direction. [create] takes any finite rotation and brings
 * it back within range: `create(rotationDegrees = 370.0)` equals the object built with `10.0`.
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
      "The rotation must be within 0 and 360 degrees: use create to normalise it."
    }
  }

  /** @return The object as stored in a document, the kind by its name. */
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
      )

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

    /**
     * Builds a [PlacedObject] from any finite rotation, brought back within 0 (included) and 360
     * (excluded). The other parameters are those of [PlacedObject].
     *
     * @throws IllegalArgumentException If [rotationDegrees] is not finite or another value breaks
     *   the rules of [PlacedObject].
     */
    fun create(
        objectId: String,
        eventId: String,
        name: String,
        kind: PlacedObjectKind,
        position: LocalPosition,
        widthMeters: Double,
        depthMeters: Double,
        heightMeters: Double,
        rotationDegrees: Double,
    ): PlacedObject =
        PlacedObject(
            objectId,
            eventId,
            name,
            kind,
            position,
            widthMeters,
            depthMeters,
            heightMeters,
            normalizeDegrees(rotationDegrees),
        )

    /**
     * Reads an object as [toMap] stores it. A kind name this version does not know becomes
     * [PlacedObjectKind.OTHER], since a newer version of the app may add kinds.
     *
     * @param map The stored object.
     * @return The [PlacedObject] of [map], its rotation normalised as by [create].
     * @throws IllegalArgumentException If a field is missing or has the wrong type, or if a value
     *   breaks the rules of [PlacedObject].
     */
    fun fromMap(map: Map<*, *>): PlacedObject {
      fun string(field: String): String =
          requireNotNull(map[field] as? String) { "'$field' must be a string." }

      fun number(field: String): Double =
          requireNotNull(map[field] as? Number) { "'$field' must be a number." }.toDouble()

      val kindName = string(KIND)
      return create(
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
          rotationDegrees = number(ROTATION),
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
