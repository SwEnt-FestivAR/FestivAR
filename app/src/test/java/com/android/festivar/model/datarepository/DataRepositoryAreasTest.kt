// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.model.datarepository

import com.android.festivar.model.authentication.AuthRepository
import com.android.festivar.model.map.area.SiteArea
import com.android.festivar.model.map.area.SiteAreasRepository
import com.android.festivar.model.map.area.SiteAreasRepositoryLocal
import com.android.festivar.model.map.geometry.LocalPosition
import com.android.festivar.model.map.placedobject.PlacedObject
import com.android.festivar.model.map.placedobject.PlacedObjectKind
import com.android.festivar.model.map.placedobject.PlacedObjectsRepositoryLocal
import io.mockk.mockk
import java.io.IOException
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** The areas of a site as [DataRepository] writes them: unique names, and no object orphaned. */
class DataRepositoryAreasTest {
  private val areas = SiteAreasRepositoryLocal()
  private val objects = PlacedObjectsRepositoryLocal()
  private val hall = SiteArea("a1", "e1", "Main hall")
  private val courtyard = SiteArea("a2", "e1", "Courtyard")

  private fun repositoryWith(
      areasRepository: SiteAreasRepository? = areas,
      withObjects: Boolean = true,
  ) =
      DataRepositoryLocal(
          mockk<AuthRepository>(),
          placedObjectsRepository = if (withObjects) objects else null,
          siteAreasRepository = areasRepository,
      )

  private val data = repositoryWith()

  /** An object of the event `e1`, in [areaId]. */
  private fun objectIn(objectId: String, areaId: String?) =
      PlacedObject(
          objectId = objectId,
          eventId = "e1",
          name = "Stage",
          kind = PlacedObjectKind.STAGE,
          position = LocalPosition(0.0, 0.0),
          widthMeters = 4.0,
          depthMeters = 4.0,
          heightMeters = 2.0,
          rotationDegrees = 0.0,
          areaId = areaId,
      )

  /** An areas repository that behaves like [delegate], except that deleting an area fails. */
  private class BrokenDeleteAreas(private val delegate: SiteAreasRepository) :
      SiteAreasRepository by delegate {
    override suspend fun deleteArea(eventId: String, areaId: String) {
      throw IOException("Simulated failure")
    }
  }

  /** Breaks if the local data repository is built without an areas repository by default. */
  @Test
  fun defaultAreasRepository_isLocal() {
    assertTrue(DataRepositoryLocal(mockk()).siteAreasRepository is SiteAreasRepositoryLocal)
  }

  /** Breaks if addArea does not store the area. */
  @Test
  fun addArea_storesTheArea() = runTest {
    data.addArea(hall)

    assertEquals(listOf(hall), areas.getAreas("e1"))
  }

  /** Breaks if a name already taken, with other spaces around it or another case, is accepted. */
  @Test
  fun addArea_rejectsANameTakenInTheEventWhateverItsCaseAndSpaces() = runTest {
    data.addArea(hall)

    assertThrows(IllegalArgumentException::class.java) {
      runBlocking { data.addArea(SiteArea("a2", "e1", " MAIN HALL ")) }
    }
    assertEquals(listOf(hall), areas.getAreas("e1"))
  }

  /** Breaks if the names of two events are compared with each other. */
  @Test
  fun addArea_acceptsANameTakenInAnotherEvent() = runTest {
    data.addArea(hall)

    data.addArea(hall.copy(eventId = "e2"))

    assertEquals(listOf(hall.copy(eventId = "e2")), areas.getAreas("e2"))
  }

  /** Breaks if renameArea does not store the new name. */
  @Test
  fun renameArea_storesTheNewName() = runTest {
    data.addArea(hall)

    data.renameArea("e1", "a1", "Ballroom")

    assertEquals(listOf(hall.copy(name = "Ballroom")), areas.getAreas("e1"))
  }

  /** Breaks if an area cannot keep its own name with another case. */
  @Test
  fun renameArea_acceptsItsOwnNameInAnotherCase() = runTest {
    data.addArea(hall)

    data.renameArea("e1", "a1", "MAIN HALL")

    assertEquals(listOf(hall.copy(name = "MAIN HALL")), areas.getAreas("e1"))
  }

  /** Breaks if an area can be renamed to the name of another area of the event. */
  @Test
  fun renameArea_rejectsTheNameOfAnotherArea() = runTest {
    data.addArea(hall)
    data.addArea(courtyard)

    assertThrows(IllegalArgumentException::class.java) {
      runBlocking { data.renameArea("e1", "a2", "main hall") }
    }
    assertEquals(setOf(hall, courtyard), areas.getAreas("e1").toSet())
  }

  /** Breaks if an area writer runs without an areas repository instead of saying so. */
  @Test
  fun areaWrites_withoutAnAreasRepository_throwIllegalState() {
    val bare = repositoryWith(areasRepository = null)

    assertThrows(IllegalStateException::class.java) { runBlocking { bare.addArea(hall) } }
    assertThrows(IllegalStateException::class.java) {
      runBlocking { bare.renameArea("e1", "a1", "Ballroom") }
    }
    assertThrows(IllegalStateException::class.java) { runBlocking { bare.deleteArea("e1", "a1") } }
  }

  /** Breaks if deleting an area leaves one of its objects, or deletes an object of another area. */
  @Test
  fun deleteArea_deletesTheAreaAndItsObjectsOnly() = runTest {
    data.addArea(hall)
    data.addArea(courtyard)
    objects.addObject(objectIn("o1", "a1"))
    objects.addObject(objectIn("o2", "a2"))
    objects.addObject(objectIn("o3", null))

    data.deleteArea("e1", "a1")

    assertEquals(listOf(courtyard), areas.getAreas("e1"))
    assertEquals(
        setOf(objectIn("o2", "a2"), objectIn("o3", null)),
        objects.getObjects("e1").toSet(),
    )
  }

  /** Breaks if deleting an area that does not exist deletes the objects that name it. */
  @Test
  fun deleteArea_unknownArea_throwsAndDeletesNothing() = runTest {
    objects.addObject(objectIn("o1", "a1"))

    assertThrows(NoSuchElementException::class.java) { runBlocking { data.deleteArea("e1", "a1") } }
    assertEquals(listOf(objectIn("o1", "a1")), objects.getObjects("e1"))
  }

  /** Breaks if the objects deleted before the area failed to be deleted are not put back. */
  @Test
  fun deleteArea_failingWrite_putsTheObjectsBack() = runTest {
    val broken = repositoryWith(areasRepository = BrokenDeleteAreas(areas))
    areas.addArea(hall)
    objects.addObject(objectIn("o1", "a1"))

    assertThrows(IOException::class.java) { runBlocking { broken.deleteArea("e1", "a1") } }

    assertEquals(listOf(hall), areas.getAreas("e1"))
    assertEquals(listOf(objectIn("o1", "a1")), objects.getObjects("e1"))
  }

  /** Breaks if deleting an area needs a placed objects repository to be configured. */
  @Test
  fun deleteArea_withoutAPlacedObjectsRepository_stillDeletesTheArea() = runTest {
    val withoutObjects = repositoryWith(withObjects = false)
    areas.addArea(hall)

    withoutObjects.deleteArea("e1", "a1")

    assertTrue(areas.getAreas("e1").isEmpty())
  }
}
