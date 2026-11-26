// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.ar

import android.Manifest
import android.app.Application
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.festivar.model.ar.ArAvailability
import com.android.festivar.model.ar.ArSupport
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf

@RunWith(AndroidJUnit4::class)
class ArEntryRouteTest {
  @get:Rule val composeTestRule = createComposeRule()

  /**
   * Breaks if a rebuilt screen, as after a rotation that keeps the ViewModel in Ready, calls
   * onReady a second time for the same arrival.
   */
  @Test
  fun onReadyIsCalledOnceAcrossARotation() {
    shadowOf(ApplicationProvider.getApplicationContext<Application>())
        .grantPermissions(Manifest.permission.CAMERA)
    val viewModel = ArEntryViewModel(ArSupport { ArAvailability.SUPPORTED })
    var readyCalls = 0
    val restoration = StateRestorationTester(composeTestRule)
    restoration.setContent {
      ArEntryRoute(
          onReady = { readyCalls++ },
          onNotNow = {},
          onOpenMap = {},
          onBack = {},
          ready = {},
          viewModel = viewModel,
      )
    }
    composeTestRule.waitForIdle()
    assertEquals(ArEntryUiState.Ready, viewModel.uiState.value)
    assertEquals(1, readyCalls)

    restoration.emulateSavedInstanceStateRestore()
    composeTestRule.waitForIdle()

    assertEquals(1, readyCalls)
  }

  private fun setRoute(viewModel: ArEntryViewModel, calls: MutableList<String>) {
    composeTestRule.setContent {
      ArEntryRoute(
          onReady = {},
          onNotNow = {},
          onOpenMap = null,
          onBack = {},
          ready = {},
          onOpenSettings = { calls += "settings" },
          onInstall = { calls += "install" },
          viewModel = viewModel,
      )
    }
    composeTestRule.waitForIdle()
  }

  /**
   * Breaks if a camera refused for good still launches the system dialog, which no longer shows,
   * instead of opening the settings.
   */
  @Test
  fun aCameraRefusedForGoodOpensTheSettings() {
    val viewModel = ArEntryViewModel(ArSupport { ArAvailability.SUPPORTED })
    viewModel.onCameraAnswered(
        granted = false,
        rationaleBefore = true,
        rationaleAfter = false,
        answeredAtOnce = false,
    )
    val calls = mutableListOf<String>()
    setRoute(viewModel, calls)

    composeTestRule.onNodeWithTag(ArEntryTestTags.ALLOW_CAMERA).performClick()

    assertEquals(listOf("settings"), calls)
  }

  /**
   * Breaks if the install button does not start the install, or leaves the screen as it is when the
   * Play Store does not open: AR is checked again right away.
   */
  @Test
  fun theInstallButtonStartsTheInstallAndChecksAgain() {
    var checks = 0
    val viewModel =
        ArEntryViewModel(
            ArSupport {
              checks++
              ArAvailability.NEEDS_INSTALL
            }
        )
    val calls = mutableListOf<String>()
    setRoute(viewModel, calls)
    assertEquals(ArEntryUiState.NeedsInstall, viewModel.uiState.value)
    val checksBefore = checks

    composeTestRule.onNodeWithTag(ArEntryTestTags.INSTALL).performClick()
    composeTestRule.waitForIdle()

    assertEquals(listOf("install"), calls)
    assertEquals(checksBefore + 1, checks)
  }

  /** Breaks if "Try again" of the route does not run the check again. */
  @Test
  fun tryAgainRunsTheCheckAgain() {
    var checks = 0
    val viewModel =
        ArEntryViewModel(
            ArSupport {
              checks++
              ArAvailability.UNKNOWN
            }
        )
    setRoute(viewModel, mutableListOf())
    val checksBefore = checks

    composeTestRule.onNodeWithTag(ArEntryTestTags.TRY_AGAIN).performClick()
    composeTestRule.waitForIdle()

    assertEquals(checksBefore + 1, checks)
  }

  /**
   * Breaks if a camera that was only refused once is sent to the settings, where the system dialog
   * would still show.
   */
  @Test
  fun aCameraRefusedOnceDoesNotOpenTheSettings() {
    val viewModel = ArEntryViewModel(ArSupport { ArAvailability.SUPPORTED })
    viewModel.onCameraAnswered(
        granted = false,
        rationaleBefore = false,
        rationaleAfter = true,
        answeredAtOnce = false,
    )
    val calls = mutableListOf<String>()
    setRoute(viewModel, calls)

    composeTestRule.onNodeWithTag(ArEntryTestTags.ALLOW_CAMERA).performClick()

    assertEquals(emptyList<String>(), calls)
  }
}
