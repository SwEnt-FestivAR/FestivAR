// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.ar

import com.android.festivar.model.ar.HeadingSource
import com.android.festivar.model.authentication.AuthRepository
import com.android.festivar.model.datarepository.DataRepositoryLocal
import com.android.festivar.model.event.Event
import com.android.festivar.model.event.EventsRepositoryLocal
import com.android.festivar.model.event.role.Role
import com.android.festivar.model.map.area.SITE_AREA_NAME_MAX_LENGTH
import com.android.festivar.model.map.area.SiteArea
import com.android.festivar.model.map.area.SiteAreasRepository
import com.android.festivar.model.map.area.SiteAreasRepositoryLocal
import com.android.festivar.model.map.geometry.LocalPosition
import com.android.festivar.model.map.placedobject.PlacedObject
import com.android.festivar.model.map.placedobject.PlacedObjectKind
import com.android.festivar.model.map.placedobject.PlacedObjectsRepositoryLocal
import com.android.festivar.model.user.User
import io.mockk.mockk
import java.io.IOException
import java.time.ZonedDateTime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

private const val EVENT = "event-1"
private const val OWNER = "owner"
private const val ADMIN = "admin"
private const val VISITOR = "visitor"
private const val HALL = "hall"
private const val COURTYARD = "courtyard"

/** The areas of an event in the AR view: which objects are shown, and what writes an area. */
@OptIn(ExperimentalCoroutinesApi::class)
class ArViewModelAreasTest {
  private val dispatcher = UnconfinedTestDispatcher()
  private val screen = CoroutineScope(dispatcher)
  private val compass =
      object : HeadingSource {
        override val headings: Flow<Double> = MutableSharedFlow()
        override val reliable: Flow<Boolean> = MutableSharedFlow()
      }

  private val events =
      EventsRepositoryLocal(listOf(eventWith(OWNER to Role.OWNER, ADMIN to Role.ADMIN)))
  private val objects = PlacedObjectsRepositoryLocal()
  private val areas = SiteAreasRepositoryLocal()

  private val hall = SiteArea(HALL, EVENT, "Hall")
  private val courtyard = SiteArea(COURTYARD, EVENT, "Courtyard")
  private val mainStage = placed("main-stage", areaId = null)
  private val hallBar = placed("hall-bar", areaId = HALL)
  private val courtyardTent = placed("courtyard-tent", areaId = COURTYARD)

  private lateinit var viewModel: ArViewModel

  private val state
    get() = viewModel.uiState.value

  @Before
  fun setUp() {
    Dispatchers.setMain(dispatcher)
    runBlocking {
      areas.addArea(hall)
      areas.addArea(courtyard)
      listOf(mainStage, hallBar, courtyardTent).forEach { objects.addObject(it) }
    }
  }

  @After
  fun tearDown() {
    screen.cancel()
    Dispatchers.resetMain()
  }

  private fun eventWith(vararg roles: Pair<String, Role>): Event {
    val start = ZonedDateTime.now()
    return Event(
        eventId = EVENT,
        ownerId = OWNER,
        title = "Summer festival",
        members = roles.map { User(it.first) },
        roles = roles.toMap(),
        startDate = start,
        endDate = start.plusHours(2),
    )
  }

  private fun placed(id: String, areaId: String?) =
      PlacedObject(
          id,
          EVENT,
          id,
          PlacedObjectKind.STAGE,
          LocalPosition(1.0, 2.0),
          2.0,
          1.0,
          1.5,
          0.0,
          areaId = areaId,
      )

  /** Opens the screen of [user]: the view model starts following. */
  private fun show(user: String = OWNER, areasRepository: SiteAreasRepository? = areas) {
    val data =
        DataRepositoryLocal(
            authRepository = mockk<AuthRepository>(),
            eventsRepository = events,
            placedObjectsRepository = objects,
            siteAreasRepository = areasRepository,
        )
    viewModel = ArViewModel(EVENT, user, data, compass)
    screen.launch { viewModel.uiState.collect {} }
  }

  private fun placeAnchorIn(areaId: String?) {
    viewModel.onAreaChosen(areaId)
    viewModel.onPlaneFound()
    viewModel.onAnchorPlaced(null)
  }

  /**
   * Breaks if the areas of the event are not followed, or not given in the order of their names.
   */
  @Test
  fun theAreasOfTheEventAreFollowedInTheOrderOfTheirNames() {
    show()

    assertEquals(listOf(courtyard, hall), state.areas)
    runBlocking { areas.renameArea(EVENT, HALL, "Ballroom") }
    assertEquals(listOf(hall.copy(name = "Ballroom"), courtyard), state.areas)
  }

  /**
   * Breaks if the screen does not open on the default area, or shows there an object of another
   * area: each area has a layout of its own.
   */
  @Test
  fun theScreenOpensOnTheDefaultAreaWithItsObjectsOnly() {
    show()

    assertNull(state.selectedAreaId)
    assertEquals(listOf(mainStage), state.objects)
  }

  /** Breaks if choosing an area does not show its objects, and only them. */
  @Test
  fun choosingAnAreaShowsItsObjectsOnly() {
    show()

    viewModel.onAreaChosen(HALL)

    assertEquals(HALL, state.selectedAreaId)
    assertEquals(listOf(hallBar), state.objects)
    assertEquals(hall, state.selectedArea)
  }

  /**
   * Breaks if another area is drawn around the anchor of the room the user left, or keeps a turn, a
   * selection, an adding or a reference of that room: a new room needs an anchor of its own.
   */
  @Test
  fun choosingAnotherAreaDropsTheAnchorAndWhatHungFromIt() {
    show()
    viewModel.onAnchorReferenceChosen(mainStage.objectId)
    placeAnchorIn(null)
    viewModel.onHeadingNudged(10.0)
    viewModel.onObjectTapped(mainStage.objectId)
    viewModel.onAddRequested(PlacedObjectKind.TENT, "Tent")

    viewModel.onAreaChosen(HALL)

    assertEquals(ArPhase.PLANE_FOUND, state.phase)
    assertTrue(state.placements.isEmpty())
    assertEquals(0.0, state.headingOffsetDegrees, 0.0)
    assertNull(state.anchorHeadingDegrees)
    assertNull(state.selectedObjectId)
    assertNull(state.addingKind)
    assertNull(state.anchorReferenceId)
    assertEquals(LocalPosition(0.0, 0.0), state.anchorPlanPosition)
    assertEquals(GroundTap.PLACE_ANCHOR, state.groundTap)
  }

  /**
   * Breaks if an area chosen before the ground was seen claims the ground: the camera reports it
   * once, and the screen would skip the scanning.
   */
  @Test
  fun choosingAnAreaWhileScanningKeepsScanning() {
    show()

    viewModel.onAreaChosen(HALL)

    assertEquals(ArPhase.SCANNING, state.phase)
  }

  /** Breaks if choosing the area already shown drops its anchor. */
  @Test
  fun choosingTheAreaShownAgainKeepsItsAnchor() {
    show()
    placeAnchorIn(HALL)

    viewModel.onAreaChosen(HALL)

    assertEquals(ArPhase.ANCHOR_PLACED, state.phase)
  }

  /** Breaks if an area the event does not have can be chosen. */
  @Test
  fun anUnknownAreaCannotBeChosen() {
    show()

    viewModel.onAreaChosen("nowhere")

    assertNull(state.selectedAreaId)
    assertEquals(listOf(mainStage), state.objects)
  }

  /** Breaks if an object added in an area is stored in the default area, or in another one. */
  @Test
  fun anObjectAddedGoesToTheAreaShown() {
    show()
    placeAnchorIn(COURTYARD)
    viewModel.onAddRequested(PlacedObjectKind.BAR, "Drinks")

    viewModel.onGroundTapped(0.0, -1.0)

    val added = runBlocking { objects.getObjects(EVENT) }.single { it.name == "Drinks" }
    assertEquals(COURTYARD, added.areaId)
    assertTrue(state.objects.any { it.name == "Drinks" })
  }

  /** Breaks if the objects of another area follow their changes into the area shown. */
  @Test
  fun anObjectAddedToAnotherAreaIsNotShown() {
    show()
    viewModel.onAreaChosen(HALL)

    runBlocking { objects.addObject(placed("elsewhere", COURTYARD)) }

    assertEquals(listOf(hallBar), state.objects)
  }

  /** Breaks if the number of objects that go with an area is counted over the whole event. */
  @Test
  fun theObjectsOfAnAreaAreCounted() {
    show()

    assertEquals(1, state.objectCountIn(HALL))
    assertEquals(1, state.objectCountIn(null))
    assertEquals(0, state.objectCountIn("nowhere"))
  }

  /**
   * Breaks if the area shown, deleted on another phone, keeps showing its objects, or the user is
   * not told that the view went back to the default area.
   */
  @Test
  fun theAreaShownDeletedElsewhereFallsBackToTheDefaultAreaAndSaysSo() {
    show()
    placeAnchorIn(HALL)

    runBlocking { areas.deleteArea(EVENT, HALL) }

    assertNull(state.selectedAreaId)
    assertTrue(state.areaRemoved)
    assertEquals(listOf(mainStage), state.objects)
    assertEquals(ArPhase.PLANE_FOUND, state.phase)
    viewModel.onAreaRemovedShown()
    assertFalse(state.areaRemoved)
  }

  /** Breaks if another area deleted elsewhere moves the user out of the area shown. */
  @Test
  fun anotherAreaDeletedElsewhereKeepsTheAreaShown() {
    show()
    placeAnchorIn(HALL)

    runBlocking { areas.deleteArea(EVENT, COURTYARD) }

    assertEquals(HALL, state.selectedAreaId)
    assertFalse(state.areaRemoved)
    assertEquals(ArPhase.ANCHOR_PLACED, state.phase)
  }

  /** Breaks if the areas failing to load break the screen instead of leaving the default area. */
  @Test
  fun areasThatCannotBeReadLeaveTheDefaultArea() {
    val failing =
        object : SiteAreasRepository by areas {
          override fun observeAreas(eventId: String): Flow<List<SiteArea>> = flow {
            throw IOException("offline")
          }
        }
    show(areasRepository = failing)

    assertTrue(state.areas.isEmpty())
    assertEquals(listOf(mainStage), state.objects)
  }

  /** Breaks if the screen needs an areas repository to show the default area. */
  @Test
  fun withoutAnAreasRepositoryTheDefaultAreaIsShown() {
    show(areasRepository = null)

    assertTrue(state.areas.isEmpty())
    assertEquals(listOf(mainStage), state.objects)
  }

  // The name of an area.

  /** Breaks if a blank, too long or taken name is accepted, or a free one refused. */
  @Test
  fun aNameIsCheckedForBlanksLengthAndTheNamesOfTheOtherAreas() {
    show()

    assertEquals(AreaNameError.BLANK, state.areaNameError("  "))
    assertEquals(
        AreaNameError.TOO_LONG,
        state.areaNameError("a".repeat(SITE_AREA_NAME_MAX_LENGTH + 1)),
    )
    assertEquals(AreaNameError.TAKEN, state.areaNameError(" HALL "))
    assertNull(state.areaNameError("Garden"))
    assertNull(state.areaNameError(" ${"a".repeat(SITE_AREA_NAME_MAX_LENGTH)} "))
  }

  /** Breaks if an area cannot keep its own name, with another case, when renamed. */
  @Test
  fun anAreaMayKeepItsOwnName() {
    show()

    assertNull(state.areaNameError("hall", HALL))
    assertEquals(AreaNameError.TAKEN, state.areaNameError("hall", COURTYARD))
  }

  // Writing areas.

  /** Breaks if a new area is not stored with its trimmed name, or the user is not taken into it. */
  @Test
  fun anAreaCreatedIsStoredAndShown() {
    show()

    viewModel.onAreaCreated("  Garden ")

    val garden = runBlocking { areas.getAreas(EVENT) }.single { it.name == "Garden" }
    assertEquals(garden.areaId, state.selectedAreaId)
    assertTrue(state.objects.isEmpty())
  }

  /** Breaks if a name that breaks the rules reaches the repository. */
  @Test
  fun anAreaWithAWrongNameIsNotCreated() {
    show()

    viewModel.onAreaCreated("hall")
    viewModel.onAreaCreated(" ")

    assertEquals(2, runBlocking { areas.getAreas(EVENT) }.size)
  }

  /** Breaks if renaming an area does not store the trimmed name. */
  @Test
  fun anAreaRenamedIsStored() {
    show()

    viewModel.onAreaRenamed(HALL, " Ballroom ")

    assertEquals(
        "Ballroom",
        runBlocking { areas.getAreas(EVENT) }.single { it.areaId == HALL }.name,
    )
  }

  /** Breaks if an area can be renamed to the name of another, or an unknown area renamed. */
  @Test
  fun anAreaIsNotRenamedToATakenName() {
    show()

    viewModel.onAreaRenamed(COURTYARD, "Hall")
    viewModel.onAreaRenamed("nowhere", "Garden")

    assertEquals(setOf(hall, courtyard), runBlocking { areas.getAreas(EVENT) }.toSet())
  }

  /**
   * Breaks if deleting the area shown leaves the user in it, or says it was deleted elsewhere, or
   * leaves its objects behind.
   */
  @Test
  fun deletingTheAreaShownTakesTheUserToTheDefaultArea() {
    show()
    placeAnchorIn(HALL)

    viewModel.onAreaDeleted(HALL)

    assertNull(state.selectedAreaId)
    assertFalse(state.areaRemoved)
    assertEquals(listOf(courtyard), runBlocking { areas.getAreas(EVENT) })
    assertTrue(runBlocking { objects.getObjects(EVENT) }.none { it.areaId == HALL })
  }

  /** Breaks if deleting another area moves the user out of the area shown. */
  @Test
  fun deletingAnotherAreaKeepsTheAreaShown() {
    show()
    placeAnchorIn(HALL)

    viewModel.onAreaDeleted(COURTYARD)

    assertEquals(HALL, state.selectedAreaId)
    assertEquals(ArPhase.ANCHOR_PLACED, state.phase)
  }

  /**
   * Breaks if a user who may not edit the layout can create, rename or delete an area, even when
   * the screen still thinks they may: the role is read again before each write.
   */
  @Test
  fun aUserWhoMayNotEditTheLayoutWritesNoArea() {
    runBlocking { events.editEvent(EVENT, eventWith(OWNER to Role.OWNER, VISITOR to Role.VISITOR)) }
    show(user = VISITOR)

    viewModel.onAreaCreated("Garden")
    viewModel.onAreaRenamed(HALL, "Ballroom")
    viewModel.onAreaDeleted(HALL)

    assertEquals(setOf(hall, courtyard), runBlocking { areas.getAreas(EVENT) }.toSet())
  }

  /** Breaks if a demotion since the screen opened lets the user still write an area. */
  @Test
  fun aUserDemotedSinceTheScreenOpenedWritesNoArea() {
    show(user = ADMIN)
    assertTrue(state.canEditLayout)
    runBlocking { events.editEvent(EVENT, eventWith(OWNER to Role.OWNER, ADMIN to Role.VISITOR)) }

    viewModel.onAreaCreated("Garden")

    assertEquals(2, runBlocking { areas.getAreas(EVENT) }.size)
    assertTrue(state.writeFailed)
    assertFalse(state.canEditLayout)
  }

  /**
   * Breaks if an area written in an event deleted meanwhile is taken as a failed write, which "Try
   * again" could never fix, instead of an event that is gone.
   */
  @Test
  fun anAreaWrittenInAnEventDeletedMeanwhileFindsItGone() {
    show()
    runBlocking { events.deleteEvent(EVENT) }

    viewModel.onAreaCreated("Garden")

    assertTrue(state.isGone)
    assertFalse(state.writeFailed)
    assertEquals(2, runBlocking { areas.getAreas(EVENT) }.size)
  }

  /** Breaks if a failed write of an area is not said. */
  @Test
  fun aFailedAreaWriteIsSaid() {
    val failing =
        object : SiteAreasRepository by areas {
          override suspend fun addArea(area: SiteArea) {
            throw IOException("offline")
          }
        }
    show(areasRepository = failing)

    viewModel.onAreaCreated("Garden")

    assertTrue(state.writeFailed)
    assertNull(state.selectedAreaId)
  }
}
