// Co-authored-by: Claude Fable 5.2 <noreply@anthropic.com>
// Co-authored-by: OpenAI Codex <noreply@openai.com>
package com.android.festivar.ui.ar

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.android.festivar.R
import com.android.festivar.ui.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

private const val TITLE = "Summer festival"

@RunWith(AndroidJUnit4::class)
class ArOverlayTest {
  @get:Rule val composeTestRule = createComposeRule()

  private var backs = 0
  private var retries = 0
  private var tapsOnTheCamera = 0

  /** The screen as it stacks itself, with a stand-in for the camera that counts its taps. */
  private fun setContent(state: ArUiState) {
    composeTestRule.setContent {
      AppTheme {
        ArScreenContent(
            state = state,
            title = TITLE,
            onBack = { backs++ },
            onRetry = { retries++ },
            actions = PREVIEW_ACTIONS,
        ) {
          Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { tapsOnTheCamera++ } })
        }
      }
    }
  }

  private fun node(tag: String) = composeTestRule.onNodeWithTag(tag)

  private fun text(id: Int) =
      InstrumentationRegistry.getInstrumentation().targetContext.getString(id)

  /**
   * Breaks if a user who may edit the layout cannot see or change the area while the ground is
   * still looked for: the area is chosen before the anchor is placed.
   */
  @Test
  fun theAreaPickerIsOfferedWhileScanning() {
    setContent(ArUiState(ArPhase.SCANNING, canEditLayout = true))

    node(ArAreaTestTags.PICKER).assertIsDisplayed()
  }

  /** Breaks if the area picker stays over the message of a failure. */
  @Test
  fun theAreaPickerLeavesWithAFailure() {
    setContent(ArUiState(ArPhase.SCANNING, failed = true, canEditLayout = true))

    node(ArAreaTestTags.PICKER).assertDoesNotExist()
  }

  /** Taps the left edge at mid height, where neither a button, the hint nor the sheet is. */
  private fun tapAnEmptyPlace() {
    composeTestRule.onRoot().performTouchInput { click(centerLeft.copy(x = 4.dp.toPx())) }
    composeTestRule.waitForIdle()
  }

  /** Breaks if scanning loses its guidance or asks for a ground tap before there is a plane. */
  @Test
  fun scanningAsksToMoveThePhone() {
    setContent(ArUiState(ArPhase.SCANNING))

    node(ArScreenTestTags.HINT)
        .assertIsDisplayed()
        .assertTextEquals(text(R.string.ar_hint_scanning))
    node(ArScreenTestTags.STATE_PILL).assertTextEquals(text(R.string.ar_state_scanning))
    node(ArScreenTestTags.SHEET_TITLE).assertTextEquals(text(R.string.ar_sheet_scanning_title))
    node(ArScreenTestTags.SHEET_BODY).assertTextEquals(text(R.string.ar_sheet_scanning_body))
    node(ArLayoutTestTags.ANCHOR_HINT).assertDoesNotExist()
  }

  /** Breaks if a tracking problem during scanning is hidden or shows the placement controls. */
  @Test
  fun aTrackingProblemIsVisibleWhileScanning() {
    setContent(ArUiState(ArPhase.SCANNING, trackingProblem = ArTrackingProblem.TOO_DARK))

    node(ArLayoutTestTags.TRACKING_PROBLEM)
        .assertIsDisplayed()
        .assertTextEquals(text(R.string.ar_tracking_too_dark))
    node(ArLayoutTestTags.ANCHOR_HINT).assertDoesNotExist()
  }

  /** Breaks if the scanning hint stays once the ground is found, or the tap is not asked for. */
  @Test
  fun aFoundPlaneAsksForATap() {
    setContent(ArUiState(ArPhase.PLANE_FOUND))

    node(ArScreenTestTags.HINT).assertDoesNotExist()
    node(ArScreenTestTags.STATE_PILL).assertTextEquals(text(R.string.ar_state_found))
    node(ArLayoutTestTags.ANCHOR_HINT).assertIsDisplayed()
    node(ArScreenTestTags.SHEET_TITLE).assertTextEquals(text(R.string.ar_sheet_found_title))
    node(ArScreenTestTags.SHEET_BODY)
        .assertIsDisplayed()
        .assertTextEquals(text(R.string.ar_sheet_found_body))
  }

  /** Breaks if a placed anchor loses the guidance or the control for realigning it. */
  @Test
  fun aPlacedAnchorOffersRealignment() {
    setContent(ArUiState(ArPhase.ANCHOR_PLACED))

    node(ArScreenTestTags.HINT).assertDoesNotExist()
    node(ArScreenTestTags.STATE_PILL).assertTextEquals(text(R.string.ar_state_placed))
    node(ArScreenTestTags.SHEET_TITLE).assertTextEquals(text(R.string.ar_sheet_placed_title))
    node(ArScreenTestTags.SHEET_BODY).assertTextEquals(text(R.string.ar_sheet_placed_body))
    node(ArLayoutTestTags.REALIGN).assertIsDisplayed()
  }

  /** Breaks if the AR view does not say what it is the view of. */
  @Test
  fun theTitleIsShownAtTheTop() {
    setContent(ArUiState(ArPhase.SCANNING))

    composeTestRule
        .onNode(
            hasTestTag(ArScreenTestTags.TITLE_PILL).and(hasAnyDescendant(hasText(TITLE))),
            useUnmergedTree = true,
        )
        .assertIsDisplayed()
  }

  /** Breaks if a failure message is drawn over a camera that runs. */
  @Test
  fun aRunningCameraHasNoFailureMessage() {
    setContent(ArUiState(ArPhase.PLANE_FOUND))

    node(ArScreenTestTags.FAILED_TITLE).assertDoesNotExist()
    node(ArScreenTestTags.TRY_AGAIN).assertDoesNotExist()
  }

  /**
   * Breaks if the overlay swallows the taps meant for the ground: it covers the whole camera, and
   * the anchor is placed by a tap through it.
   */
  @Test
  fun aTapBesideTheButtonsReachesTheCamera() {
    setContent(ArUiState(ArPhase.PLANE_FOUND))

    tapAnEmptyPlace()

    assertEquals(1, tapsOnTheCamera)
  }

  /** Breaks if a tap on the sheet goes through it and places an anchor under the text. */
  @Test
  fun aTapOnTheSheetDoesNotReachTheCamera() {
    setContent(ArUiState(ArPhase.PLANE_FOUND))

    node(ArScreenTestTags.SHEET_BODY).performTouchInput { click() }
    composeTestRule.waitForIdle()

    assertEquals(0, tapsOnTheCamera)
  }

  /** Breaks if the back arrow over the camera does nothing, or lets its tap through as well. */
  @Test
  fun theBackArrowOverTheCameraCallsOnBack() {
    setContent(ArUiState(ArPhase.SCANNING))

    node(ArScreenTestTags.BACK).performClick()

    assertEquals(1, backs)
    assertEquals(0, tapsOnTheCamera)
  }

  /**
   * Breaks if a screen reader is not told when the step changes: the user looks at the ground, not
   * at the text.
   */
  @Test
  fun theStepIsAnnouncedWhenItChanges() {
    setContent(ArUiState(ArPhase.PLANE_FOUND))

    node(ArScreenTestTags.SHEET_TITLE)
        .assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))
  }

  /**
   * Breaks if a session that failed is a dead end: no message, a sheet about a camera that does not
   * run, or a "Try again" that asks for nothing.
   */
  @Test
  fun aFailedSessionShowsItsMessageAndCanBeTriedAgain() {
    setContent(ArUiState(failed = true))

    node(ArScreenTestTags.FAILED_TITLE)
        .assertIsDisplayed()
        .assertTextEquals(text(R.string.ar_failed_title))
    node(ArScreenTestTags.HINT).assertDoesNotExist()
    node(ArScreenTestTags.SHEET_TITLE).assertDoesNotExist()
    node(ArScreenTestTags.TITLE_PILL).assertDoesNotExist()
    node(ArScreenTestTags.TRY_AGAIN).assertTextEquals(text(R.string.ar_try_again)).performClick()

    assertEquals(1, retries)
  }

  /**
   * Breaks if a tap on the failure message goes on to the camera under it, where it would wait and
   * place an anchor once the camera runs again.
   */
  @Test
  fun aTapOnTheFailureMessageStopsThere() {
    setContent(ArUiState(failed = true))

    tapAnEmptyPlace()

    assertEquals(0, tapsOnTheCamera)
  }

  /** Breaks if the back arrow, the way out of a failure, is hidden under its message or dead. */
  @Test
  fun theBackArrowOverAFailureCallsOnBack() {
    setContent(ArUiState(failed = true))

    node(ArScreenTestTags.BACK).assertIsDisplayed().performClick()

    assertEquals(1, backs)
  }

  /** Breaks if a preview no longer builds. */
  @Test
  fun thePreviewsRender() {
    composeTestRule.setContent {
      ArOverlayScanningPreview()
      ArOverlayPlacedPreview()
      ArFailedPreview()
    }

    node(ArScreenTestTags.FAILED_TITLE).assertIsDisplayed()
  }
}
