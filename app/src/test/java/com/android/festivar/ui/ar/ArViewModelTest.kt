// Co-authored-by: Claude Fable 5.2 <noreply@anthropic.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.ar

import com.android.festivar.model.ar.HeadingSource
import com.android.festivar.model.authentication.AuthRepository
import com.android.festivar.model.datarepository.DataRepositoryLocal
import com.android.festivar.model.event.Event
import com.android.festivar.model.event.EventsRepositoryLocal
import com.android.festivar.model.event.role.Role
import com.android.festivar.model.map.placedobject.PlacedObjectsRepository
import com.android.festivar.model.map.placedobject.PlacedObjectsRepositoryLocal
import com.android.festivar.model.user.User
import io.mockk.mockk
import java.time.ZonedDateTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

private const val EVENT = "event-1"
private const val OWNER = "owner"
private const val ADMIN = "admin"
private const val STAFF = "staff"
private const val VISITOR = "visitor"

/** The heading of an anchor that faces east. */
private const val EAST = 90.0

@OptIn(ExperimentalCoroutinesApi::class)
class ArViewModelTest {
  private val dispatcher = UnconfinedTestDispatcher()

  private val headings = MutableSharedFlow<Double>(extraBufferCapacity = 1)
  private val compass =
      object : HeadingSource {
        override val headings: Flow<Double> = this@ArViewModelTest.headings
      }

  private val roles =
      mapOf(OWNER to Role.OWNER, ADMIN to Role.ADMIN, STAFF to Role.STAFF, VISITOR to Role.VISITOR)
  private val events = EventsRepositoryLocal(listOf(eventWith(roles)))
  private val objects = PlacedObjectsRepositoryLocal()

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

  private fun data(placedObjects: PlacedObjectsRepository? = objects) =
      DataRepositoryLocal(
          authRepository = mockk<AuthRepository>(),
          eventsRepository = events,
          placedObjectsRepository = placedObjects,
      )

  private fun placeAnchor(heading: Double? = null) {
    viewModel.onPlaneFound()
    viewModel.onAnchorPlaced(heading)
  }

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
}
