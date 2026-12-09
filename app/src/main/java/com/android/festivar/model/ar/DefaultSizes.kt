// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.model.ar

import com.android.festivar.model.map.placedobject.PlacedObjectKind

/**
 * The size of an object on the site, in metres.
 *
 * @property widthMeters Along the object's own x axis.
 * @property depthMeters Along the object's own y axis on the plan, its z axis in AR.
 * @property heightMeters Above the ground.
 */
data class ObjectSize(val widthMeters: Double, val depthMeters: Double, val heightMeters: Double)

/** A stage. */
private val STAGE_SIZE = ObjectSize(widthMeters = 6.0, depthMeters = 4.0, heightMeters = 1.0)

/** A party tent. */
private val TENT_SIZE = ObjectSize(widthMeters = 3.0, depthMeters = 3.0, heightMeters = 2.5)

/** A folding table. */
private val TABLE_SIZE = ObjectSize(widthMeters = 1.8, depthMeters = 0.8, heightMeters = 0.75)

/** A bar counter. */
private val BAR_SIZE = ObjectSize(widthMeters = 2.0, depthMeters = 0.6, heightMeters = 1.1)

/** One crowd barrier. */
private val BARRIER_SIZE = ObjectSize(widthMeters = 2.5, depthMeters = 0.1, heightMeters = 1.1)

/** Anything else. */
private val OTHER_SIZE = ObjectSize(widthMeters = 1.0, depthMeters = 1.0, heightMeters = 1.0)

/** The size a new object of this kind gets when it is added in AR. */
fun PlacedObjectKind.defaultSize(): ObjectSize =
    when (this) {
      PlacedObjectKind.STAGE -> STAGE_SIZE
      PlacedObjectKind.TENT -> TENT_SIZE
      PlacedObjectKind.TABLE -> TABLE_SIZE
      PlacedObjectKind.BAR -> BAR_SIZE
      PlacedObjectKind.BARRIER -> BARRIER_SIZE
      PlacedObjectKind.OTHER -> OTHER_SIZE
    }
