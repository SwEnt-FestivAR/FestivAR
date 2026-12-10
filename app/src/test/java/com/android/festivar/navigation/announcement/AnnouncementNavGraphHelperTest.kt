package com.android.festivar.navigation.announcement

import org.junit.Assert.assertEquals
import org.junit.Test

class AnnouncementNavGraphHelperTest {

  /** Breaks if requireEventId does not return a valid event id. */
  @Test
  fun requireEventIdReturnsValidString() {
    assertEquals("e1", requireEventId("e1"))
  }

  /** Breaks if requireEventId accepts a missing event id. */
  @Test(expected = IllegalArgumentException::class)
  fun requireEventIdThrowsWhenNull() {
    requireEventId(null)
  }

  /**
   * Breaks if requireAnnouncementArguments does not return the event and announcement ids in order.
   */
  @Test
  fun requireAnnouncementArgumentsReturnsValidPair() {
    val result = requireAnnouncementArguments("e1", "a1")
    assertEquals("e1" to "a1", result)
  }

  /** Breaks if requireAnnouncementArguments accepts a missing event id. */
  @Test(expected = IllegalArgumentException::class)
  fun requireAnnouncementArgumentsThrowsWhenEventIdNull() {
    requireAnnouncementArguments(null, "a1")
  }

  /** Breaks if requireAnnouncementArguments accepts a missing announcement id. */
  @Test(expected = IllegalArgumentException::class)
  fun requireAnnouncementArgumentsThrowsWhenAnnouncementIdNull() {
    requireAnnouncementArguments("e1", null)
  }

  /** Breaks if requireAnnouncementArguments accepts a blank event id. */
  @Test(expected = IllegalArgumentException::class)
  fun requireAnnouncementArgumentsThrowsWhenEventIdBlank() {
    requireAnnouncementArguments("   ", "a1")
  }

  /** Breaks if requireAnnouncementArguments accepts a blank announcement id. */
  @Test(expected = IllegalArgumentException::class)
  fun requireAnnouncementArgumentsThrowsWhenAnnouncementIdBlank() {
    requireAnnouncementArguments("e1", "   ")
  }
}
