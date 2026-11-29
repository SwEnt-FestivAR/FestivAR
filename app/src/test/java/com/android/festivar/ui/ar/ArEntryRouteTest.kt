// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.ar

import android.Manifest
import android.app.Activity
import android.app.Application
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.festivar.model.ar.ArAvailability
import com.android.festivar.model.ar.ArSupport
import java.time.Duration
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowSystemClock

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

  private val application = ApplicationProvider.getApplicationContext<Application>()
  private lateinit var activity: Activity

  /** The route as the app builds it: its own way to the settings and to the install. */
  private fun setRouteAsInTheApp(viewModel: ArEntryViewModel) {
    composeTestRule.setContent {
      activity = checkNotNull(LocalActivity.current)
      ArEntryRoute(
          onReady = {},
          onNotNow = {},
          onOpenMap = null,
          onBack = {},
          ready = { Box(Modifier.testTag(READY)) },
          viewModel = viewModel,
      )
    }
    composeTestRule.waitForIdle()
  }

  /** Gives the route the answer of the system to the camera request it has just made. */
  private fun answerTheCameraRequest(granted: Boolean) {
    val request = shadowOf(activity).lastRequestedPermission
    val answer =
        if (granted) PackageManager.PERMISSION_GRANTED else PackageManager.PERMISSION_DENIED
    composeTestRule.runOnUiThread {
      activity.onRequestPermissionsResult(
          request.requestCode,
          request.requestedPermissions,
          intArrayOf(answer),
      )
    }
    composeTestRule.waitForIdle()
  }

  /**
   * Breaks if a camera refused for good in an earlier run leaves "Allow camera" dead: the refusal
   * comes back at once with no dialog, and the next tap has to open the settings of this app.
   */
  @Test
  fun aRefusalWithNoDialogSendsTheNextTapToTheSettingsOfTheApp() {
    val viewModel = ArEntryViewModel(ArSupport { ArAvailability.SUPPORTED })
    setRouteAsInTheApp(viewModel)

    composeTestRule.onNodeWithTag(ArEntryTestTags.ALLOW_CAMERA).performClick()
    answerTheCameraRequest(granted = false)
    assertEquals(ArEntryUiState.NeedsCamera(refusedForGood = true), viewModel.uiState.value)
    shadowOf(application).clearNextStartedActivities()
    composeTestRule.onNodeWithTag(ArEntryTestTags.ALLOW_CAMERA).performClick()

    val opened = shadowOf(application).nextStartedActivity
    assertEquals(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, opened.action)
    assertEquals(Uri.fromParts("package", application.packageName, null), opened.data)
  }

  /**
   * Breaks if a refusal the system would ask about again is taken for a refusal for good: the
   * system recommends a rationale after it, so the dialog still shows.
   */
  @Test
  fun aRefusalTheSystemAsksAboutAgainIsNotSentToTheSettings() {
    shadowOf(application.packageManager)
        .setShouldShowRequestPermissionRationale(Manifest.permission.CAMERA, true)
    val viewModel = ArEntryViewModel(ArSupport { ArAvailability.SUPPORTED })
    setRouteAsInTheApp(viewModel)

    composeTestRule.onNodeWithTag(ArEntryTestTags.ALLOW_CAMERA).performClick()
    answerTheCameraRequest(granted = false)

    assertEquals(ArEntryUiState.NeedsCamera(refusedForGood = false), viewModel.uiState.value)
  }

  /**
   * Breaks if a dialog the user read and dismissed is taken for a refusal for good: the system
   * recommends no rationale after it either, but the answer took its time, so a dialog was shown
   * and will show again.
   */
  @Test
  fun aRefusalThatTookItsTimeIsNotSentToTheSettings() {
    val viewModel = ArEntryViewModel(ArSupport { ArAvailability.SUPPORTED })
    setRouteAsInTheApp(viewModel)

    composeTestRule.onNodeWithTag(ArEntryTestTags.ALLOW_CAMERA).performClick()
    ShadowSystemClock.advanceBy(Duration.ofSeconds(2))
    answerTheCameraRequest(granted = false)

    assertEquals(ArEntryUiState.NeedsCamera(refusedForGood = false), viewModel.uiState.value)
  }

  /** Breaks if a camera granted in the system dialog does not go on to the AR view. */
  @Test
  fun grantingTheCameraInTheDialogShowsTheArView() {
    val viewModel = ArEntryViewModel(ArSupport { ArAvailability.SUPPORTED })
    setRouteAsInTheApp(viewModel)

    composeTestRule.onNodeWithTag(ArEntryTestTags.ALLOW_CAMERA).performClick()
    answerTheCameraRequest(granted = true)

    composeTestRule.onNodeWithTag(READY).assertExists()
    composeTestRule.onNodeWithTag(ArEntryTestTags.ALLOW_CAMERA).assertDoesNotExist()
  }

  /**
   * Breaks if an install that cannot start, as on a phone without the Play Store, takes the screen
   * down with it, or is not followed by a new check.
   */
  @Test
  fun anInstallThatCannotStartKeepsTheScreenAndChecksAgain() {
    var checks = 0
    val viewModel =
        ArEntryViewModel(
            ArSupport {
              checks++
              ArAvailability.NEEDS_INSTALL
            }
        )
    setRouteAsInTheApp(viewModel)
    val checksBefore = checks

    composeTestRule.onNodeWithTag(ArEntryTestTags.INSTALL).performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(ArEntryTestTags.INSTALL).assertExists()
    assertEquals(checksBefore + 1, checks)
  }

  /**
   * Breaks if a route opened without a view model, which is how the app opens it, builds a new one
   * each time instead of taking the one its owner keeps: the answer of the check would be lost at
   * each rotation. It also breaks if the back arrow of that route is dead.
   */
  @Test
  fun aRouteOpenedWithoutAViewModelTakesTheOneOfItsOwner() {
    val owner =
        object : ViewModelStoreOwner {
          override val viewModelStore = ViewModelStore()
        }
    val factory = viewModelFactory {
      initializer { ArEntryViewModel(ArSupport { ArAvailability.UNSUPPORTED }) }
    }
    ViewModelProvider(owner, factory)[ArEntryViewModel::class.java]
    var backs = 0
    composeTestRule.setContent {
      CompositionLocalProvider(LocalViewModelStoreOwner provides owner) {
        ArEntryRoute(
            onReady = {},
            onNotNow = {},
            onOpenMap = null,
            onBack = { backs++ },
            ready = {},
        )
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(ArEntryTestTags.UNAVAILABLE_TITLE).assertExists()
    composeTestRule.onNodeWithTag(ArEntryTestTags.BACK).performClick()
    assertEquals(1, backs)
  }

  private companion object {
    const val READY = "ready"
  }
}
