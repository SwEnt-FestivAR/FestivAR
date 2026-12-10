// Co-authored-by: Claude Fable 5.2 <noreply@anthropic.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: OpenAI Codex <noreply@openai.com>
package com.android.festivar.ui.ar

import android.Manifest
import android.app.Activity
import android.app.Application
import android.content.pm.ActivityInfo
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import com.android.festivar.model.event.Event
import com.android.festivar.model.event.EventsRepositoryLocal
import com.android.festivar.model.event.role.Role
import com.android.festivar.model.map.geometry.LocalPosition
import com.android.festivar.model.map.placedobject.PlacedObject
import com.android.festivar.model.map.placedobject.PlacedObjectKind
import com.android.festivar.model.map.placedobject.PlacedObjectsRepositoryLocal
import com.android.festivar.model.user.User
import io.mockk.mockk
import java.time.ZonedDateTime
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf

private const val TITLE = "Summer festival"
private const val EVENT = "event-1"
private const val USER = "user-1"

private const val OTHER_OWNER = "owner-1"

/** The stored event [EVENT], where [USER] has [role]. Another member owns it unless [USER] does. */
private fun eventOf(role: Role): Event {
  val start = ZonedDateTime.now()
  val owner = if (role == Role.OWNER) USER else OTHER_OWNER
  val roles = mapOf(owner to Role.OWNER, USER to role)
  return Event(
      eventId = EVENT,
      ownerId = owner,
      title = TITLE,
      members = roles.keys.map { User(it) },
      roles = roles,
      startDate = start,
      endDate = start.plusHours(2),
  )
}

@RunWith(AndroidJUnit4::class)
class ArRouteTest {
  @get:Rule val composeTestRule = createComposeRule()

  private val application = ApplicationProvider.getApplicationContext<Application>()
  private var checks = 0
  private var backs = 0
  private var camerasBuilt = 0
  private lateinit var arViewModel: ArViewModel
  /** The event seen by a visitor, who may look at its layout but not change it. */
  private val data =
      DataRepositoryLocal(
          authRepository = mockk<AuthRepository>(),
          eventsRepository = EventsRepositoryLocal(listOf(eventOf(Role.VISITOR))),
      )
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
   * Breaks if the AR view does not lock the orientation while it is shown, or does not give back
   * the one it found when it leaves: a rotation would drop the anchor, or the rest of the app would
   * stay locked.
   */
  @Test
  fun theArViewLocksTheOrientationUntilItLeaves() {
    val viewModel = ArViewModel(EVENT, USER, data, noCompass)
    var shown by mutableStateOf(false)
    var activity: Activity? = null
    composeTestRule.setContent {
      activity = LocalActivity.current
      if (shown) {
        ArScreen(
            title = TITLE,
            onBack = {},
            onCheckAgain = {},
            viewModel = viewModel,
            camera = camera,
        )
      }
    }
    val host = checkNotNull(activity)

    composeTestRule.runOnUiThread {
      host.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_USER
      shown = true
    }
    composeTestRule.waitForIdle()
    assertEquals(ActivityInfo.SCREEN_ORIENTATION_LOCKED, host.requestedOrientation)

    composeTestRule.runOnUiThread { shown = false }
    composeTestRule.waitForIdle()
    assertEquals(ActivityInfo.SCREEN_ORIENTATION_USER, host.requestedOrientation)
  }

  /**
   * Breaks if the AR view shown where no activity is given, as in a preview, crashes on the lock or
   * its release, or locks an activity it was not given.
   */
  @Test
  fun withoutAnActivityTheArViewLocksNothing() {
    val viewModel = ArViewModel(EVENT, USER, data, noCompass)
    var shown by mutableStateOf(true)
    var activity: Activity? = null
    composeTestRule.setContent {
      activity = LocalActivity.current
      CompositionLocalProvider(LocalActivity provides null) {
        if (shown) {
          ArScreen(
              title = TITLE,
              onBack = {},
              onCheckAgain = {},
              viewModel = viewModel,
              camera = camera,
          )
        }
      }
    }
    val host = checkNotNull(activity)
    assertEquals(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED, host.requestedOrientation)

    composeTestRule.runOnUiThread { shown = false }
    composeTestRule.waitForIdle()

    assertEquals(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED, host.requestedOrientation)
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

  private val stage =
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

  /** The AR view of the owner of an event that has a stage, as the app shows it. */
  private fun setRouteOfAnOwnerWithAStage(): ArViewModel {
    val event = eventOf(Role.OWNER)
    val objects = PlacedObjectsRepositoryLocal()
    runBlocking { objects.addObject(stage) }
    val viewModel =
        ArViewModel(
            EVENT,
            USER,
            DataRepositoryLocal(
                authRepository = mockk<AuthRepository>(),
                eventsRepository = EventsRepositoryLocal(listOf(event)),
                placedObjectsRepository = objects,
            ),
            noCompass,
        )
    setRoute(viewModel = viewModel)
    composeTestRule.waitUntil {
      viewModel.uiState.value.canEditLayout && viewModel.uiState.value.objects.isNotEmpty()
    }
    return viewModel
  }

  private fun click(tag: String) {
    node(tag).performClick()
    composeTestRule.waitForIdle()
  }

  /**
   * Breaks if the choice of what the user stands at, made on the screen, does not reach the view
   * model: the anchor would be placed at the origin of the site whatever they chose.
   */
  @Test
  fun theScreenPassesOnWhatTheUserStandsAt() {
    val viewModel = setRouteOfAnOwnerWithAStage()
    theCameraSays { onPlaneFound() }

    click(ArLayoutTestTags.anchorObject(stage.objectId))
    assertEquals(stage.objectId, viewModel.uiState.value.anchorReferenceId)

    click(ArLayoutTestTags.ANCHOR_ORIGIN)
    assertNull(viewModel.uiState.value.anchorReferenceId)
  }

  /**
   * Breaks if a control of the placed layout is not wired to its own action: the chip of a kind to
   * the filter, a turn button to the turn, "Realign" and its "Cancel" to the realignment.
   */
  @Test
  fun theScreenPassesOnTheFilterTheTurnAndTheRealignment() {
    val viewModel = setRouteOfAnOwnerWithAStage()
    theCameraSays {
      onPlaneFound()
      onAnchorPlaced(null)
    }

    click(ArLayoutTestTags.kindChip(PlacedObjectKind.STAGE))
    assertEquals(setOf(PlacedObjectKind.STAGE), viewModel.uiState.value.kindFilter)

    click(ArLayoutTestTags.TURN_LEFT)
    assertEquals(LAYOUT_NUDGE_DEGREES, viewModel.uiState.value.headingOffsetDegrees, 0.0)

    click(ArLayoutTestTags.REALIGN)
    assertTrue(viewModel.uiState.value.realigning)

    click(ArLayoutTestTags.CANCEL_REALIGN)
    assertFalse(viewModel.uiState.value.realigning)
  }

  /**
   * Breaks if "Cancel" of the hint shown while an object is added does not end the adding in the
   * view model: the next tap on the ground would still store an object. That the dialog starts the
   * adding is checked on a device, in `ArScreenTest`.
   */
  @Test
  fun theScreenPassesOnTheCancelOfAnAdd() {
    val viewModel = setRouteOfAnOwnerWithAStage()
    theCameraSays {
      onPlaneFound()
      onAnchorPlaced(null)
      onAddRequested(PlacedObjectKind.TENT, "Tent 2")
    }
    assertEquals(GroundTap.ADD_OBJECT, viewModel.uiState.value.groundTap)

    click(ArLayoutTestTags.CANCEL_ADD)
    assertNull(viewModel.uiState.value.addingKind)
  }

  /**
   * Breaks if a confirmed delete on the screen does not delete the selected object, or if the line
   * that says so is never marked as shown: it would stay over the camera for good.
   */
  @Test
  fun theScreenPassesOnADeleteAndThatItWasSaid() {
    val viewModel = setRouteOfAnOwnerWithAStage()
    theCameraSays {
      onPlaneFound()
      onAnchorPlaced(null)
      onObjectTapped("stage")
    }

    click(ArLayoutTestTags.DELETE)
    click(ArLayoutTestTags.DELETE_CONFIRM)
    composeTestRule.waitUntil { viewModel.uiState.value.objects.isEmpty() }
    assertEquals(ArChange.DELETED, viewModel.uiState.value.lastChange)

    composeTestRule.mainClock.advanceTimeBy(CHANGE_SHOWN_MILLIS)
    composeTestRule.waitForIdle()
    assertNull(viewModel.uiState.value.lastChange)
  }

  /**
   * Breaks if an event found deleted leaves the user on the controls of a layout nobody can change,
   * or on a message with no way out: it must cover the camera and its button must leave the route.
   */
  @Test
  fun anEventThatIsGoneIsSaidAndItsButtonLeaves() {
    // DataRepositoryLocal starts with no event, so the event of the view is not stored.
    val noEvent = DataRepositoryLocal(authRepository = mockk<AuthRepository>())
    setRoute(viewModel = ArViewModel(EVENT, USER, noEvent, noCompass))
    composeTestRule.waitUntil { arViewModel.uiState.value.isGone }

    node(ArGoneTestTags.TITLE).assertExists()
    node(ArScreenTestTags.SHEET_TITLE).assertDoesNotExist()
    node(ArGoneTestTags.CLOSE).performClick()

    assertEquals(1, backs)
  }
}
