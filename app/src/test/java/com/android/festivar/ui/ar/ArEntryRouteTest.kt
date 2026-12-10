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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.festivar.model.ar.ArAvailability
import com.android.festivar.model.ar.ArSupport
import com.android.festivar.model.event.EventsRepositoryLocal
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

  private fun setRoute(viewModel: ArEntryViewModel, calls: MutableList<String>) {
    composeTestRule.setContent {
      activity = checkNotNull(LocalActivity.current)
      ArEntryRoute(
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
    val viewModel = arEntry(ArSupport { ArAvailability.SUPPORTED })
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
   * Breaks if the install button does not call the install action, or AR is not checked again right
   * after it.
   */
  @Test
  fun theInstallButtonStartsTheInstallAndChecksAgain() {
    var checks = 0
    val viewModel =
        arEntry(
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
        arEntry(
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
   * would still show, or if "Allow camera" does nothing at all instead of asking for the camera.
   */
  @Test
  fun aCameraRefusedOnceDoesNotOpenTheSettings() {
    val viewModel = arEntry(ArSupport { ArAvailability.SUPPORTED })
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
    assertEquals(
        listOf(Manifest.permission.CAMERA),
        shadowOf(activity).lastRequestedPermission.requestedPermissions.toList(),
    )
  }

  private val application = ApplicationProvider.getApplicationContext<Application>()
  private lateinit var activity: Activity

  /** The route as the app builds it: its own way to the settings and to the install. */
  private fun setRouteAsInTheApp(viewModel: ArEntryViewModel) {
    composeTestRule.setContent {
      activity = checkNotNull(LocalActivity.current)
      ArEntryRoute(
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
    val viewModel = arEntry(ArSupport { ArAvailability.SUPPORTED })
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
    val viewModel = arEntry(ArSupport { ArAvailability.SUPPORTED })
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
    val viewModel = arEntry(ArSupport { ArAvailability.SUPPORTED })
    setRouteAsInTheApp(viewModel)

    composeTestRule.onNodeWithTag(ArEntryTestTags.ALLOW_CAMERA).performClick()
    ShadowSystemClock.advanceBy(Duration.ofSeconds(2))
    answerTheCameraRequest(granted = false)

    assertEquals(ArEntryUiState.NeedsCamera(refusedForGood = false), viewModel.uiState.value)
  }

  /**
   * Breaks if a second tap on "Allow camera", before the system dialog covers the screen, asks
   * again: its time would replace the time of the first request, and a dialog the user dismissed
   * after more than a second would be read as a refusal with no dialog, sending them to the
   * settings for a camera the system still asks about. Also breaks if the button stays dead once
   * the answer came.
   */
  @Test
  fun aSecondTapOnAllowCameraDoesNotAskAgainUntilTheAnswerCame() {
    val viewModel = arEntry(ArSupport { ArAvailability.SUPPORTED })
    setRouteAsInTheApp(viewModel)

    composeTestRule.onNodeWithTag(ArEntryTestTags.ALLOW_CAMERA).performClick()
    ShadowSystemClock.advanceBy(Duration.ofMillis(900))
    composeTestRule.onNodeWithTag(ArEntryTestTags.ALLOW_CAMERA).performClick()
    ShadowSystemClock.advanceBy(Duration.ofMillis(200))
    answerTheCameraRequest(granted = false)
    assertEquals(ArEntryUiState.NeedsCamera(refusedForGood = false), viewModel.uiState.value)

    composeTestRule.onNodeWithTag(ArEntryTestTags.ALLOW_CAMERA).performClick()
    answerTheCameraRequest(granted = false)
    assertEquals(ArEntryUiState.NeedsCamera(refusedForGood = true), viewModel.uiState.value)
  }

  /** Breaks if a camera granted in the system dialog does not go on to the AR view. */
  @Test
  fun grantingTheCameraInTheDialogShowsTheArView() {
    val viewModel = arEntry(ArSupport { ArAvailability.SUPPORTED })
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
        arEntry(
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
   * Breaks if the view model the app gives the route builds a new one each time instead of taking
   * the one its owner keeps: the answer of the check would be lost at each rotation. It also breaks
   * if the back arrow of that route is dead.
   */
  @Test
  fun theViewModelOfTheAppIsTheOneOfItsOwner() {
    val owner =
        object : ViewModelStoreOwner {
          override val viewModelStore = ViewModelStore()
        }
    val factory = viewModelFactory {
      initializer { arEntry(ArSupport { ArAvailability.UNSUPPORTED }) }
    }
    ViewModelProvider(owner, factory)[ArEntryViewModel::class.java]
    var backs = 0
    composeTestRule.setContent {
      CompositionLocalProvider(LocalViewModelStoreOwner provides owner) {
        ArEntryRoute(
            onNotNow = {},
            onOpenMap = null,
            onBack = { backs++ },
            ready = {},
            // A new one would find no event here, and leave.
            viewModel = arEntryViewModel(AR_EVENT, AR_USER, EventsRepositoryLocal()),
        )
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(ArEntryTestTags.UNAVAILABLE_TITLE).assertExists()
    composeTestRule.onNodeWithTag(ArEntryTestTags.BACK).performClick()
    assertEquals(1, backs)
  }

  /** A lifecycle the test moves by hand, resumed as the screen is when it shows. */
  private val screen =
      object : LifecycleOwner {
        override val lifecycle = LifecycleRegistry.createUnsafe(this)
      }

  /** The route as the app builds it, on a lifecycle that [leaveAndComeBack] can move. */
  private fun setRouteOnItsLifecycle(viewModel: ArEntryViewModel) {
    screen.lifecycle.currentState = Lifecycle.State.RESUMED
    composeTestRule.setContent {
      activity = checkNotNull(LocalActivity.current)
      CompositionLocalProvider(LocalLifecycleOwner provides screen) {
        ArEntryRoute(
            onNotNow = {},
            onOpenMap = null,
            onBack = {},
            ready = { Box(Modifier.testTag(READY)) },
            viewModel = viewModel,
        )
      }
    }
    composeTestRule.waitForIdle()
  }

  /**
   * Breaks if a request whose answer never came leaves "Allow camera" dead once the user is back on
   * the screen: the tap after the return has to ask again. It does when its refusal, which comes at
   * once, is read as a refusal with no dialog; an ignored tap would leave the two seconds of the
   * first request on the clock.
   */
  @Test
  fun aRequestWithNoAnswerCanBeMadeAgainOnceTheUserIsBack() {
    val viewModel = arEntry(ArSupport { ArAvailability.SUPPORTED })
    setRouteOnItsLifecycle(viewModel)
    composeTestRule.onNodeWithTag(ArEntryTestTags.ALLOW_CAMERA).performClick()

    leaveAndComeBack()
    ShadowSystemClock.advanceBy(Duration.ofSeconds(2))
    composeTestRule.onNodeWithTag(ArEntryTestTags.ALLOW_CAMERA).performClick()
    answerTheCameraRequest(granted = false)

    assertEquals(ArEntryUiState.NeedsCamera(refusedForGood = true), viewModel.uiState.value)
  }

  /**
   * What the screen lives when the user goes to another app, the settings for instance, and back.
   */
  private fun leaveAndComeBack() {
    composeTestRule.runOnUiThread {
      screen.lifecycle.currentState = Lifecycle.State.STARTED
      screen.lifecycle.currentState = Lifecycle.State.RESUMED
    }
    composeTestRule.waitForIdle()
  }

  /**
   * Breaks if a camera granted in the settings is not noticed when the user comes back: the screen
   * would keep asking for a camera it already has.
   */
  @Test
  fun aCameraGrantedInTheSettingsIsNoticedOnTheWayBack() {
    val viewModel = arEntry(ArSupport { ArAvailability.SUPPORTED })
    setRouteOnItsLifecycle(viewModel)
    assertEquals(ArEntryUiState.NeedsCamera(refusedForGood = false), viewModel.uiState.value)

    shadowOf(application).grantPermissions(Manifest.permission.CAMERA)
    leaveAndComeBack()

    assertEquals(ArEntryUiState.Ready, viewModel.uiState.value)
    composeTestRule.onNodeWithTag(READY).assertExists()
  }

  /**
   * Breaks if a camera taken away in the settings while the AR view shows is not noticed when the
   * user comes back: the AR view would stay without a camera instead of asking for it again. It
   * also breaks if the camera given back after that does not bring the AR view back.
   */
  @Test
  fun aCameraTakenAwayWhileArShowsIsAskedForAgainOnTheWayBack() {
    shadowOf(application).grantPermissions(Manifest.permission.CAMERA)
    val viewModel = ArEntryViewModel(ArSupport { ArAvailability.SUPPORTED })
    setRouteOnItsLifecycle(viewModel)
    composeTestRule.onNodeWithTag(READY).assertExists()

    shadowOf(application).denyPermissions(Manifest.permission.CAMERA)
    leaveAndComeBack()

    assertEquals(ArEntryUiState.NeedsCamera(refusedForGood = false), viewModel.uiState.value)
    composeTestRule.onNodeWithTag(READY).assertDoesNotExist()
    composeTestRule.onNodeWithTag(ArEntryTestTags.ALLOW_CAMERA).assertExists()

    shadowOf(application).grantPermissions(Manifest.permission.CAMERA)
    leaveAndComeBack()

    composeTestRule.onNodeWithTag(READY).assertExists()
  }

  /**
   * Breaks if AR is not checked again when the user comes back from the Play Store, where the AR
   * services were just installed, or if it is checked more than once.
   */
  @Test
  fun comingBackFromTheInstallChecksArOnceMore() {
    var checks = 0
    val viewModel =
        arEntry(
            ArSupport {
              checks++
              ArAvailability.NEEDS_INSTALL
            }
        )
    setRouteOnItsLifecycle(viewModel)
    val checksBefore = checks

    leaveAndComeBack()

    assertEquals(checksBefore + 1, checks)
  }

  /**
   * Breaks if every return to the screen runs the AR check again, whatever the screen shows: only
   * the install can change its answer while the user is away.
   */
  @Test
  fun comingBackToAnotherStateDoesNotCheckArAgain() {
    var checks = 0
    val viewModel =
        arEntry(
            ArSupport {
              checks++
              ArAvailability.SUPPORTED
            }
        )
    setRouteOnItsLifecycle(viewModel)
    assertEquals(ArEntryUiState.NeedsCamera(refusedForGood = false), viewModel.uiState.value)
    val checksBefore = checks

    leaveAndComeBack()

    assertEquals(checksBefore, checks)
  }

  /** The route as the app builds it, under a tester that can rebuild it from its saved state. */
  private fun setRouteThatCanBeRebuilt(viewModel: ArEntryViewModel): StateRestorationTester {
    val tester = StateRestorationTester(composeTestRule)
    tester.setContent {
      activity = checkNotNull(LocalActivity.current)
      ArEntryRoute(
          onNotNow = {},
          onOpenMap = null,
          onBack = {},
          ready = { Box(Modifier.testTag(READY)) },
          viewModel = viewModel,
      )
    }
    composeTestRule.waitForIdle()
    return tester
  }

  /**
   * Breaks if what the system said about a rationale when the request left is lost when the
   * activity is rebuilt under the system dialog: the last refusal the system asks about would not
   * be seen as a refusal for good.
   */
  @Test
  fun theRationaleOfARequestSurvivesARebuildOfTheActivity() {
    shadowOf(application.packageManager)
        .setShouldShowRequestPermissionRationale(Manifest.permission.CAMERA, true)
    val viewModel = arEntry(ArSupport { ArAvailability.SUPPORTED })
    val tester = setRouteThatCanBeRebuilt(viewModel)

    composeTestRule.onNodeWithTag(ArEntryTestTags.ALLOW_CAMERA).performClick()
    tester.emulateSavedInstanceStateRestore()
    shadowOf(application.packageManager)
        .setShouldShowRequestPermissionRationale(Manifest.permission.CAMERA, false)
    // The user read the dialog: only the rationale of before can tell that this refusal is the
    // last.
    ShadowSystemClock.advanceBy(Duration.ofSeconds(2))
    answerTheCameraRequest(granted = false)

    assertEquals(ArEntryUiState.NeedsCamera(refusedForGood = true), viewModel.uiState.value)
  }

  /**
   * Breaks if the time the request left is lost when the activity is rebuilt under the system
   * dialog: a refusal that comes back at once, with no dialog, would look like one that took its
   * time, and "Allow camera" would stay dead.
   */
  @Test
  fun theTimeOfARequestSurvivesARebuildOfTheActivity() {
    // Far enough from zero that a lost time cannot pass for an answer at once.
    ShadowSystemClock.advanceBy(Duration.ofSeconds(2))
    val viewModel = arEntry(ArSupport { ArAvailability.SUPPORTED })
    val tester = setRouteThatCanBeRebuilt(viewModel)

    composeTestRule.onNodeWithTag(ArEntryTestTags.ALLOW_CAMERA).performClick()
    tester.emulateSavedInstanceStateRestore()
    answerTheCameraRequest(granted = false)

    assertEquals(ArEntryUiState.NeedsCamera(refusedForGood = true), viewModel.uiState.value)
  }

  private companion object {
    const val READY = "ready"
  }
}
