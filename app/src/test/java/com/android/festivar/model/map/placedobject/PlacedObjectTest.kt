// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.model.map.placedobject

import com.android.festivar.model.map.geometry.LocalPosition
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Test

class PlacedObjectTest {
  private val stage =
      PlacedObject(
          objectId = "o1",
          eventId = "e1",
          name = "Main stage",
          kind = PlacedObjectKind.STAGE,
          position = LocalPosition(12.5, -4.0),
          widthMeters = 20.0,
          depthMeters = 10.0,
          heightMeters = 6.0,
          rotationDegrees = 45.0,
      )

  private fun assertRejected(build: () -> Unit) {
    assertThrows(IllegalArgumentException::class.java) { build() }
  }

  // ********************************* init ********************************* //

  /** Breaks if a blank objectId is accepted. */
  @Test fun init_rejectsBlankObjectId() = assertRejected { stage.copy(objectId = " ") }

  /** Breaks if a blank eventId is accepted. */
  @Test fun init_rejectsBlankEventId() = assertRejected { stage.copy(eventId = " ") }

  /** Breaks if a blank name is accepted. */
  @Test fun init_rejectsBlankName() = assertRejected { stage.copy(name = " ") }

  /** Breaks if the name limit is lowered below PLACED_OBJECT_NAME_MAX_LENGTH. */
  @Test
  fun init_acceptsNameAtMaxLength() {
    val name = "a".repeat(PLACED_OBJECT_NAME_MAX_LENGTH)
    assertEquals(name, stage.copy(name = name).name)
  }

  /** Breaks if a name longer than PLACED_OBJECT_NAME_MAX_LENGTH is accepted. */
  @Test
  fun init_rejectsNameAboveMaxLength() = assertRejected {
    stage.copy(name = "a".repeat(PLACED_OBJECT_NAME_MAX_LENGTH + 1))
  }

  /** Breaks if a width of 0 is accepted. */
  @Test fun init_rejectsZeroWidth() = assertRejected { stage.copy(widthMeters = 0.0) }

  /** Breaks if the smallest positive width is rejected. */
  @Test
  fun init_acceptsSmallestPositiveWidth() {
    assertEquals(Double.MIN_VALUE, stage.copy(widthMeters = Double.MIN_VALUE).widthMeters, 0.0)
  }

  /** Breaks if a width of exactly PLACED_OBJECT_MAX_SIZE_METERS is rejected. */
  @Test
  fun init_acceptsMaxWidth() {
    val width = stage.copy(widthMeters = PLACED_OBJECT_MAX_SIZE_METERS).widthMeters
    assertEquals(PLACED_OBJECT_MAX_SIZE_METERS, width, 0.0)
  }

  /** Breaks if a width above PLACED_OBJECT_MAX_SIZE_METERS is accepted. */
  @Test
  fun init_rejectsWidthAboveMax() = assertRejected {
    stage.copy(widthMeters = Math.nextUp(PLACED_OBJECT_MAX_SIZE_METERS))
  }

  /** Breaks if an infinite or NaN width is accepted. */
  @Test
  fun init_rejectsNonFiniteWidth() {
    assertRejected { stage.copy(widthMeters = Double.NaN) }
    assertRejected { stage.copy(widthMeters = Double.POSITIVE_INFINITY) }
  }

  /** Breaks if a depth of 0 is accepted. */
  @Test fun init_rejectsZeroDepth() = assertRejected { stage.copy(depthMeters = 0.0) }

  /** Breaks if the smallest positive depth is rejected. */
  @Test
  fun init_acceptsSmallestPositiveDepth() {
    assertEquals(Double.MIN_VALUE, stage.copy(depthMeters = Double.MIN_VALUE).depthMeters, 0.0)
  }

  /** Breaks if a depth of exactly PLACED_OBJECT_MAX_SIZE_METERS is rejected. */
  @Test
  fun init_acceptsMaxDepth() {
    val depth = stage.copy(depthMeters = PLACED_OBJECT_MAX_SIZE_METERS).depthMeters
    assertEquals(PLACED_OBJECT_MAX_SIZE_METERS, depth, 0.0)
  }

  /** Breaks if a depth above PLACED_OBJECT_MAX_SIZE_METERS is accepted. */
  @Test
  fun init_rejectsDepthAboveMax() = assertRejected {
    stage.copy(depthMeters = Math.nextUp(PLACED_OBJECT_MAX_SIZE_METERS))
  }

  /** Breaks if a NaN depth is accepted. */
  @Test fun init_rejectsNanDepth() = assertRejected { stage.copy(depthMeters = Double.NaN) }

  /** Breaks if a negative height is accepted. */
  @Test fun init_rejectsNegativeHeight() = assertRejected { stage.copy(heightMeters = -1.0) }

  /** Breaks if a height of 0 is accepted. */
  @Test fun init_rejectsZeroHeight() = assertRejected { stage.copy(heightMeters = 0.0) }

  /** Breaks if the smallest positive height is rejected. */
  @Test
  fun init_acceptsSmallestPositiveHeight() {
    assertEquals(Double.MIN_VALUE, stage.copy(heightMeters = Double.MIN_VALUE).heightMeters, 0.0)
  }

  /** Breaks if a height of exactly PLACED_OBJECT_MAX_SIZE_METERS is rejected. */
  @Test
  fun init_acceptsMaxHeight() {
    val height = stage.copy(heightMeters = PLACED_OBJECT_MAX_SIZE_METERS).heightMeters
    assertEquals(PLACED_OBJECT_MAX_SIZE_METERS, height, 0.0)
  }

  /** Breaks if a height above PLACED_OBJECT_MAX_SIZE_METERS is accepted. */
  @Test
  fun init_rejectsHeightAboveMax() = assertRejected {
    stage.copy(heightMeters = Math.nextUp(PLACED_OBJECT_MAX_SIZE_METERS))
  }

  /** Breaks if an infinite height is accepted. */
  @Test
  fun init_rejectsInfiniteHeight() = assertRejected {
    stage.copy(heightMeters = Double.POSITIVE_INFINITY)
  }

  /** Breaks if a rotation of 0 is rejected. */
  @Test
  fun init_acceptsZeroRotation() {
    assertEquals(0.0, stage.copy(rotationDegrees = 0.0).rotationDegrees, 0.0)
  }

  /** Breaks if the constructor accepts a rotation just below 0. */
  @Test
  fun init_rejectsNegativeRotation() = assertRejected {
    stage.copy(rotationDegrees = Math.nextDown(0.0))
  }

  /** Breaks if the largest rotation below 360 is rejected. */
  @Test
  fun init_acceptsRotationJustBelowFullTurn() {
    val rotation = Math.nextDown(360.0)
    assertEquals(rotation, stage.copy(rotationDegrees = rotation).rotationDegrees, 0.0)
  }

  /** Breaks if the constructor accepts a rotation of 360, the same direction as 0. */
  @Test fun init_rejectsFullTurnRotation() = assertRejected { stage.copy(rotationDegrees = 360.0) }

  // ********************************* toMap and fromMap ********************************* //

  /** Breaks if toMap or fromMap loses or changes a field. */
  @Test
  fun fromMap_readsWhatToMapWrites() {
    assertEquals(stage, PlacedObject.fromMap(stage.toMap()))
  }

  /** Breaks if the kind is no longer stored by its name. */
  @Test
  fun toMap_storesKindByName() {
    assertEquals("STAGE", stage.toMap()["kind"])
  }

  /** Breaks if a kind name this version does not know is rejected instead of read as OTHER. */
  @Test
  fun fromMap_readsUnknownKindAsOther() {
    val stored = stage.toMap() + ("kind" to "FOOD_TRUCK")

    assertEquals(stage.copy(kind = PlacedObjectKind.OTHER), PlacedObject.fromMap(stored))
  }

  /** Breaks if fromMap reads whole numbers, as Firestore may return them, as invalid. */
  @Test
  fun fromMap_acceptsWholeNumbers() {
    val stored = stage.toMap() + ("widthMeters" to 20L)

    assertEquals(stage, PlacedObject.fromMap(stored))
  }

  /** Breaks if fromMap stops normalising a stored rotation outside 0 to 360. */
  @Test
  fun fromMap_normalisesRotation() {
    val stored = stage.toMap() + ("rotationDegrees" to 405.0)

    assertEquals(stage, PlacedObject.fromMap(stored))
  }

  /** Breaks if fromMap invents a value for any missing field instead of rejecting the map. */
  @Test
  fun fromMap_rejectsEachMissingField() {
    for (field in stage.toMap().keys) {
      assertThrows(field, IllegalArgumentException::class.java) {
        PlacedObject.fromMap(stage.toMap() - field)
      }
    }
  }

  /** Breaks if fromMap accepts a field stored with the wrong type. */
  @Test
  fun fromMap_rejectsEachMistypedField() {
    for ((field, value) in stage.toMap()) {
      val wrongType: Any = if (value is String) 1.0 else "not a number"
      assertThrows(field, IllegalArgumentException::class.java) {
        PlacedObject.fromMap(stage.toMap() + (field to wrongType))
      }
    }
  }

  /** Breaks if fromMap skips the rules of init for a stored value. */
  @Test
  fun fromMap_rejectsValueBreakingARule() {
    val stored = stage.toMap() + ("heightMeters" to 0.0)

    assertThrows(IllegalArgumentException::class.java) { PlacedObject.fromMap(stored) }
  }

  /**
   * Breaks if fromMap turns a stored full turn into 360, or leaves a negative rotation as it is.
   */
  @Test
  fun fromMap_normalisesFullTurnAndNegativeRotation() {
    val fullTurn = PlacedObject.fromMap(stage.toMap() + ("rotationDegrees" to 360.0))
    val negative = PlacedObject.fromMap(stage.toMap() + ("rotationDegrees" to -90.0))

    assertEquals(0.0, fullTurn.rotationDegrees, 0.0)
    assertEquals(270.0, negative.rotationDegrees, 0.0)
  }

  // ********************************* areaId ********************************* //

  /** Breaks if a blank areaId is accepted instead of null for the default area. */
  @Test fun init_rejectsBlankAreaId() = assertRejected { stage.copy(areaId = " ") }

  /** Breaks if the area of an object is lost or changed on the way to Firestore and back. */
  @Test
  fun fromMap_readsTheAreaToMapWrites() {
    val inHall = stage.copy(areaId = "a1")

    assertEquals(inHall, PlacedObject.fromMap(inHall.toMap()))
  }

  /**
   * Breaks if an object of the default area is stored with an area field, so that it is no longer
   * stored as before areas existed.
   */
  @Test
  fun toMap_leavesTheAreaOutForTheDefaultArea() {
    assertFalse(stage.toMap().containsKey(PlacedObject.AREA_ID))
  }

  /** Breaks if an object stored with a null area is rejected instead of read as the default one. */
  @Test
  fun fromMap_readsANullAreaAsTheDefaultArea() {
    assertEquals(stage, PlacedObject.fromMap(stage.toMap() + (PlacedObject.AREA_ID to null)))
  }

  /** Breaks if an area stored with the wrong type is read instead of rejected. */
  @Test
  fun fromMap_rejectsAMistypedArea() {
    assertThrows(IllegalArgumentException::class.java) {
      PlacedObject.fromMap(stage.toMap() + (PlacedObject.AREA_ID to 1.0))
    }
  }

  /** Breaks if fromMap accepts a stored rotation that is not a number. */
  @Test
  fun fromMap_rejectsNanRotation() {
    val stored = stage.toMap() + ("rotationDegrees" to Double.NaN)

    assertThrows(IllegalArgumentException::class.java) { PlacedObject.fromMap(stored) }
  }
}
