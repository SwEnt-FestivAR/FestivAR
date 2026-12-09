// Co-authored-by: Claude Fable 5.2 <noreply@anthropic.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.ar

import android.Manifest
import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.festivar.R
import com.android.festivar.model.ar.ArAvailability
import com.android.festivar.model.ar.ArSupport
import com.android.festivar.model.ar.HeadingSource
import com.android.festivar.model.authentication.AuthRepository
import com.android.festivar.model.datarepository.DataRepositoryLocal
import com.android.festivar.model.map.geometry.LocalPosition
import com.android.festivar.model.map.placedobject.PlacedObject
import com.android.festivar.model.map.placedobject.PlacedObjectKind
import io.mockk.mockk
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf

private const val TITLE = "Summer festival"
private const val EVENT = "event-1"
private const val USER = "user-1"

@RunWith(AndroidJUnit4::class)
class ArRouteTest {
  @get:Rule val composeTestRule = createComposeRule()

  private val application = ApplicationProvider.getApplicationContext<Application>()
  private var checks = 0
  private var backs = 0
  private var camerasBuilt = 0
  private lateinit var arViewModel: ArViewModel
  private val data = DataRepositoryLocal(authRepository = mockk<AuthRepository>())
  private val noCompass =
      object : HeadingSource {
        override val headings = emptyFlow<Double>()
      }

  /** A stand-in for the camera: it counts how often it is built anew and keeps what it is given. */
  private val camera: @Composable (ArViewModel) -> Unit = { viewModel ->
    arViewModel = viewModel
    remember { camerasBuilt++ }
    Box(Modifier.fillMaxSize())
  }

  private fun setRoute(cameraGranted: Boolean = true, viewModel: ArViewModel? = null) {
    if (cameraGranted) shadowOf(application).grantPermissions(Manifest.permission.CAMERA)
    val entry =
        ArEntryViewModel(
            ArSupport {
              checks++
              ArAvailability.SUPPORTED
            }
        )
    composeTestRule.setContent {
      if (viewModel == null) {
        // The view model the route builds by itself, as the app does.
        ArRoute(
            eventId = EVENT,
            userId = USER,
            dataRepository = data,
            title = TITLE,
            onBack = { backs++ },
            onOpenMap = null,
            entry = entry,
            camera = camera,
        )
      } else {
        ArRoute(
            eventId = EVENT,
            userId = USER,
            dataRepository = data,
            title = TITLE,
            onBack = { backs++ },
            onOpenMap = null,
            entry = entry,
            viewModel = viewModel,
            camera = camera,
        )
      }
    }
    composeTestRule.waitForIdle()
  }

  private fun node(tag: String) = composeTestRule.onNodeWithTag(tag)

  /** What the camera tells the screen, on the main thread as the AR session does. */
  private fun theCameraSays(event: ArViewModel.() -> Unit) {
    composeTestRule.runOnUiThread { arViewModel.event() }
    composeTestRule.waitForIdle()
  }

  /**
   * Breaks if a phone that passed the checks is not shown the AR view of its event: no camera, or a
   * view that does not say what it is the view of.
   */
  @Test
  fun aReadyPhoneGetsTheArViewOfTheEvent() {
    setRoute()

    assertEquals(1, camerasBuilt)
    composeTestRule
        .onNode(
            hasTestTag(ArScreenTestTags.TITLE_PILL).and(hasAnyDescendant(hasText(TITLE))),
            useUnmergedTree = true,
        )
        .assertExists()
    node(ArEntryTestTags.ALLOW_CAMERA).assertDoesNotExist()
  }

  /** Breaks if the camera is started before it is granted. */
  @Test
  fun withoutTheCameraNoArViewIsBuilt() {
    setRoute(cameraGranted = false)

    assertEquals(0, camerasBuilt)
    node(ArEntryTestTags.ALLOW_CAMERA).assertExists()
  }

  /** Breaks if "Not now" on the camera request leaves the user on a screen with no way on. */
  @Test
  fun notNowLeavesTheRoute() {
    setRoute(cameraGranted = false)

    node(ArEntryTestTags.NOT_NOW).performClick()

    assertEquals(1, backs)
  }

  /** Breaks if the back arrow over the camera does not leave the route. */
  @Test
  fun theBackArrowOfTheArViewLeavesTheRoute() {
    setRoute()

    node(ArScreenTestTags.BACK).performClick()

    assertEquals(1, backs)
  }

  /** Breaks if what the camera sees does not reach the screen: the step shown stays "scanning". */
  @Test
  fun whatTheCameraSeesMovesTheScreenOn() {
    setRoute()
    node(ArScreenTestTags.STATE_PILL)
        .assertTextEquals(application.getString(R.string.ar_state_scanning))

    theCameraSays { onPlaneFound() }
    node(ArScreenTestTags.STATE_PILL)
        .assertTextEquals(application.getString(R.string.ar_state_found))

    theCameraSays { onAnchorPlaced(null) }
    node(ArScreenTestTags.STATE_PILL)
        .assertTextEquals(application.getString(R.string.ar_state_placed))
  }

  /**
   * Breaks if "Try again" after a failure does less than start over: the phone is checked again,
   * the message leaves, and the AR view is built anew, since the one that failed cannot be revived.
   */
  @Test
  fun tryAgainChecksThePhoneAgainAndBuildsANewArView() {
    setRoute()
    theCameraSays { onSessionFailed() }
    node(ArScreenTestTags.FAILED_TITLE).assertExists()
    val checksBefore = checks

    node(ArScreenTestTags.TRY_AGAIN).performClick()
    composeTestRule.waitForIdle()

    assertEquals(checksBefore + 1, checks)
    assertEquals(2, camerasBuilt)
    node(ArScreenTestTags.FAILED_TITLE).assertDoesNotExist()
  }

  /**
   * Breaks if the screen alone, outside the route, does not pass "Try again" on to its caller, who
   * is the one that can check the phone again.
   */
  @Test
  fun tryAgainOfTheScreenAsksItsCallerToCheckAgain() {
    val viewModel = ArViewModel(EVENT, USER, data, noCompass)
    var checkAgains = 0
    composeTestRule.setContent {
      ArScreen(
          title = TITLE,
          onBack = {},
          onCheckAgain = { checkAgains++ },
          viewModel = viewModel,
          camera = camera,
      )
    }
    composeTestRule.runOnUiThread { viewModel.onSessionFailed() }
    composeTestRule.waitForIdle()

    node(ArScreenTestTags.TRY_AGAIN).performClick()
    composeTestRule.waitForIdle()

    assertEquals(1, checkAgains)
    // The screen is shown, so the objects of the event were read meanwhile: there are none.
    assertEquals(ArUiState(objectsLoaded = true), viewModel.uiState.value)
  }

  /**
   * Breaks if the view model the route builds is not the one of the event and the user it was
   * given: the objects of the event would not be drawn.
   */
  @Test
  fun theRouteFollowsTheObjectsOfItsEvent() {
    val stage =
        PlacedObject(
            "stage",
            EVENT,
            "Main stage",
            PlacedObjectKind.STAGE,
            LocalPosition(0.0, 5.0),
            6.0,
            4.0,
            1.0,
            0.0,
        )
    runBlocking { data.placedObjectsRepository!!.addObject(stage) }

    setRoute()

    assertEquals(listOf(stage), arViewModel.uiState.value.objects)
  }

  /** Breaks if the route builds a view model of its own when it is given one. */
  @Test
  fun theRouteUsesTheViewModelItIsGiven() {
    val given = ArViewModel(EVENT, USER, data, noCompass)

    setRoute(viewModel = given)

    assertSame(given, arViewModel)
  }
}
