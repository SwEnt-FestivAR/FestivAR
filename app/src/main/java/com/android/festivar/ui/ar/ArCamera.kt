// Co-authored-by: Claude Fable 5.2 <noreply@anthropic.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.ar

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import com.android.festivar.ui.theme.brandLime
import com.google.ar.core.Anchor
import com.google.ar.core.Config
import com.google.ar.core.Frame
import com.google.ar.core.HitResult
import com.google.ar.core.Plane
import com.google.ar.core.TrackingState
import io.github.sceneview.ar.ARSceneView
import io.github.sceneview.ar.arcore.createAnchorOrNull
import io.github.sceneview.ar.arcore.getUpdatedPlanes
import io.github.sceneview.ar.arcore.isValid
import io.github.sceneview.math.Position
import io.github.sceneview.rememberEngine
import io.github.sceneview.rememberMaterialLoader
import io.github.sceneview.rememberOnGestureListener
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

/** The radius of the ball that marks the anchor, in metres. */
private const val MARKER_RADIUS_METERS = 0.05f

/** The camera view of the AR screen, which tells [viewModel] what the AR session saw. */
@Composable
internal fun ArCamera(viewModel: ArViewModel) {
  ArCamera(
      onSessionStarted = viewModel::onSessionStarted,
      onSessionResumed = viewModel::onSessionResumed,
      onPlaneFound = viewModel::onPlaneFound,
      // No heading yet: the camera gives the anchor its compass heading in a later PR.
      onAnchorPlaced = { viewModel.onAnchorPlaced(null) },
      onSessionFailed = viewModel::onSessionFailed,
  )
}

/**
 * The camera view, the only part that talks to ARCore. It draws the detected planes, reports the
 * first piece of ground it sees, and keeps one anchor where the user last tapped the ground, shown
 * as a ball.
 *
 * It reads the session: which plane is ground that ARCore tracks, and whether a tap meets it. It
 * reports each of these once and remembers no more than that needs. What the screen shows for a
 * report, the step and the failure message, is decided in [ArViewModel]. The file cannot run
 * without a real AR session, so no test can run it, and it is left out of the coverage measured by
 * Sonar (`sonar.coverage.exclusions`): nothing else belongs here.
 *
 * Whatever keeps the session from running is reported as a failure, the missing AR services
 * included: the checks before this screen are where each case gets its own words.
 *
 * @param onSessionStarted called when a new AR session is created.
 * @param onSessionResumed called when the session runs again, after a pause or a failure.
 * @param onPlaneFound called once per session, when the first piece of ground is tracked.
 * @param onAnchorPlaced called each time a tap on the ground places or moves the anchor.
 * @param onSessionFailed called when the session cannot start, stops, or ARCore is not available.
 */
@Composable
private fun ArCamera(
    onSessionStarted: () -> Unit,
    onSessionResumed: () -> Unit,
    onPlaneFound: () -> Unit,
    onAnchorPlaced: () -> Unit,
    onSessionFailed: () -> Unit,
) {
  val engine = rememberEngine()
  val materialLoader = rememberMaterialLoader(engine)
  val markerColor = brandLime
  val markerMaterial = remember(materialLoader) { materialLoader.createColorInstance(markerColor) }
  var anchor by remember { mutableStateOf<Anchor?>(null) }
  // A tap waits here for the next frame: a frame must not be kept to be hit tested later.
  val pendingTap = remember { AtomicReference<Offset?>(null) }
  val groundSeen = remember { AtomicBoolean(false) }
  val forgetTheSession = {
    // The anchors of a session are released with it.
    anchor = null
    pendingTap.set(null)
    groundSeen.set(false)
  }
  // The view model starts over after a failure, so what is remembered here must start over with
  // it, whichever way the failure is told. With the ground still marked as seen, it would not be
  // reported again and the screen would stay on "scanning".
  val fail = {
    forgetTheSession()
    onSessionFailed()
  }

  ARSceneView(
      modifier = Modifier.fillMaxSize(),
      engine = engine,
      materialLoader = materialLoader,
      planeFindingMode = Config.PlaneFindingMode.HORIZONTAL,
      planeRenderer = true,
      onSessionCreated = {
        forgetTheSession()
        onSessionStarted()
      },
      onSessionFailure = { fail() },
      // No frame comes while the session is paused or cannot run: a tap made just before must not
      // be placed when the frames come back, maybe minutes later.
      onSessionPaused = { pendingTap.set(null) },
      onSessionResumed = { onSessionResumed() },
      onARCoreAvailability = { problem ->
        pendingTap.set(null)
        if (problem != null) fail()
      },
      // The message of a failure is ArFailedMessage, drawn by the screen in the app's languages.
      arCoreAvailabilityOverlay = null,
      onSessionUpdated = { _, frame ->
        if (!groundSeen.get() && frame.getUpdatedPlanes().any { it.isTrackedGround() }) {
          groundSeen.set(true)
          onPlaneFound()
        }
        pendingTap.getAndSet(null)?.let { tap ->
          frame.groundAnchorAt(tap)?.let {
            // The node of the previous anchor detaches it when it leaves the scene.
            anchor = it
            onAnchorPlaced()
          }
        }
      },
      onGestureListener =
          rememberOnGestureListener(
              onSingleTapUp = { event, _ -> pendingTap.set(Offset(event.x, event.y)) }
          ),
  ) {
    anchor?.let {
      // A moved anchor gets a new node, and the ball must be built again under it: without the
      // key the ball stays under the node of the old anchor, which is gone, and disappears.
      key(it) {
        AnchorNode(anchor = it) {
          SphereNode(
              radius = MARKER_RADIUS_METERS,
              materialInstance = markerMaterial,
              // Resting on the ground, not half sunk in it.
              position = Position(y = MARKER_RADIUS_METERS),
          )
        }
      }
    }
  }
}

private fun Plane.isTrackedGround() =
    trackingState == TrackingState.TRACKING && type == Plane.Type.HORIZONTAL_UPWARD_FACING

/**
 * An anchor where the tap at [tap], in pixels of the view, meets the ground, or `null` when it
 * meets none: only inside a piece of ground ARCore is tracking, not next to it, on a ceiling or on
 * a loose point.
 */
private fun Frame.groundAnchorAt(tap: Offset): Anchor? =
    hitTest(tap.x, tap.y).firstOrNull { it.isOnTheGround() }?.createAnchorOrNull()

private fun HitResult.isOnTheGround() =
    isValid(
        planeTypes = setOf(Plane.Type.HORIZONTAL_UPWARD_FACING),
        point = false,
        depthPoint = false,
        instantPlacementPoint = false,
    )
