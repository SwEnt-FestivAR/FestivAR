// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.model.map.placedobject

import com.android.festivar.model.map.geometry.LocalPosition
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
class PlacedObjectsRepositoryLocalTest {
  private val repository = PlacedObjectsRepositoryLocal()

  private val stage =
      PlacedObject(
          objectId = "o1",
          eventId = "e1",
          name = "Main stage",
          kind = PlacedObjectKind.STAGE,
          position = LocalPosition(0.0, 0.0),
          widthMeters = 20.0,
          depthMeters = 10.0,
          heightMeters = 6.0,
          rotationDegrees = 0.0,
      )
  private val tent = stage.copy(objectId = "o2", name = "Tent", kind = PlacedObjectKind.TENT)
  private val otherEventStage = stage.copy(eventId = "e2")

  /** Collects every list [PlacedObjectsRepository.observeObjects] emits for [eventId]. */
  private fun TestScope.collect(eventId: String): List<List<PlacedObject>> {
    val emissions = mutableListOf<List<PlacedObject>>()
    backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
      repository.observeObjects(eventId).collect { emissions.add(it) }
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

  /** Breaks if an added object is not returned by getObjects. */
  @Test
  fun addObject_thenGetObjectsReturnsIt() = runTest {
    repository.addObject(stage)
    repository.addObject(tent)

    assertEquals(setOf(stage, tent), repository.getObjects("e1").toSet())
  }

  /** Breaks if getObjects stops filtering by event. */
  @Test
  fun getObjects_leavesOutObjectsOfAnotherEvent() = runTest {
    repository.addObject(stage)
    repository.addObject(otherEventStage)

    assertEquals(listOf(stage), repository.getObjects("e1"))
  }

  /** Breaks if adding an object whose identifier exists in its event is accepted. */
  @Test
  fun addObject_rejectsDuplicateId() = runTest {
    repository.addObject(stage)

    assertThrows(IllegalArgumentException::class.java) {
      runBlocking { repository.addObject(stage.copy(name = "Copy")) }
    }
  }

  /** Breaks if the same identifier in two events is taken as a duplicate. */
  @Test
  fun addObject_acceptsSameIdInAnotherEvent() = runTest {
    repository.addObject(stage)
    repository.addObject(otherEventStage)

    assertEquals(listOf(otherEventStage), repository.getObjects("e2"))
  }

  /** Breaks if editObject does not replace the stored object. */
  @Test
  fun editObject_replacesTheObject() = runTest {
    repository.addObject(stage)
    val moved = stage.copy(position = LocalPosition(5.0, 3.0))

    repository.editObject(moved)

    assertEquals(listOf(moved), repository.getObjects("e1"))
  }

  /** Breaks if editObject changes an object with the same id in another event. */
  @Test
  fun editObject_leavesTheOtherEventUnchanged() = runTest {
    repository.addObject(stage)
    repository.addObject(otherEventStage)

    repository.editObject(stage.copy(name = "Renamed"))

    assertEquals(listOf(otherEventStage), repository.getObjects("e2"))
  }

  /** Breaks if editing an absent object does not throw NoSuchElementException. */
  @Test
  fun editObject_rejectsAbsentObject() {
    assertThrows(NoSuchElementException::class.java) {
      runBlocking { repository.editObject(stage) }
    }
  }

  /** Breaks if deleteObject leaves the object stored or removes another one. */
  @Test
  fun deleteObject_removesOnlyThatObject() = runTest {
    repository.addObject(stage)
    repository.addObject(tent)
    repository.addObject(otherEventStage)

    repository.deleteObject("e1", "o1")

    assertEquals(listOf(tent), repository.getObjects("e1"))
    assertEquals(listOf(otherEventStage), repository.getObjects("e2"))
  }

  /** Breaks if deleting an absent object does not throw NoSuchElementException. */
  @Test
  fun deleteObject_rejectsAbsentObject() {
    assertThrows(NoSuchElementException::class.java) {
      runBlocking { repository.deleteObject("e1", "o1") }
    }
  }

  /** Breaks if observeObjects does not emit the current list first. */
  @Test
  fun observeObjects_emitsCurrentListFirst() = runTest {
    repository.addObject(stage)

    assertEquals(listOf(listOf(stage)), collect("e1"))
  }

  /** Breaks if observeObjects misses an add, an edit or a delete. */
  @Test
  fun observeObjects_emitsOncePerChange() = runTest {
    val emissions = collect("e1")
    val moved = stage.copy(position = LocalPosition(1.0, 1.0))

    repository.addObject(stage)
    repository.editObject(moved)
    repository.deleteObject("e1", "o1")

    assertEquals(listOf(emptyList(), listOf(stage), listOf(moved), emptyList()), emissions)
  }

  /** Breaks if observeObjects emits for a change to another event. */
  @Test
  fun observeObjects_ignoresChangesToAnotherEvent() = runTest {
    val emissions = collect("e1")

    repository.addObject(otherEventStage)

    assertEquals(listOf(emptyList<PlacedObject>()), emissions)
  }
}
