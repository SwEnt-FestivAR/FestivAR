// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.model.map.area

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SiteAreasRepositoryLocalTest {
  private val repository = SiteAreasRepositoryLocal()

  private val hall = SiteArea(areaId = "a1", eventId = "e1", name = "Main hall")
  private val courtyard = SiteArea(areaId = "a2", eventId = "e1", name = "Courtyard")
  private val otherEventHall = hall.copy(eventId = "e2")

  /** Collects every list [SiteAreasRepository.observeAreas] emits for [eventId]. */
  private fun TestScope.collect(eventId: String): List<List<SiteArea>> {
    val emissions = mutableListOf<List<SiteArea>>()
    backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
      repository.observeAreas(eventId).collect { emissions.add(it) }
    }
    return emissions
  }

  /** Breaks if getNewId returns a blank or repeated identifier. */
  @Test
  fun getNewId_returnsUniqueNonBlankIds() {
    val first = repository.getNewId()

    assertTrue(first.isNotBlank())
    assertNotEquals(first, repository.getNewId())
  }

  /** Breaks if an added area is not returned, or getAreas stops filtering by event. */
  @Test
  fun addArea_thenGetAreasReturnsOnlyThoseOfTheEvent() = runTest {
    repository.addArea(hall)
    repository.addArea(courtyard)
    repository.addArea(otherEventHall)

    assertEquals(setOf(hall, courtyard), repository.getAreas("e1").toSet())
  }

  /** Breaks if adding an area whose identifier exists in its event is accepted. */
  @Test
  fun addArea_rejectsDuplicateId() = runTest {
    repository.addArea(hall)

    assertThrows(IllegalArgumentException::class.java) {
      runBlocking { repository.addArea(hall.copy(name = "Copy")) }
    }
  }

  /** Breaks if renameArea does not change the name, or renames the area of another event. */
  @Test
  fun renameArea_changesOnlyThatArea() = runTest {
    repository.addArea(hall)
    repository.addArea(otherEventHall)

    repository.renameArea("e1", "a1", "Ballroom")

    assertEquals(listOf(hall.copy(name = "Ballroom")), repository.getAreas("e1"))
    assertEquals(listOf(otherEventHall), repository.getAreas("e2"))
  }

  /** Breaks if renaming an absent area does not throw NoSuchElementException. */
  @Test
  fun renameArea_rejectsAbsentArea() {
    assertThrows(NoSuchElementException::class.java) {
      runBlocking { repository.renameArea("e1", "a1", "Ballroom") }
    }
  }

  /** Breaks if a blank new name is stored. */
  @Test
  fun renameArea_rejectsBlankName() = runTest {
    repository.addArea(hall)

    assertThrows(IllegalArgumentException::class.java) {
      runBlocking { repository.renameArea("e1", "a1", " ") }
    }
    assertEquals(listOf(hall), repository.getAreas("e1"))
  }

  /** Breaks if deleteArea leaves the area stored or removes another one. */
  @Test
  fun deleteArea_removesOnlyThatArea() = runTest {
    repository.addArea(hall)
    repository.addArea(courtyard)
    repository.addArea(otherEventHall)

    repository.deleteArea("e1", "a1")

    assertEquals(listOf(courtyard), repository.getAreas("e1"))
    assertEquals(listOf(otherEventHall), repository.getAreas("e2"))
  }

  /** Breaks if deleting an absent area does not throw NoSuchElementException. */
  @Test
  fun deleteArea_rejectsAbsentArea() {
    assertThrows(NoSuchElementException::class.java) {
      runBlocking { repository.deleteArea("e1", "a1") }
    }
  }

  /** Breaks if observeAreas misses an add, a rename or a delete, or emits for another event. */
  @Test
  fun observeAreas_emitsOncePerChangeOfTheEvent() = runTest {
    val emissions = collect("e1")

    repository.addArea(hall)
    repository.addArea(otherEventHall)
    repository.renameArea("e1", "a1", "Ballroom")
    repository.deleteArea("e1", "a1")

    assertEquals(
        listOf(emptyList(), listOf(hall), listOf(hall.copy(name = "Ballroom")), emptyList()),
        emissions,
    )
  }
}
