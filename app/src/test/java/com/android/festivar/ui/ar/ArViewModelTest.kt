// Co-authored-by: Claude Fable 5.2 <noreply@anthropic.com>
package com.android.festivar.ui.ar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ArViewModelTest {

  private val viewModel = ArViewModel()

  private val state
    get() = viewModel.uiState.value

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
    viewModel.onPlaneFound()
    viewModel.onAnchorPlaced()

    assertEquals(ArPhase.ANCHOR_PLACED, state.phase)
  }

  /**
   * Breaks if an anchor is refused because the plane was not reported first: the tap and the plane
   * come from the same frame, in no promised order.
   */
  @Test
  fun anAnchorPlacedBeforeThePlaneIsReportedCounts() {
    viewModel.onAnchorPlaced()

    assertEquals(ArPhase.ANCHOR_PLACED, state.phase)
  }

  /**
   * Breaks if the ground seen again, which happens on every frame, takes the placed anchor back to
   * "tap the ground".
   */
  @Test
  fun seeingTheGroundAgainKeepsThePlacedAnchor() {
    viewModel.onPlaneFound()
    viewModel.onAnchorPlaced()
    viewModel.onPlaneFound()

    assertEquals(ArPhase.ANCHOR_PLACED, state.phase)
  }

  /** Breaks if moving the anchor with a second tap leaves the placed state. */
  @Test
  fun tappingAgainKeepsTheAnchorPlaced() {
    viewModel.onPlaneFound()
    viewModel.onAnchorPlaced()
    viewModel.onAnchorPlaced()

    assertEquals(ArPhase.ANCHOR_PLACED, state.phase)
  }

  /**
   * Breaks if a session that failed says nothing, keeps a hint about a camera that does not run, or
   * keeps showing an anchor that went with it.
   */
  @Test
  fun aFailedSessionIsFlaggedLosesItsAnchorAndHidesTheHint() {
    viewModel.onPlaneFound()
    viewModel.onAnchorPlaced()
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
    viewModel.onPlaneFound()
    viewModel.onAnchorPlaced()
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
    viewModel.onPlaneFound()
    viewModel.onAnchorPlaced()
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
    viewModel.onAnchorPlaced()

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
