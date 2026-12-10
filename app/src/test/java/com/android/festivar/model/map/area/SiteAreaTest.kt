// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.model.map.area

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class SiteAreaTest {
  private val hall = SiteArea(areaId = "a1", eventId = "e1", name = "Main hall")

  private fun assertRejected(build: () -> Unit) {
    assertThrows(IllegalArgumentException::class.java) { build() }
  }

  /** Breaks if a blank areaId is accepted. */
  @Test fun init_rejectsBlankAreaId() = assertRejected { hall.copy(areaId = " ") }

  /** Breaks if a blank eventId is accepted. */
  @Test fun init_rejectsBlankEventId() = assertRejected { hall.copy(eventId = " ") }

  /** Breaks if a blank name is accepted. */
  @Test fun init_rejectsBlankName() = assertRejected { hall.copy(name = " ") }

  /** Breaks if the name limit is lowered below SITE_AREA_NAME_MAX_LENGTH. */
  @Test
  fun init_acceptsNameAtMaxLength() {
    val name = "a".repeat(SITE_AREA_NAME_MAX_LENGTH)
    assertEquals(name, hall.copy(name = name).name)
  }

  /** Breaks if a name longer than SITE_AREA_NAME_MAX_LENGTH is accepted. */
  @Test
  fun init_rejectsNameAboveMaxLength() = assertRejected {
    hall.copy(name = "a".repeat(SITE_AREA_NAME_MAX_LENGTH + 1))
  }

  /** Breaks if two names that differ only by spaces around them or by case get different keys. */
  @Test
  fun nameKey_ignoresCaseAndSurroundingSpaces() {
    assertEquals(hall.nameKey, hall.copy(name = "  MAIN hall ").nameKey)
  }

  /** Breaks if two different names get the same key. */
  @Test
  fun nameKey_keepsDifferentNamesApart() {
    assertNotEquals(hall.nameKey, hall.copy(name = "Main hal").nameKey)
  }

  /** Breaks if toMap or fromMap loses or changes a field. */
  @Test
  fun fromMap_readsWhatToMapWrites() {
    assertEquals(hall, SiteArea.fromMap(hall.toMap()))
  }

  /** Breaks if fromMap invents a value for any missing field instead of rejecting the map. */
  @Test
  fun fromMap_rejectsEachMissingField() {
    for (field in hall.toMap().keys) {
      assertThrows(field, IllegalArgumentException::class.java) {
        SiteArea.fromMap(hall.toMap() - field)
      }
    }
  }

  /** Breaks if fromMap accepts a field stored with the wrong type. */
  @Test
  fun fromMap_rejectsEachMistypedField() {
    for (field in hall.toMap().keys) {
      assertThrows(field, IllegalArgumentException::class.java) {
        SiteArea.fromMap(hall.toMap() + (field to 1.0))
      }
    }
  }

  /** Breaks if fromMap skips the rules of init for a stored value. */
  @Test
  fun fromMap_rejectsValueBreakingARule() {
    assertThrows(IllegalArgumentException::class.java) {
      SiteArea.fromMap(hall.toMap() + ("name" to ""))
    }
  }
}
