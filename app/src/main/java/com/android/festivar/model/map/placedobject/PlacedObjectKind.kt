// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.model.map.placedobject

/** What an object placed on the site of an event is. */
enum class PlacedObjectKind {
  STAGE,
  TENT,
  TABLE,
  BAR,
  BARRIER,

  /** Anything else, and any kind this version of the app does not know yet. */
  OTHER,
}
