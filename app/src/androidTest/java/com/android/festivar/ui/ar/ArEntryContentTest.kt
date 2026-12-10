// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.ar

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.android.festivar.R
import com.android.festivar.ui.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ArEntryContentTest {
  @get:Rule val composeTestRule = createComposeRule()

  private val calls = mutableListOf<String>()

  private fun setContent(state: ArEntryUiState, withMap: Boolean = true) {
    composeTestRule.setContent {
      AppTheme {
        ArEntryContent(
            state = state,
            actions =
                ArEntryActions(
                    onAllowCamera = { calls += "allow" },
                    onInstall = { calls += "install" },
                    onNotNow = { calls += "notNow" },
                    onOpenMap = if (withMap) ({ calls += "map" }) else null,
                    onTryAgain = { calls += "tryAgain" },
                    onBack = { calls += "back" },
                ),
        )
      }
    }
  }

  private fun node(tag: String) = composeTestRule.onNodeWithTag(tag)

  private fun text(id: Int) =
      InstrumentationRegistry.getInstrumentation().targetContext.getString(id)

  /** No button of the bottom bars is there: the back arrow is the only way out. */
  private fun assertNoButton() =
      listOf(
              ArEntryTestTags.ALLOW_CAMERA,
              ArEntryTestTags.NOT_NOW,
              ArEntryTestTags.INSTALL,
              ArEntryTestTags.OPEN_MAP,
              ArEntryTestTags.TRY_AGAIN,
          )
          .forEach { node(it).assertDoesNotExist() }

  /** Breaks if the loading state shows the buttons of another screen or no loader at all. */
  @Test
  fun checkingShowsOnlyTheLoaderAndTheBackArrow() {
    setContent(ArEntryUiState.Checking)

    node(ArEntryTestTags.CHECKING).assertIsDisplayed()
    node(ArEntryTestTags.BACK).assertIsDisplayed()
    node(ArEntryTestTags.PERMISSION_TITLE).assertDoesNotExist()
    node(ArEntryTestTags.INSTALL_TITLE).assertDoesNotExist()
    node(ArEntryTestTags.UNAVAILABLE_TITLE).assertDoesNotExist()
    assertNoButton()
  }

  /** Breaks if the camera request loses its title or a button, or shows the map offer. */
  @Test
  fun needsCameraShowsItsTitleAndItsTwoButtons() {
    setContent(ArEntryUiState.NeedsCamera(refusedForGood = false))

    node(ArEntryTestTags.PERMISSION_TITLE).assertTextEquals(text(R.string.ar_camera_title))
    node(ArEntryTestTags.ALLOW_CAMERA)
        .assertIsDisplayed()
        .assertTextEquals(text(R.string.ar_allow_camera))
    node(ArEntryTestTags.NOT_NOW).assertIsDisplayed()
    node(ArEntryTestTags.OPEN_MAP).assertDoesNotExist()
    node(ArEntryTestTags.CHECKING).assertDoesNotExist()
  }

  /**
   * Breaks if the button still promises a dialog once the camera was refused for good, when it
   * opens the settings.
   */
  @Test
  fun aCameraRefusedForGoodOffersTheSettings() {
    setContent(ArEntryUiState.NeedsCamera(refusedForGood = true))

    node(ArEntryTestTags.ALLOW_CAMERA).assertTextEquals(text(R.string.ar_open_settings))
    composeTestRule.onNodeWithText(text(R.string.ar_camera_settings_body)).assertIsDisplayed()
    composeTestRule.onNodeWithText(text(R.string.ar_camera_body)).assertDoesNotExist()
  }

  /** Breaks if missing AR services are shown as a phone without AR, or cannot be installed. */
  @Test
  fun needsInstallShowsItsTitleAndTheInstallButton() {
    setContent(ArEntryUiState.NeedsInstall)

    node(ArEntryTestTags.INSTALL_TITLE).assertTextEquals(text(R.string.ar_install_title))
    node(ArEntryTestTags.ALLOW_CAMERA).assertDoesNotExist()
    node(ArEntryTestTags.OPEN_MAP).assertDoesNotExist()
    node(ArEntryTestTags.INSTALL).assertTextEquals(text(R.string.ar_install_action)).performClick()
    node(ArEntryTestTags.BACK).performClick()

    assertEquals(listOf("install", "back"), calls)
  }

  /** Breaks if a map is offered where the caller has none to open. */
  @Test
  fun withoutAMapNoMapIsOffered() {
    setContent(ArEntryUiState.Unavailable(canRetry = true), withMap = false)

    node(ArEntryTestTags.TRY_AGAIN).assertIsDisplayed()
    node(ArEntryTestTags.OPEN_MAP).assertDoesNotExist()
  }

  /** Breaks if a button of the camera request calls the wrong callback, or none. */
  @Test
  fun eachCameraButtonCallsItsOwnCallback() {
    setContent(ArEntryUiState.NeedsCamera(refusedForGood = true))

    node(ArEntryTestTags.ALLOW_CAMERA).performClick()
    node(ArEntryTestTags.NOT_NOW).performClick()
    node(ArEntryTestTags.BACK).performClick()

    assertEquals(listOf("allow", "notNow", "back"), calls)
  }

  /** Breaks if a phone without AR does not get the map offer, or still sees the camera buttons. */
  @Test
  fun unavailableShowsItsTitleAndTheMapButton() {
    setContent(ArEntryUiState.Unavailable(canRetry = false))

    node(ArEntryTestTags.UNAVAILABLE_TITLE).assertTextEquals(text(R.string.ar_unavailable_title))
    node(ArEntryTestTags.OPEN_MAP).assertIsDisplayed()
    node(ArEntryTestTags.ALLOW_CAMERA).assertDoesNotExist()
    node(ArEntryTestTags.NOT_NOW).assertDoesNotExist()
    node(ArEntryTestTags.TRY_AGAIN).assertDoesNotExist()
  }

  /** Breaks if the map or back buttons of the unavailable screen call the wrong callback. */
  @Test
  fun eachUnavailableButtonCallsItsOwnCallback() {
    setContent(ArEntryUiState.Unavailable(canRetry = false))

    node(ArEntryTestTags.OPEN_MAP).performClick()
    node(ArEntryTestTags.BACK).performClick()

    assertEquals(listOf("map", "back"), calls)
  }

  /**
   * Breaks if a check that could not tell reads as a phone without AR, or loses one of its buttons.
   */
  @Test
  fun couldNotTellShowsItsOwnTitleAndBothButtons() {
    setContent(ArEntryUiState.Unavailable(canRetry = true))

    node(ArEntryTestTags.UNAVAILABLE_TITLE).assertTextEquals(text(R.string.ar_unknown_title))
    node(ArEntryTestTags.TRY_AGAIN).assertIsDisplayed()
    node(ArEntryTestTags.OPEN_MAP).assertIsDisplayed()
  }

  /**
   * Breaks if the button that runs the check again says something else than the "Retry" of the rest
   * of the app, for instance the "Try again" it used to say.
   */
  @Test
  fun couldNotTellOffersRetryLikeTheRestOfTheApp() {
    setContent(ArEntryUiState.Unavailable(canRetry = true))

    node(ArEntryTestTags.TRY_AGAIN).assertTextEquals(text(R.string.action_retry))
  }

  /** Breaks if "Retry" or "Open the map" of the could not tell screen calls the wrong callback. */
  @Test
  fun eachCouldNotTellButtonCallsItsOwnCallback() {
    setContent(ArEntryUiState.Unavailable(canRetry = true))

    node(ArEntryTestTags.TRY_AGAIN).performClick()
    node(ArEntryTestTags.OPEN_MAP).performClick()

    assertEquals(listOf("tryAgain", "map"), calls)
  }

  /** Breaks if a screen reader cannot jump to the title of a message screen as a heading. */
  @Test
  fun theTitlesAreHeadings() {
    setContent(ArEntryUiState.NeedsCamera(refusedForGood = false))

    node(ArEntryTestTags.PERMISSION_TITLE)
        .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
  }

  /**
   * Breaks if the ready state, which the route replaces with the AR view, shows a message or a
   * button of another state for the frame before it is replaced.
   */
  @Test
  fun readyShowsNoMessageAndNoButton() {
    setContent(ArEntryUiState.Ready)

    node(ArEntryTestTags.BACK).assertIsDisplayed()
    node(ArEntryTestTags.CHECKING).assertDoesNotExist()
    node(ArEntryTestTags.PERMISSION_TITLE).assertDoesNotExist()
    node(ArEntryTestTags.INSTALL_TITLE).assertDoesNotExist()
    node(ArEntryTestTags.UNAVAILABLE_TITLE).assertDoesNotExist()
    assertNoButton()
  }

  /** Breaks if the preview of the loader no longer builds. */
  @Test
  fun thePreviewOfTheLoaderRenders() {
    composeTestRule.setContent { ArEntryCheckingPreview() }

    node(ArEntryTestTags.CHECKING).assertIsDisplayed()
  }

  /** Breaks if the preview of the install of the AR services no longer builds. */
  @Test
  fun thePreviewOfTheInstallRenders() {
    composeTestRule.setContent { ArEntryInstallPreview() }

    node(ArEntryTestTags.INSTALL).assertIsDisplayed()
  }

  /** Breaks if the preview of the camera request no longer builds. */
  @Test
  fun thePreviewOfTheCameraRequestRenders() {
    composeTestRule.setContent { ArEntryCameraPreview() }

    node(ArEntryTestTags.ALLOW_CAMERA).assertIsDisplayed()
  }

  /** Breaks if the preview of a phone without AR and without a map gains a button. */
  @Test
  fun thePreviewOfAPhoneWithoutArShowsNoButton() {
    composeTestRule.setContent { ArEntryUnavailableCannotRetryPreview() }

    node(ArEntryTestTags.UNAVAILABLE_TITLE).assertTextEquals(text(R.string.ar_unavailable_title))
    node(ArEntryTestTags.TRY_AGAIN).assertDoesNotExist()
    node(ArEntryTestTags.OPEN_MAP).assertDoesNotExist()
  }

  /** Breaks if the preview of a check that could not tell loses "Try again" or gains the map. */
  @Test
  fun thePreviewOfACheckThatCouldNotTellShowsTryAgainAlone() {
    composeTestRule.setContent { ArEntryUnavailableCanRetryPreview() }

    node(ArEntryTestTags.UNAVAILABLE_TITLE).assertTextEquals(text(R.string.ar_unknown_title))
    node(ArEntryTestTags.TRY_AGAIN).assertIsDisplayed()
    node(ArEntryTestTags.OPEN_MAP).assertDoesNotExist()
  }

  /** Breaks if the preview of a phone without AR and with a map loses "Open the map". */
  @Test
  fun thePreviewOfAPhoneWithoutArAndAMapShowsTheMapAlone() {
    composeTestRule.setContent { ArEntryUnavailableCanOpenMapPreview() }

    node(ArEntryTestTags.UNAVAILABLE_TITLE).assertTextEquals(text(R.string.ar_unavailable_title))
    node(ArEntryTestTags.OPEN_MAP).assertIsDisplayed()
    node(ArEntryTestTags.TRY_AGAIN).assertDoesNotExist()
  }

  /** Breaks if the preview of a check that could not tell, with a map, loses one of its buttons. */
  @Test
  fun thePreviewOfACheckThatCouldNotTellAndAMapShowsBothButtons() {
    composeTestRule.setContent { ArEntryUnavailableCanOpenMapAndRetryPreview() }

    node(ArEntryTestTags.UNAVAILABLE_TITLE).assertTextEquals(text(R.string.ar_unknown_title))
    node(ArEntryTestTags.TRY_AGAIN).assertIsDisplayed()
    node(ArEntryTestTags.OPEN_MAP).assertIsDisplayed()
  }
}
