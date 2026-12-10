// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.model.offline

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SameValuesTest {

  /** Breaks if a number kept as 2.0 and read back from the phone as 2 counts as changed. */
  @Test
  fun numbersOfTheSameValueAreTheSame() {
    assertTrue(sameValues(2.0, 2L))
    assertTrue(sameValues(1, 1L))
    assertFalse(sameValues(2.5, 2L))
  }

  /** Breaks if a key missing from a map does not count as a null value. */
  @Test
  fun aMissingKeyIsTheSameAsNull() {
    assertTrue(sameValues(mapOf("a" to 1L), mapOf("a" to 1L, "b" to null)))
    assertFalse(sameValues(mapOf("a" to 1L), mapOf("a" to 1L, "b" to "x")))
  }

  /** Breaks if maps and lists inside a document are not compared value by value. */
  @Test
  fun nestedMapsAndListsAreComparedByValue() {
    val kept = mapOf("spot" to mapOf("x" to 1L), "uids" to listOf("u1", 2L))
    assertTrue(sameValues(mapOf("spot" to mapOf("x" to 1.0), "uids" to listOf("u1", 2.0)), kept))
    assertFalse(sameValues(mapOf("spot" to mapOf("x" to 3L), "uids" to listOf("u1", 2L)), kept))
    assertFalse(sameValues(mapOf("spot" to mapOf("x" to 1L), "uids" to listOf("u1")), kept))
  }

  /** Breaks if two lists of the same size count as the same while one of their items differs. */
  @Test
  fun listsDifferingInOneItemAreNotTheSame() {
    assertFalse(sameValues(listOf("u1", 2L), listOf("u1", 3L)))
    assertTrue(sameValues(listOf("u1", 2L), listOf("u1", 2.0)))
  }

  /** Breaks if values of different kinds, or a value and null, count as the same. */
  @Test
  fun differentValuesAreNotTheSame() {
    assertFalse(sameValues("2", 2L))
    assertFalse(sameValues(null, mapOf("a" to 1L)))
    assertFalse(sameValues(true, false))
    assertTrue(sameValues(null, null))
  }

  /** Breaks if a number, a map or a list counts as the same as a value of another kind. */
  @Test
  fun aNumberMapOrListIsNotTheSameAsAnotherKind() {
    assertFalse(sameValues(2L, "2"))
    assertFalse(sameValues(mapOf("a" to 1L), listOf(1L)))
    assertFalse(sameValues(listOf(1L), mapOf("a" to 1L)))
  }
}
