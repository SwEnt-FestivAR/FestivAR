// Co-authored-by: Claude Fable 5.2 <noreply@anthropic.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: OpenAI Codex <noreply@openai.com>
package com.android.festivar.ui.ar

import com.android.festivar.model.ar.HeadingSource
import com.android.festivar.model.ar.ObjectSize
import com.android.festivar.model.authentication.AuthRepository
import com.android.festivar.model.datarepository.DataRepositoryLocal
import com.android.festivar.model.event.Event
import com.android.festivar.model.event.EventsRepository
import com.android.festivar.model.event.EventsRepositoryLocal
import com.android.festivar.model.event.role.Role
import com.android.festivar.model.map.Location
import com.android.festivar.model.map.geometry.GeoPosition
import com.android.festivar.model.map.geometry.LocalPosition
import com.android.festivar.model.map.placedobject.PlacedObject
import com.android.festivar.model.map.placedobject.PlacedObjectKind
import com.android.festivar.model.map.placedobject.PlacedObjectsRepository
import com.android.festivar.model.map.placedobject.PlacedObjectsRepositoryLocal
import com.android.festivar.model.user.User
import io.mockk.coEvery
import io.mockk.mockk
import java.time.ZonedDateTime
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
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
private const val STAFF = "staff"
private const val VISITOR = "visitor"
private const val STRANGER = "stranger"
private const val DELTA = 1e-9

/** The heading of an anchor that faces east. */
private const val EAST = 90.0

/** The declination the tests give Lausanne, about what it is there. */
private const val LAUSANNE_DECLINATION = 3.0

@OptIn(ExperimentalCoroutinesApi::class)
class ArViewModelTest {
  private val dispatcher = UnconfinedTestDispatcher()

  /** Collects the state as the screen does while it is shown. */
  private val screen = CoroutineScope(dispatcher)

  private val headings = MutableSharedFlow<Double>(extraBufferCapacity = 1)
  private val reliability = MutableSharedFlow<Boolean>(extraBufferCapacity = 1)
  private val compass =
      object : HeadingSource {
        override val headings: Flow<Double> = this@ArViewModelTest.headings
        override val reliable: Flow<Boolean> = reliability
      }

  private val lausanne = GeoPosition(46.52, 6.63)

  private val roles =
      mapOf(OWNER to Role.OWNER, ADMIN to Role.ADMIN, STAFF to Role.STAFF, VISITOR to Role.VISITOR)
  private val events = EventsRepositoryLocal(listOf(eventWith(roles)))
  private val objects = PlacedObjectsRepositoryLocal()

  private val stage = placed("stage", PlacedObjectKind.STAGE, LocalPosition(0.0, 5.0))
  private val tent = placed("tent", PlacedObjectKind.TENT, LocalPosition(3.0, 0.0))

  private lateinit var viewModel: ArViewModel

  private val state
    get() = viewModel.uiState.value

  @Before
  fun setUp() {
    Dispatchers.setMain(dispatcher)
    viewModel = ArViewModel(EVENT, OWNER, data(), compass)
  }

  @After
  fun tearDown() {
    screen.cancel()
    Dispatchers.resetMain()
  }

  private fun eventWith(roles: Map<String, Role>): Event {
    val start = ZonedDateTime.now()
    return Event(
        eventId = EVENT,
        ownerId = OWNER,
        title = "Summer festival",
        members = roles.keys.map { User(it) },
        roles = roles,
        startDate = start,
        endDate = start.plusHours(2),
    )
  }

  private fun placed(id: String, kind: PlacedObjectKind, position: LocalPosition) =
      PlacedObject(id, EVENT, id, kind, position, 2.0, 1.0, 1.5, 0.0)

  private fun data(placedObjects: PlacedObjectsRepository? = objects) =
      DataRepositoryLocal(
          authRepository = mockk<AuthRepository>(),
          eventsRepository = events,
          placedObjectsRepository = placedObjects,
      )

  /** Opens the screen of [user] with [placedObjects]: the view model starts following. */
  private fun show(user: String = OWNER, placedObjects: PlacedObjectsRepository? = objects) {
    viewModel = ArViewModel(EVENT, user, data(placedObjects), compass)
    screen.launch { viewModel.uiState.collect {} }
  }

  private fun store(vararg placedObjects: PlacedObject) = runBlocking {
    placedObjects.forEach { objects.addObject(it) }
  }

  private fun placeAnchor(heading: Double? = null) {
    viewModel.onPlaneFound()
    viewModel.onAnchorPlaced(heading)
  }

  private fun placementOf(id: String) = state.placements.single { it.objectId == id }

  // The steps of the anchor.

  /** Breaks if the screen opens anywhere else than looking for the ground, with its hint. */
  @Test
  fun theScreenStartsScanningWithItsHint() {
    assertEquals(ArUiState(phase = ArPhase.SCANNING, failed = false), state)
    assertTrue(state.showsHint)
  }

  /** Breaks if seeing the ground does not end the scanning. */
  @Test
  fun seeingTheGroundEndsTheScanning() {
    viewModel.onPlaneFound()

    assertEquals(ArPhase.PLANE_FOUND, state.phase)
  }

  /** Breaks if a tap on the ground does not count as an anchor placed. */
  @Test
  fun tappingTheGroundPlacesTheAnchor() {
    placeAnchor()

    assertEquals(ArPhase.ANCHOR_PLACED, state.phase)
  }

  /**
   * Breaks if an anchor is refused because the plane was not reported first: the tap and the plane
   * come from the same frame, in no promised order.
   */
  @Test
  fun anAnchorPlacedBeforeThePlaneIsReportedCounts() {
    viewModel.onAnchorPlaced(null)

    assertEquals(ArPhase.ANCHOR_PLACED, state.phase)
  }

  /**
   * Breaks if the ground seen again, which happens on every frame, takes the placed anchor back to
   * "tap the ground".
   */
  @Test
  fun seeingTheGroundAgainKeepsThePlacedAnchor() {
    placeAnchor()
    viewModel.onPlaneFound()

    assertEquals(ArPhase.ANCHOR_PLACED, state.phase)
  }

  /** Breaks if moving the anchor with a second tap leaves the placed state. */
  @Test
  fun tappingAgainKeepsTheAnchorPlaced() {
    placeAnchor()
    viewModel.onAnchorPlaced(null)

    assertEquals(ArPhase.ANCHOR_PLACED, state.phase)
  }

  /**
   * Breaks if a session that failed says nothing, keeps a hint about a camera that does not run, or
   * keeps showing an anchor that went with it.
   */
  @Test
  fun aFailedSessionIsFlaggedLosesItsAnchorAndHidesTheHint() {
    placeAnchor()
    viewModel.onSessionFailed()

    assertTrue(state.failed)
    assertEquals(ArPhase.SCANNING, state.phase)
    assertFalse(state.showsHint)
  }

  /**
   * Breaks if a new session, after a rotation for instance, keeps the anchor of the session before
   * it.
   */
  @Test
  fun aNewSessionStartsScanning() {
    placeAnchor()
    viewModel.onSessionStarted()

    assertEquals(ArPhase.SCANNING, state.phase)
  }

  /**
   * Breaks if a failure outlives the session that had it: after a rotation the new camera would
   * stay under the failure message, with no hint.
   */
  @Test
  fun aNewSessionClearsTheFailure() {
    viewModel.onSessionFailed()
    viewModel.onSessionStarted()

    assertFalse(state.failed)
    assertTrue(state.showsHint)
  }

  /**
   * Breaks if a session that recovers by itself, when the other app lets the camera go, stays under
   * the failure message until the user thinks of "Try again".
   */
  @Test
  fun aSessionThatRunsAgainClearsTheFailure() {
    viewModel.onSessionFailed()
    viewModel.onSessionResumed()

    assertEquals(ArUiState(), state)
  }

  /**
   * Breaks if an ordinary return to the app, which also resumes the session, takes the placed
   * anchor back to scanning.
   */
  @Test
  fun aSessionThatResumesWithoutAFailureKeepsItsAnchor() {
    placeAnchor()
    viewModel.onSessionResumed()

    assertEquals(ArPhase.ANCHOR_PLACED, state.phase)
  }

  /**
   * Breaks if a report of the session that failed, a last frame for instance, shows the ground or
   * an anchor under the failure message.
   */
  @Test
  fun whatAFailedSessionStillReportsIsIgnored() {
    viewModel.onSessionFailed()
    viewModel.onPlaneFound()
    viewModel.onAnchorPlaced(EAST)

    assertEquals(ArUiState(failed = true), state)
  }

  /** Breaks if "Try again" leaves the failure message up. */
  @Test
  fun tryingAgainTakesTheMessageDownAndStartsOver() {
    viewModel.onPlaneFound()
    viewModel.onSessionFailed()
    viewModel.onRetry()

    assertEquals(ArUiState(), state)
  }

  /** Breaks if a failure after a failure is lost, for instance because the first was retried. */
  @Test
  fun aSecondFailureIsFlaggedAgain() {
    viewModel.onSessionFailed()
    viewModel.onRetry()
    viewModel.onSessionFailed()

    assertTrue(state.failed)
  }

  /**
   * Breaks if a new session forgets what does not belong to a session: the objects and the filter
   * would vanish after a rotation.
   */
  @Test
  fun aNewSessionKeepsTheObjectsAndTheFilter() {
    store(stage)
    show()
    viewModel.onKindToggled(PlacedObjectKind.STAGE)
    placeAnchor(EAST)

    viewModel.onSessionStarted()

    assertEquals(listOf(stage), state.objects)
    assertEquals(setOf(PlacedObjectKind.STAGE), state.kindFilter)
    assertNull(state.anchorHeadingDegrees)
  }

  // The objects.

  /** Breaks if the objects of the event are not read once the screen is shown. */
  @Test
  fun theObjectsOfTheEventAreShown() {
    store(stage, tent)
    show()

    assertEquals(setOf(stage, tent), state.objects.toSet())
    assertFalse(state.objectsUnavailable)
  }

  /** Breaks if the objects are read before the screen is shown, while nobody looks at them. */
  @Test
  fun nothingIsReadBeforeTheScreenIsShown() {
    store(stage)

    assertTrue(state.objects.isEmpty())
  }

  /** Breaks if an object added while the screen is open is not drawn without a new anchor. */
  @Test
  fun anObjectAddedMeanwhileIsDrawn() {
    show()
    placeAnchor(0.0)

    store(stage)

    assertEquals(listOf("stage"), state.placements.map { it.objectId })
  }

  /** Breaks if an object moved meanwhile stays where it was. */
  @Test
  fun anObjectEditedMeanwhileMoves() {
    store(stage)
    show()
    placeAnchor(0.0)

    runBlocking { objects.editObject(stage.copy(position = LocalPosition(0.0, 8.0))) }

    assertEquals(-8.0, placementOf("stage").placement.z, DELTA)
  }

  /** Breaks if an object deleted meanwhile stays drawn. */
  @Test
  fun anObjectDeletedMeanwhileLeaves() {
    store(stage, tent)
    show()
    placeAnchor(0.0)

    runBlocking { objects.deleteObject(EVENT, "stage") }

    assertEquals(listOf("tent"), state.placements.map { it.objectId })
  }

  /** Breaks if an app without a placed objects repository crashes or shows no error. */
  @Test
  fun aMissingRepositoryGivesNoObjectsAndAnError() {
    show(placedObjects = null)

    assertTrue(state.objects.isEmpty())
    assertTrue(state.objectsUnavailable)
  }

  /** Breaks if a repository that fails crashes the screen or keeps stale objects. */
  @Test
  fun aFailingRepositoryGivesNoObjectsAndAnError() {
    val failing =
        object : PlacedObjectsRepository by objects {
          override fun observeObjects(eventId: String): Flow<List<PlacedObject>> = flow {
            emit(listOf(stage))
            throw IllegalStateException("offline")
          }
        }
    show(placedObjects = failing)

    assertTrue(state.objects.isEmpty())
    assertTrue(state.objectsUnavailable)
  }

  /** Breaks if nothing is drawn before an anchor gives the objects a place. */
  @Test
  fun noObjectIsPlacedBeforeTheAnchor() {
    store(stage)
    show()

    assertTrue(state.placements.isEmpty())
  }

  /** Breaks if a placement does not carry the name and size of its object. */
  @Test
  fun aPlacementCarriesTheNameAndSize() {
    store(stage)
    show()
    placeAnchor(0.0)

    val placement = placementOf("stage")
    assertEquals("stage", placement.name)
    assertEquals(ObjectSize(2.0, 1.0, 1.5), placement.size)
  }

  // The filter.

  /** Breaks if an empty filter hides anything. */
  @Test
  fun withoutAFilterEveryKindIsVisible() {
    store(stage, tent)
    show()

    assertEquals(setOf(stage, tent), state.visibleObjects.toSet())
  }

  /** Breaks if choosing a kind does not show that kind alone. */
  @Test
  fun choosingAKindShowsOnlyThatKind() {
    store(stage, tent)
    show()

    viewModel.onKindToggled(PlacedObjectKind.TENT)

    assertEquals(listOf(tent), state.visibleObjects)
  }

  /** Breaks if toggling a chosen kind again does not take it out of the filter. */
  @Test
  fun togglingAKindAgainShowsEveryKind() {
    store(stage, tent)
    show()
    viewModel.onKindToggled(PlacedObjectKind.TENT)

    viewModel.onKindToggled(PlacedObjectKind.TENT)

    assertTrue(state.kindFilter.isEmpty())
    assertEquals(2, state.visibleObjects.size)
  }

  /** Breaks if the filter does not reach what the camera draws. */
  @Test
  fun theFilterAppliesToThePlacements() {
    store(stage, tent)
    show()
    placeAnchor(0.0)

    viewModel.onKindToggled(PlacedObjectKind.STAGE)

    assertEquals(listOf("stage"), state.placements.map { it.objectId })
  }

  // The selection.

  /** Breaks if a tapped object is not selected. */
  @Test
  fun tappingAnObjectSelectsIt() {
    store(stage, tent)
    show()

    viewModel.onObjectTapped("tent")

    assertEquals(tent, state.selectedObject)
  }

  /** Breaks if tapping the selected object again does not clear the selection. */
  @Test
  fun tappingTheSelectedObjectAgainClearsIt() {
    store(stage)
    show()
    viewModel.onObjectTapped("stage")

    viewModel.onObjectTapped("stage")

    assertNull(state.selectedObjectId)
  }

  /** Breaks if the placement of the selected object is not marked, or another one is. */
  @Test
  fun theSelectedPlacementIsMarked() {
    store(stage, tent)
    show()
    placeAnchor(0.0)

    viewModel.onObjectTapped("tent")

    assertTrue(placementOf("tent").selected)
    assertFalse(placementOf("stage").selected)
  }

  /** Breaks if the selection outlives its object. */
  @Test
  fun theSelectionClearsWhenItsObjectIsDeleted() {
    store(stage)
    show()
    viewModel.onObjectTapped("stage")

    runBlocking { objects.deleteObject(EVENT, "stage") }

    assertNull(state.selectedObjectId)
  }

  /** Breaks if a selected object that the filter hides stays selected. */
  @Test
  fun theSelectionClearsWhenItsObjectIsFilteredOut() {
    store(stage, tent)
    show()
    viewModel.onObjectTapped("stage")

    viewModel.onKindToggled(PlacedObjectKind.TENT)

    assertNull(state.selectedObjectId)
  }

  /**
   * Breaks if a kind whose last object was deleted stays in the filter: its chip is gone, so the
   * other objects would stay hidden with no way to bring them back.
   */
  @Test
  fun aFilteredKindWhoseLastObjectLeavesNoLongerHidesTheOthers() {
    store(stage, tent)
    show()
    placeAnchor(0.0)
    viewModel.onKindToggled(PlacedObjectKind.STAGE)

    runBlocking { objects.deleteObject(EVENT, "stage") }

    assertEquals(emptySet<PlacedObjectKind>(), state.kindFilter)
    assertEquals(listOf("tent"), state.placements.map { it.objectId })
  }

  /** Breaks if the filter loses a kind that still has an object when another object leaves. */
  @Test
  fun aFilteredKindThatStillHasAnObjectStaysInTheFilter() {
    store(stage, tent)
    show()
    viewModel.onKindToggled(PlacedObjectKind.STAGE)

    runBlocking { objects.deleteObject(EVENT, "tent") }

    assertEquals(setOf(PlacedObjectKind.STAGE), state.kindFilter)
  }

  /**
   * Breaks if the screen cannot tell objects not read yet from an event without objects, or a
   * failed read from a read still running.
   */
  @Test
  fun theObjectsAreMarkedAsLoadedOnceReadOrFailed() {
    assertFalse(state.objectsLoaded)

    show()
    assertTrue(state.objectsLoaded)
    assertEquals(emptyList<PlacedObject>(), state.objects)

    show(placedObjects = null)
    assertTrue(state.objectsLoaded)
    assertTrue(state.objectsUnavailable)
  }

  // What the anchor stands at.

  /**
   * Breaks if a site without objects cannot be anchored, or is not anchored at its origin: an
   * object stored afterwards 5 m north of the origin would not be 5 m in front of an anchor that
   * faces north.
   */
  @Test
  fun aSiteWithoutObjectsIsAnchoredAtItsOrigin() {
    show()
    assertNull(state.anchorReference)

    placeAnchor(0.0)
    store(stage)

    assertEquals(LocalPosition(0.0, 0.0), state.anchorPlanPosition)
    assertEquals(0.0, placementOf("stage").placement.x, DELTA)
    assertEquals(-5.0, placementOf("stage").placement.z, DELTA)
  }

  /** Breaks if an object the event does not have can be chosen, on an empty site for instance. */
  @Test
  fun anObjectTheEventDoesNotHaveCannotBeChosenAsReference() {
    show()

    viewModel.onAnchorReferenceChosen("stage")

    assertNull(state.anchorReferenceId)
  }

  /**
   * Breaks if an anchor placed at an object is not taken to stand where that object is on the plan:
   * the object would not be drawn at the anchor, and the others not around it.
   */
  @Test
  fun anAnchorPlacedAtAnObjectDrawsThatObjectAtTheAnchorAndTheOthersAroundIt() {
    store(stage, tent)
    show()
    viewModel.onAnchorReferenceChosen("stage")
    assertEquals(stage, state.anchorReference)

    placeAnchor(0.0)

    assertEquals(stage.position, state.anchorPlanPosition)
    assertEquals(0.0, placementOf("stage").placement.x, DELTA)
    assertEquals(0.0, placementOf("stage").placement.z, DELTA)
    // The tent is 3 m east and 5 m south of the stage: to the right of an anchor that faces north,
    // and behind it.
    assertEquals(3.0, placementOf("tent").placement.x, DELTA)
    assertEquals(5.0, placementOf("tent").placement.z, DELTA)
  }

  /** Breaks if choosing the origin again after an object still anchors at the object. */
  @Test
  fun choosingTheOriginAgainAnchorsAtTheOrigin() {
    store(stage)
    show()
    viewModel.onAnchorReferenceChosen("stage")

    viewModel.onAnchorReferenceChosen(null)
    placeAnchor(0.0)

    assertEquals(LocalPosition(0.0, 0.0), state.anchorPlanPosition)
  }

  /**
   * Breaks if a reference deleted before the tap is still used, or the screen keeps naming it: the
   * anchor would be placed at an object that has no position any more.
   */
  @Test
  fun aReferenceDeletedBeforeTheTapGivesWayToTheOrigin() {
    store(stage, tent)
    show()
    viewModel.onAnchorReferenceChosen("stage")

    runBlocking { objects.deleteObject(EVENT, "stage") }
    placeAnchor(0.0)

    assertNull(state.anchorReferenceId)
    assertEquals(LocalPosition(0.0, 0.0), state.anchorPlanPosition)
  }

  /**
   * Breaks if the anchor follows its reference once placed: moving or deleting that object from
   * another phone would shift every other object under the user.
   */
  @Test
  fun aReferenceMovedOrDeletedAfterTheTapLeavesTheOthersWhereTheyAre() {
    store(stage, tent)
    show()
    viewModel.onAnchorReferenceChosen("stage")
    placeAnchor(0.0)
    val before = placementOf("tent").placement

    runBlocking { objects.editObject(stage.copy(position = LocalPosition(40.0, 40.0))) }
    assertEquals(before, placementOf("tent").placement)
    assertEquals(40.0, placementOf("stage").placement.x, DELTA)

    runBlocking { objects.deleteObject(EVENT, "stage") }
    assertEquals(before, placementOf("tent").placement)
  }

  /**
   * Breaks if the reference can be changed under a placed anchor, which would say the user stands
   * somewhere else without anything moving, or if it cannot be changed while the anchor is placed
   * again.
   */
  @Test
  fun theReferenceIsChosenBeforeTheAnchorAndWhileItIsPlacedAgain() {
    store(stage, tent)
    show()
    placeAnchor(0.0)
    assertFalse(state.canChooseAnchorReference)

    viewModel.onAnchorReferenceChosen("tent")
    assertNull(state.anchorReferenceId)

    viewModel.onRealignRequested()
    assertTrue(state.canChooseAnchorReference)
    viewModel.onAnchorReferenceChosen("tent")
    viewModel.onAnchorPlaced(0.0)

    assertEquals(tent.position, state.anchorPlanPosition)
  }

  /** Breaks if a new AR session forgets what the user said they stand at. */
  @Test
  fun aNewSessionKeepsTheChosenReference() {
    store(stage)
    show()
    viewModel.onAnchorReferenceChosen("stage")
    placeAnchor(0.0)

    viewModel.onSessionStarted()

    assertEquals("stage", state.anchorReferenceId)
    assertTrue(state.canChooseAnchorReference)
  }

  // The heading.

  /** Breaks if the latest heading of the compass is not kept for the camera. */
  @Test
  fun theLatestCompassHeadingIsKept() {
    show()

    headings.tryEmit(10.0)
    headings.tryEmit(20.0)

    assertEquals(20.0, state.compassHeadingDegrees!!, DELTA)
    assertFalse(state.headingUnknown)
  }

  /**
   * Breaks if the heading of the anchor is not used to turn the plan: an object 5 m north of an
   * anchor that faces east is 5 m to its left.
   */
  @Test
  fun anObjectNorthOfAnAnchorFacingEastIsOnItsLeft() {
    store(stage)
    show()

    placeAnchor(EAST)

    val placement = placementOf("stage").placement
    assertEquals(-5.0, placement.x, DELTA)
    assertEquals(0.0, placement.z, DELTA)
  }

  /** Breaks if an anchor placed with a compass heading still asks to turn the layout by hand. */
  @Test
  fun anAnchorPlacedWithAHeadingKnowsItsHeading() {
    placeAnchor(EAST)

    assertFalse(state.headingUnknown)
  }

  /** Breaks if a nudge by the user does not turn the layout, on top of the anchor heading. */
  @Test
  fun aNudgeTurnsTheLayout() {
    placeAnchor(EAST)

    viewModel.onHeadingNudged(5.0)

    assertEquals(95.0, state.effectiveHeadingDegrees, DELTA)
  }

  /**
   * Breaks if moving an anchor that had a compass heading loses the turn added by hand: it corrects
   * the compass, which is as wrong at the new place.
   */
  @Test
  fun aNudgeIsKeptFromOneAnchorWithACompassHeadingToTheNext() {
    placeAnchor(EAST)
    viewModel.onHeadingNudged(5.0)

    viewModel.onRealignRequested()
    viewModel.onAnchorPlaced(0.0)

    assertEquals(5.0, state.effectiveHeadingDegrees, DELTA)
  }

  /**
   * Breaks if the turn given by hand to an anchor without a compass heading is added to the compass
   * heading of the next anchor, which would turn the whole layout by it.
   */
  @Test
  fun aNudgeGivenWithoutACompassDoesNotTurnAnAnchorThatHasOne() {
    placeAnchor(null)
    viewModel.onHeadingNudged(120.0)

    viewModel.onRealignRequested()
    viewModel.onAnchorPlaced(EAST)

    assertEquals(EAST, state.effectiveHeadingDegrees, DELTA)
  }

  /**
   * Breaks if a turn added by hand in one AR session is applied in the next one, whose anchor faces
   * another direction, or to an anchor placed without a compass heading.
   */
  @Test
  fun aNudgeDoesNotOutliveItsSessionOrReachAnAnchorWithoutACompass() {
    placeAnchor(EAST)
    viewModel.onHeadingNudged(5.0)
    viewModel.onSessionStarted()
    placeAnchor(EAST)
    assertEquals(EAST, state.effectiveHeadingDegrees, DELTA)

    viewModel.onHeadingNudged(5.0)
    viewModel.onRealignRequested()
    viewModel.onAnchorPlaced(null)
    assertEquals(0.0, state.effectiveHeadingDegrees, DELTA)
  }

  /** Breaks if a nudge below north is not brought back within 0 and 360. */
  @Test
  fun aNudgeBelowNorthWraps() {
    placeAnchor(0.0)

    viewModel.onHeadingNudged(-10.0)

    assertEquals(350.0, state.effectiveHeadingDegrees, DELTA)
  }

  /**
   * Breaks if an anchor placed without a compass does not say its heading is unknown, or draws
   * nothing: the objects take heading 0, so north of the plan is in front of the anchor.
   */
  @Test
  fun withoutACompassTheLayoutUsesHeadingZero() {
    store(stage)
    show()

    placeAnchor(null)

    assertTrue(state.headingUnknown)
    assertEquals(-5.0, placementOf("stage").placement.z, DELTA)
  }

  /** Breaks if the user cannot turn a layout placed without a compass by hand. */
  @Test
  fun withoutACompassANudgeStillTurnsTheLayout() {
    placeAnchor(null)

    viewModel.onHeadingNudged(-5.0)

    assertEquals(355.0, state.effectiveHeadingDegrees, DELTA)
  }

  /** Breaks if a compass that never gave a heading is not reported before the anchor. */
  @Test
  fun aCompassThatGaveNothingIsReported() {
    show()

    assertTrue(state.headingUnknown)
  }

  /**
   * Breaks if the compass saying it cannot be trusted does not reach the state, or if it saying it
   * can again does not clear it: the user would not be asked to calibrate, or asked for good.
   */
  @Test
  fun theReliabilityOfTheCompassReachesTheState() {
    show()

    reliability.tryEmit(false)
    assertTrue(state.compassUnreliable)

    reliability.tryEmit(true)
    assertFalse(state.compassUnreliable)
  }

  // The declination.

  /**
   * Opens the screen of the owner of the event, stored at [location], or not stored at all when
   * [stored] is false. The read waits for [readReady] when supplied, and the declination is 3 at
   * Lausanne and 10 anywhere else.
   */
  private fun showAt(
      location: Location?,
      stored: Boolean = true,
      readReady: CompletableDeferred<Unit>? = null,
  ): Job {
    runBlocking {
      if (stored) events.editEvent(EVENT, eventWith(roles).copy(location = location))
      else events.deleteEvent(EVENT)
    }
    val eventRepository =
        object : EventsRepository by events {
          override suspend fun getEvent(eventId: String): Event {
            readReady?.await()
            return events.getEvent(eventId)
          }
        }
    viewModel =
        ArViewModel(
            EVENT,
            OWNER,
            DataRepositoryLocal(
                mockk<AuthRepository>(),
                eventsRepository = eventRepository,
                placedObjectsRepository = objects,
            ),
            compass,
        ) { position ->
          if (position == lausanne) LAUSANNE_DECLINATION else 10.0
        }
    return screen.launch { viewModel.uiState.collect {} }
  }

  /**
   * Breaks if the magnetic heading of an anchor is not turned to true north by the declination at
   * the place of the event, or not brought back within 0 and 360: the layout would be turned by the
   * declination, about 3 degrees in Lausanne, or more than a turn.
   */
  @Test
  fun anAnchorHeadingIsTurnedByTheDeclinationAtThePlaceOfTheEvent() {
    showAt(Location("Lausanne", lausanne))

    placeAnchor(358.0)

    assertEquals(1.0, state.anchorHeadingDegrees!!, DELTA)
  }

  /**
   * Breaks if a late event read leaves the anchor magnetic, a later read applies both declinations,
   * or either read changes the user's manual turn.
   */
  @Test
  fun eventReadsCorrectAnAlreadyPlacedAnchorByOnlyTheDeclinationChange() {
    val readReady = CompletableDeferred<Unit>()
    val firstVisit = showAt(Location("Lausanne", lausanne), readReady = readReady)
    placeAnchor(358.0)
    viewModel.onHeadingNudged(5.0)

    assertEquals(358.0, state.anchorHeadingDegrees!!, DELTA)
    readReady.complete(Unit)
    assertEquals(1.0, state.anchorHeadingDegrees!!, DELTA)
    assertEquals(6.0, state.effectiveHeadingDegrees, DELTA)

    firstVisit.cancel()
    runBlocking {
      events.editEvent(
          EVENT,
          eventWith(roles).copy(location = Location("Bern", GeoPosition(46.95, 7.44))),
      )
    }
    screen.launch { viewModel.uiState.collect {} }

    assertEquals(8.0, state.anchorHeadingDegrees!!, DELTA)
    assertEquals(13.0, state.effectiveHeadingDegrees, DELTA)
  }

  /** Breaks if a late event read supplies a compass heading to an anchor placed without one. */
  @Test
  fun aLateDeclinationKeepsAnUnknownAnchorHeading() {
    val readReady = CompletableDeferred<Unit>()
    showAt(Location("Lausanne", lausanne), readReady = readReady)
    placeAnchor()
    viewModel.onHeadingNudged(5.0)

    readReady.complete(Unit)

    assertTrue(state.canEditLayout)
    assertNull(state.anchorHeadingDegrees)
    assertEquals(5.0, state.effectiveHeadingDegrees, DELTA)
  }

  /** Breaks if an anchor placed without a compass gets a heading from the declination alone. */
  @Test
  fun anAnchorWithoutACompassHeadingStaysWithoutOne() {
    showAt(Location("Lausanne", lausanne))

    placeAnchor(null)

    assertNull(state.anchorHeadingDegrees)
  }

  /**
   * Breaks if an event without a place, or one that could not be read, turns the anchor by a
   * declination it has no place for.
   */
  @Test
  fun withoutThePlaceOfTheEventTheHeadingIsKept() {
    showAt(location = null)
    placeAnchor(EAST)
    assertEquals(EAST, state.anchorHeadingDegrees!!, DELTA)

    showAt(location = null, stored = false)
    placeAnchor(EAST)
    assertEquals(EAST, state.anchorHeadingDegrees!!, DELTA)
  }

  // The permissions.

  /** Breaks if the owner may not edit the layout. */
  @Test
  fun theOwnerMayEditTheLayout() {
    show(OWNER)

    assertTrue(state.canEditLayout)
  }

  /** Breaks if an admin, who may edit the event, may not edit the layout. */
  @Test
  fun anAdminMayEditTheLayout() {
    show(ADMIN)

    assertTrue(state.canEditLayout)
  }

  /** Breaks if a staff member, who may not edit the event, may edit the layout. */
  @Test
  fun aStaffMemberMayNotEditTheLayout() {
    show(STAFF)

    assertFalse(state.canEditLayout)
  }

  /** Breaks if a visitor may edit the layout. */
  @Test
  fun aVisitorMayNotEditTheLayout() {
    show(VISITOR)

    assertFalse(state.canEditLayout)
  }

  /** Breaks if a user who is not a member crashes the screen or may edit the layout. */
  @Test
  fun aNonMemberMayNotEditTheLayoutAndDoesNotCrash() {
    store(stage)
    show(STRANGER)

    assertFalse(state.canEditLayout)
    assertEquals(listOf(stage), state.objects)
  }

  /** Breaks if an event that cannot be read lets the user edit the layout, or crashes. */
  @Test
  fun aFailedLoadOfTheEventKeepsEditingOff() {
    runBlocking { events.deleteEvent(EVENT) }
    show(OWNER)

    assertFalse(state.canEditLayout)
  }

  /**
   * Breaks if a read of the role cut short by leaving the screen is not made again on the way back,
   * or leaves an answer behind.
   */
  @Test
  fun aRoleReadCutByLeavingTheScreenIsMadeAgainOnTheWayBack() {
    val answer = CompletableDeferred<Event>()
    val slowEvents = mockk<EventsRepository>()
    coEvery { slowEvents.getEvent(EVENT) } coAnswers { answer.await() }
    viewModel =
        ArViewModel(
            EVENT,
            OWNER,
            DataRepositoryLocal(mockk<AuthRepository>(), eventsRepository = slowEvents),
            compass,
        )
    val firstVisit = screen.launch { viewModel.uiState.collect {} }

    firstVisit.cancel()
    assertFalse(state.canEditLayout)
    answer.complete(eventWith(roles))
    assertFalse(state.canEditLayout)
    screen.launch { viewModel.uiState.collect {} }

    assertTrue(state.canEditLayout)
  }

  // Adding.

  /** Breaks if asking to add an object does not wait for a tap on the ground. */
  @Test
  fun askingToAddWaitsForATapOnTheGround() {
    show()
    placeAnchor(0.0)

    viewModel.onAddRequested(PlacedObjectKind.TENT, "Tent 1")

    assertEquals(PlacedObjectKind.TENT, state.addingKind)
    assertEquals(GroundTap.ADD_OBJECT, state.groundTap)
  }

  /** Breaks if a user who may not edit the layout can start adding. */
  @Test
  fun aStaffMemberCannotStartAdding() {
    show(STAFF)
    placeAnchor(0.0)

    viewModel.onAddRequested(PlacedObjectKind.TENT, "Tent 1")

    assertNull(state.addingKind)
  }

  /** Breaks if an object can be added before the anchor gives it a place. */
  @Test
  fun addingNeedsTheAnchor() {
    show()

    viewModel.onAddRequested(PlacedObjectKind.TENT, "Tent 1")

    assertNull(state.addingKind)
  }

  /** Breaks if cancelling does not leave the adding. */
  @Test
  fun cancellingLeavesTheAdding() {
    show()
    placeAnchor(0.0)
    viewModel.onAddRequested(PlacedObjectKind.TENT, "Tent 1")

    viewModel.onAddCancelled()

    assertNull(state.addingKind)
    assertEquals(GroundTap.NONE, state.groundTap)
  }

  /**
   * Breaks if a tap while adding does not store the object where it was tapped, turned the way the
   * anchor faces, with the size of its kind and the given name: 2 m in front of an anchor that
   * faces east is 2 m east on the plan.
   */
  @Test
  fun aTapWhileAddingStoresTheObjectThere() {
    show()
    placeAnchor(EAST)
    viewModel.onAddRequested(PlacedObjectKind.TENT, "Tent 1")

    viewModel.onGroundTapped(0.0, -2.0)

    val added = runBlocking { objects.getObjects(EVENT) }.single()
    assertEquals("Tent 1", added.name)
    assertEquals(PlacedObjectKind.TENT, added.kind)
    assertEquals(2.0, added.position.x, DELTA)
    assertEquals(0.0, added.position.y, DELTA)
    assertEquals(EAST, added.rotationDegrees, DELTA)
    assertEquals(
        ObjectSize(3.0, 3.0, 2.5),
        ObjectSize(added.widthMeters, added.depthMeters, added.heightMeters),
    )
  }

  /** Breaks if the adding goes on after the object is stored. */
  @Test
  fun theAddingEndsOnceTheObjectIsStored() {
    show()
    placeAnchor(EAST)
    viewModel.onAddRequested(PlacedObjectKind.TENT, "Tent 1")

    viewModel.onGroundTapped(0.0, -2.0)

    assertNull(state.addingKind)
    assertFalse(state.writeFailed)
  }

  /** Breaks if a tap outside the adding stores an object. */
  @Test
  fun aTapOutsideTheAddingStoresNothing() {
    show()
    placeAnchor(EAST)

    viewModel.onGroundTapped(0.0, -2.0)

    assertTrue(runBlocking { objects.getObjects(EVENT) }.isEmpty())
  }

  /**
   * Breaks if the role is not read again before a write: a user demoted after the screen opened
   * could still add.
   */
  @Test
  fun aUserDemotedMeanwhileCannotAdd() {
    show(ADMIN)
    placeAnchor(EAST)
    viewModel.onAddRequested(PlacedObjectKind.TENT, "Tent 1")
    runBlocking { events.editEvent(EVENT, eventWith(roles + (ADMIN to Role.STAFF))) }

    viewModel.onGroundTapped(0.0, -2.0)

    assertTrue(runBlocking { objects.getObjects(EVENT) }.isEmpty())
    assertTrue(state.writeFailed)
    assertFalse(state.canEditLayout)
    assertNull(state.addingKind)
  }

  /** Breaks if a write that fails is not reported, or the user must ask to add again. */
  @Test
  fun aFailedAddIsReportedAndStoresNothing() {
    show()
    placeAnchor(EAST)
    // Longer than a name may be, so the object cannot be stored.
    viewModel.onAddRequested(PlacedObjectKind.TENT, "T".repeat(50))

    viewModel.onGroundTapped(0.0, -2.0)

    assertTrue(state.writeFailed)
    assertEquals(PlacedObjectKind.TENT, state.addingKind)
    assertTrue(runBlocking { objects.getObjects(EVENT) }.isEmpty())
  }

  /** Breaks if a write without a repository crashes instead of being reported. */
  @Test
  fun anAddWithoutARepositoryIsReported() {
    show(placedObjects = null)
    placeAnchor(EAST)
    viewModel.onAddRequested(PlacedObjectKind.TENT, "Tent 1")

    viewModel.onGroundTapped(0.0, -2.0)

    assertTrue(state.writeFailed)
  }

  /** Breaks if a second tap while the first add is still being written adds a second object. */
  @Test
  fun aSecondTapWhileWritingIsIgnored() {
    val gate = CompletableDeferred<Unit>()
    val slow =
        object : PlacedObjectsRepository by objects {
          override suspend fun addObject(obj: PlacedObject) {
            gate.await()
            objects.addObject(obj)
          }
        }
    show(placedObjects = slow)
    placeAnchor(EAST)
    viewModel.onAddRequested(PlacedObjectKind.TENT, "Tent 1")

    viewModel.onGroundTapped(0.0, -2.0)
    viewModel.onGroundTapped(0.0, -4.0)
    gate.complete(Unit)

    assertEquals(1, runBlocking { objects.getObjects(EVENT) }.size)
  }

  /** Starts an add that fails: its name is longer than a name may be. */
  private fun failAnAdd() {
    viewModel.onAddRequested(PlacedObjectKind.TENT, "T".repeat(50))
    viewModel.onGroundTapped(0.0, -2.0)
  }

  /** Breaks if the error of a failed write is lost before the user does anything about it. */
  @Test
  fun aWriteErrorStaysUntilTheUserActs() {
    show()
    placeAnchor(EAST)
    failAnAdd()

    viewModel.onHeadingNudged(5.0)

    assertTrue(state.writeFailed)
  }

  /** Breaks if the error of a failed write stays once the user asks to add again. */
  @Test
  fun aWriteErrorClearsWhenTheUserAddsAgain() {
    show()
    placeAnchor(EAST)
    failAnAdd()

    viewModel.onAddRequested(PlacedObjectKind.TENT, "Tent 1")

    assertFalse(state.writeFailed)
  }

  /** Breaks if the error of a failed write stays once the user starts a delete. */
  @Test
  fun aWriteErrorClearsWhenADeleteStarts() {
    store(stage)
    show()
    placeAnchor(EAST)
    failAnAdd()
    viewModel.onAddCancelled()
    viewModel.onObjectTapped("stage")

    viewModel.onDeleteSelected()

    assertFalse(state.writeFailed)
  }

  // Deleting.

  /** Breaks if the selected object is not deleted, or stays selected. */
  @Test
  fun deletingRemovesTheSelectedObject() {
    store(stage, tent)
    show()
    viewModel.onObjectTapped("stage")

    viewModel.onDeleteSelected()

    assertEquals(listOf(tent), runBlocking { objects.getObjects(EVENT) })
    assertNull(state.selectedObjectId)
  }

  /** Breaks if a user who may not edit the layout can delete. */
  @Test
  fun aStaffMemberCannotDelete() {
    store(stage)
    show(STAFF)
    viewModel.onObjectTapped("stage")

    viewModel.onDeleteSelected()

    assertEquals(listOf(stage), runBlocking { objects.getObjects(EVENT) })
  }

  /** Breaks if deleting with nothing selected deletes something. */
  @Test
  fun deletingWithoutASelectionDoesNothing() {
    store(stage)
    show()

    viewModel.onDeleteSelected()

    assertEquals(listOf(stage), runBlocking { objects.getObjects(EVENT) })
  }

  /** Breaks if the role is not read again before a delete. */
  @Test
  fun aUserDemotedMeanwhileCannotDelete() {
    store(stage)
    show(ADMIN)
    viewModel.onObjectTapped("stage")
    runBlocking { events.editEvent(EVENT, eventWith(roles + (ADMIN to Role.VISITOR))) }

    viewModel.onDeleteSelected()

    assertEquals(listOf(stage), runBlocking { objects.getObjects(EVENT) })
    assertTrue(state.writeFailed)
  }

  /**
   * Breaks if an object added from an anchor placed at an object is stored as if the anchor stood
   * at the origin: 2 m in front of an anchor at the stage that faces north is 2 m north of the
   * stage on the plan, for the map and for every other phone.
   */
  @Test
  fun anObjectAddedFromAnAnchorAtAnObjectIsStoredFromThatObject() {
    store(stage)
    show()
    viewModel.onAnchorReferenceChosen("stage")
    placeAnchor(0.0)
    viewModel.onAddRequested(PlacedObjectKind.TENT, "Tent 1")

    viewModel.onGroundTapped(0.0, -2.0)

    val added = runBlocking { objects.getObjects(EVENT) }.single { it.name == "Tent 1" }
    assertEquals(stage.position.x, added.position.x, DELTA)
    assertEquals(stage.position.y + 2.0, added.position.y, DELTA)
  }

  /**
   * Breaks if an object added on a site without objects is not stored from the origin, or cannot be
   * added at all: 2 m in front of an anchor that faces north is 2 m north of the origin.
   */
  @Test
  fun theFirstObjectOfASiteIsStoredFromTheOrigin() {
    show()
    placeAnchor(0.0)
    viewModel.onAddRequested(PlacedObjectKind.TENT, "Tent 1")

    viewModel.onGroundTapped(0.0, -2.0)

    val added = runBlocking { objects.getObjects(EVENT) }.single()
    assertEquals(LocalPosition(0.0, 2.0), added.position)
    assertEquals(listOf(added.objectId), state.placements.map { it.objectId })
  }

  /**
   * Breaks if an add that was aimed around an anchor goes on once the anchor moves, placed again or
   * lost with its session: the next tap would store the object somewhere else.
   */
  @Test
  fun movingOrLosingTheAnchorEndsTheAdding() {
    show()
    placeAnchor(0.0)
    viewModel.onAddRequested(PlacedObjectKind.TENT, "Tent 1")
    viewModel.onRealignRequested()
    assertNull(state.addingKind)

    viewModel.onAnchorPlaced(0.0)
    viewModel.onAddRequested(PlacedObjectKind.TENT, "Tent 1")
    viewModel.onSessionStarted()
    assertNull(state.addingKind)
  }

  /**
   * Breaks if the screen is not told what an add or a delete did, is told twice, or is told an add
   * went through when it failed.
   */
  @Test
  fun whatAnAddOrADeleteDidIsSaidOnce() {
    show()
    placeAnchor(0.0)
    viewModel.onAddRequested(PlacedObjectKind.TENT, "Tent 1")
    viewModel.onGroundTapped(0.0, -2.0)
    assertEquals(ArChange.ADDED, state.lastChange)

    viewModel.onChangeShown()
    assertNull(state.lastChange)

    viewModel.onObjectTapped(state.objects.single().objectId)
    viewModel.onDeleteSelected()
    assertEquals(ArChange.DELETED, state.lastChange)

    failAnAdd()
    assertNull(state.lastChange)
    assertTrue(state.writeFailed)
  }

  /**
   * Breaks if a delete that fails leaves the screen saying that the add before it went through, as
   * if it were the answer to the delete.
   */
  @Test
  fun aFailedDeleteDoesNotLeaveTheNewsOfTheAddBeforeIt() {
    val noDelete =
        object : PlacedObjectsRepository by objects {
          override suspend fun deleteObject(eventId: String, objectId: String) =
              throw IllegalStateException("offline")
        }
    show(placedObjects = noDelete)
    placeAnchor(0.0)
    viewModel.onAddRequested(PlacedObjectKind.TENT, "Tent 1")
    viewModel.onGroundTapped(0.0, -2.0)
    assertEquals(ArChange.ADDED, state.lastChange)

    viewModel.onObjectTapped(state.objects.single().objectId)
    viewModel.onDeleteSelected()

    assertNull(state.lastChange)
    assertTrue(state.writeFailed)
  }

  // Taps on the ground.

  /** Breaks if the first tap on the ground does not place the anchor. */
  @Test
  fun withoutAnAnchorATapPlacesIt() {
    assertEquals(GroundTap.PLACE_ANCHOR, state.groundTap)
  }

  /** Breaks if a stray tap, once the anchor is placed, moves the whole layout. */
  @Test
  fun onceTheAnchorIsPlacedATapDoesNotMoveIt() {
    placeAnchor(EAST)

    assertEquals(GroundTap.NONE, state.groundTap)
  }

  /** Breaks if asking to realign does not let the next tap move the anchor. */
  @Test
  fun realigningLetsATapMoveTheAnchor() {
    placeAnchor(EAST)

    viewModel.onRealignRequested()

    assertTrue(state.realigning)
    assertEquals(GroundTap.PLACE_ANCHOR, state.groundTap)
  }

  /** Breaks if the realignment does not end once the anchor is placed again. */
  @Test
  fun placingTheAnchorEndsTheRealignment() {
    placeAnchor(EAST)
    viewModel.onRealignRequested()

    viewModel.onAnchorPlaced(0.0)

    assertFalse(state.realigning)
    assertEquals(GroundTap.NONE, state.groundTap)
  }

  /** Breaks if cancelling a realignment lets the next tap still move the anchor. */
  @Test
  fun cancellingARealignmentKeepsTheAnchor() {
    placeAnchor(EAST)
    viewModel.onRealignRequested()

    viewModel.onRealignCancelled()

    assertFalse(state.realigning)
    assertEquals(GroundTap.NONE, state.groundTap)
  }

  /**
   * Breaks if the reason the session lost track of the phone does not reach the state, or stays
   * once it tracks again: the user would not be told what to do, or be told for good.
   */
  @Test
  fun aTrackingProblemIsKeptUntilTheSessionTracksAgain() {
    viewModel.onTrackingChanged(ArTrackingProblem.TOO_DARK)
    assertEquals(ArTrackingProblem.TOO_DARK, state.trackingProblem)

    viewModel.onTrackingChanged(null)
    assertNull(state.trackingProblem)
  }

  /**
   * Breaks if a tracking problem outlives its session: a new session, a failure and a retry each
   * start without one, since the session that had it is gone.
   */
  @Test
  fun aTrackingProblemEndsWithItsSession() {
    viewModel.onTrackingChanged(ArTrackingProblem.MOVING_TOO_FAST)
    viewModel.onSessionStarted()
    assertNull(state.trackingProblem)

    viewModel.onTrackingChanged(ArTrackingProblem.MOVING_TOO_FAST)
    viewModel.onSessionFailed()
    assertNull(state.trackingProblem)
  }

  /**
   * Breaks if a last frame of a failed session can still set a tracking problem: it would show
   * again, about a session that is gone, once the user tries again.
   */
  @Test
  fun aTrackingProblemToldAfterAFailureIsIgnored() {
    viewModel.onSessionFailed()

    viewModel.onTrackingChanged(ArTrackingProblem.CAMERA_BUSY)

    assertNull(state.trackingProblem)
  }

  /** Breaks if cancelling a realignment before any anchor stops the first tap from placing one. */
  @Test
  fun withoutAnAnchorCancellingARealignmentStillLetsATapPlaceIt() {
    viewModel.onRealignRequested()

    viewModel.onRealignCancelled()

    assertTrue(state.realigning)
    assertEquals(GroundTap.PLACE_ANCHOR, state.groundTap)
  }

  // An event deleted meanwhile.

  /**
   * Breaks if an event that is no longer stored when the screen opens is not said to be gone: the
   * user would get an empty layout and an error at each tap. It also breaks if the hint and the
   * controls stay over the message.
   */
  @Test
  fun anEventDeletedBeforeTheScreenOpensIsGone() {
    runBlocking { events.deleteEvent(EVENT) }

    show(OWNER)

    assertTrue(state.isGone)
    assertFalse(state.showsHint)
  }

  /**
   * Breaks if an event deleted while the screen is open is not noticed when its objects leave, as
   * they do one by one after the event, or if the adding started before goes on.
   */
  @Test
  fun anEventDeletedWhileShownIsGoneOnceItsObjectsLeave() {
    store(stage)
    show(OWNER)
    placeAnchor(EAST)
    viewModel.onAddRequested(PlacedObjectKind.TENT, "Tent 1")
    assertFalse(state.isGone)

    runBlocking {
      events.deleteEvent(EVENT)
      objects.deleteObject(EVENT, stage.objectId)
    }

    assertTrue(state.isGone)
    assertFalse(state.canEditLayout)
    assertNull(state.addingKind)
  }

  /**
   * Breaks if an add on an event deleted while the screen was open is reported as a failed write
   * the user is told to try again, instead of an event that is gone, or if it stores anything.
   */
  @Test
  fun anAddOnAnEventDeletedMeanwhileSaysItIsGone() {
    show(OWNER)
    placeAnchor(EAST)
    viewModel.onAddRequested(PlacedObjectKind.TENT, "Tent 1")
    runBlocking { events.deleteEvent(EVENT) }

    viewModel.onGroundTapped(0.0, -2.0)

    assertTrue(state.isGone)
    assertFalse(state.writeFailed)
    assertNull(state.lastChange)
    assertTrue(runBlocking { objects.getObjects(EVENT) }.isEmpty())
  }

  /**
   * Breaks if a delete whose object another phone already removed is taken for an event that is
   * gone: the repositories throw the same exception for both, and the event is still there.
   */
  @Test
  fun anObjectDeletedElsewhereIsAFailedWriteNotAnEventGone() {
    store(stage)
    val removedElsewhere =
        object : PlacedObjectsRepository by objects {
          override suspend fun deleteObject(eventId: String, objectId: String) {
            throw NoSuchElementException("Object '$objectId' does not exist")
          }
        }
    show(OWNER, placedObjects = removedElsewhere)
    viewModel.onObjectTapped(stage.objectId)

    viewModel.onDeleteSelected()

    assertFalse(state.isGone)
    assertTrue(state.writeFailed)
  }

  /**
   * Breaks if a role changed while the screen is open is only read again at the next write: an
   * admin demoted meanwhile would keep the Add button until a tap fails.
   */
  @Test
  fun aRoleChangedMeanwhileIsReadAgainWhenTheObjectsChange() {
    show(ADMIN)
    assertTrue(state.canEditLayout)

    runBlocking { events.editEvent(EVENT, eventWith(roles + (ADMIN to Role.STAFF))) }
    store(tent)

    assertFalse(state.canEditLayout)
  }
}
