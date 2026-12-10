// Co-authored-by: Claude Fable 5.2 <noreply@anthropic.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: OpenAI Codex <noreply@openai.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.ar

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.android.festivar.model.ar.anchorHeadingDegrees
import com.android.festivar.ui.theme.brandLime
import com.google.ar.core.Anchor
import com.google.ar.core.Camera
import com.google.ar.core.Config
import com.google.ar.core.Frame
import com.google.ar.core.HitResult
import com.google.ar.core.Plane
import com.google.ar.core.Pose
import com.google.ar.core.TrackingFailureReason
import com.google.ar.core.TrackingState
import io.github.sceneview.ar.ARSceneView
import io.github.sceneview.ar.arcore.createAnchorOrNull
import io.github.sceneview.ar.arcore.getUpdatedPlanes
import io.github.sceneview.ar.arcore.isValid
import io.github.sceneview.ar.rememberARCameraNode
import io.github.sceneview.math.Position
import io.github.sceneview.math.Rotation
import io.github.sceneview.math.Size
import io.github.sceneview.rememberEngine
import io.github.sceneview.rememberMaterialLoader
import io.github.sceneview.rememberOnGestureListener
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

/** The radius of the ball that marks the anchor, in metres. */
private const val MARKER_RADIUS_METERS = 0.05f

/** How much of the camera image a box hides: what stands behind it stays visible. */
private const val BOX_ALPHA = 0.35f

/** How much of the camera image the box of the selected object hides. */
private const val SELECTED_BOX_ALPHA = 0.7f

/** How high the name of an object floats above its box, in metres. */
private const val LABEL_GAP_METERS = 0.3f

/** Half of a height: a box is drawn around its centre, which is lifted by half its height. */
private const val HALF = 0.5f

/** The camera view of the AR screen, which tells [viewModel] what the AR session saw. */
@Composable
internal fun ArCamera(viewModel: ArViewModel) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()
  ArCamera(
      groundTap = state.groundTap,
      compassHeadingDegrees = state.compassHeadingDegrees,
      placements = state.placements,
      showsAnchor = state.anchorPlaced,
      onSessionStarted = viewModel::onSessionStarted,
      onSessionResumed = viewModel::onSessionResumed,
      onPlaneFound = viewModel::onPlaneFound,
      onAnchorPlaced = viewModel::onAnchorPlaced,
      onGroundTapped = viewModel::onGroundTapped,
      onObjectTapped = viewModel::onObjectTapped,
      onTrackingChanged = viewModel::onTrackingChanged,
      onSessionFailed = viewModel::onSessionFailed,
  )
}

/**
 * The camera view, the only part that talks to ARCore. It draws the detected planes, reports the
 * first piece of ground it sees, keeps one anchor shown as a ball, and draws the objects of the
 * event around it as boxes of their real size, with their names above.
 *
 * It reads the session: which plane is ground that ARCore tracks, whether a tap meets it, and the
 * poses of the camera and of the anchor. It reports each of these once and remembers no more than
 * that needs. What a tap on the ground does, where each box goes and what the screen shows are
 * decided in [ArViewModel]. The file cannot run without a real AR session, so no test can run it,
 * and it is left out of the coverage measured by Sonar (`sonar.coverage.exclusions`): nothing else
 * belongs here.
 *
 * Whatever keeps the session from running is reported as a failure, the missing AR services
 * included: the checks before this screen are where each case gets its own words.
 *
 * @param groundTap what a tap on the ground does now.
 * @param compassHeadingDegrees the latest heading of the camera given by the compass, `null` when
 *   there is none.
 * @param placements the boxes to draw around the anchor.
 * @param showsAnchor whether the anchor is drawn: not once the user moved to another area, whose
 *   anchor is still to be placed.
 * @param onSessionStarted called when a new AR session is created.
 * @param onSessionResumed called when the session runs again, after a pause or a failure.
 * @param onPlaneFound called once per session, when the first piece of ground is tracked.
 * @param onAnchorPlaced called each time a tap on the ground places or moves the anchor, with the
 *   compass heading the anchor faces, or `null` when it cannot be known.
 * @param onGroundTapped called with where a tap meets the ground while an object is being added, in
 *   metres right of the anchor and behind it.
 * @param onObjectTapped called with the identifier of a box the user tapped, while a tap on the
 *   ground does nothing: a tap that places the anchor or an object goes through the boxes.
 * @param onTrackingChanged called when the session loses track of the phone, with the reason, and
 *   with `null` when it tracks again.
 * @param onSessionFailed called when the session cannot start, stops, or ARCore is not available.
 */
@Composable
private fun ArCamera(
    groundTap: GroundTap,
    compassHeadingDegrees: Double?,
    placements: List<ArObjectPlacement>,
    showsAnchor: Boolean,
    onSessionStarted: () -> Unit,
    onSessionResumed: () -> Unit,
    onPlaneFound: () -> Unit,
    onAnchorPlaced: (Double?) -> Unit,
    onGroundTapped: (Double, Double) -> Unit,
    onObjectTapped: (String) -> Unit,
    onTrackingChanged: (ArTrackingProblem?) -> Unit,
    onSessionFailed: () -> Unit,
) {
  val engine = rememberEngine()
  val materialLoader = rememberMaterialLoader(engine)
  val cameraNode = rememberARCameraNode(engine)
  val markerColor = brandLime
  val markerMaterial = remember(materialLoader) { materialLoader.createColorInstance(markerColor) }
  val boxMaterial =
      remember(materialLoader) {
        materialLoader.createColorInstance(markerColor.copy(alpha = BOX_ALPHA))
      }
  val selectedBoxMaterial =
      remember(materialLoader) {
        materialLoader.createColorInstance(markerColor.copy(alpha = SELECTED_BOX_ALPHA))
      }
  // The callbacks of the session keep the values of their first composition: these follow.
  val currentGroundTap by rememberUpdatedState(groundTap)
  val currentHeading by rememberUpdatedState(compassHeadingDegrees)
  val currentPlacements by rememberUpdatedState(placements)
  var anchor by remember { mutableStateOf<Anchor?>(null) }
  // A tap waits here for the next frame: a frame must not be kept to be hit tested later.
  val pendingTap = remember { AtomicReference<Offset?>(null) }
  val groundSeen = remember { AtomicBoolean(false) }
  // The last problem told, so that it is told once and not at every frame.
  val trackingProblem = remember { AtomicReference<ArTrackingProblem?>(null) }
  val forgetTheSession = {
    // The anchors of a session are released with it.
    anchor = null
    pendingTap.set(null)
    groundSeen.set(false)
    trackingProblem.set(null)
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
      cameraNode = cameraNode,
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
        val problem = frame.camera.trackingProblem()
        if (trackingProblem.getAndSet(problem) != problem) onTrackingChanged(problem)
        if (!groundSeen.get() && frame.getUpdatedPlanes().any { it.isTrackedGround() }) {
          groundSeen.set(true)
          onPlaneFound()
        }
        val hit = pendingTap.getAndSet(null)?.let { frame.groundHitAt(it) }
        if (hit != null) {
          when (currentGroundTap) {
            GroundTap.PLACE_ANCHOR ->
                hit.createAnchorOrNull()?.let {
                  // The node of the previous anchor detaches it when it leaves the scene.
                  anchor = it
                  onAnchorPlaced(headingOf(it.pose, frame.camera.pose, currentHeading))
                }
            GroundTap.ADD_OBJECT ->
                anchor
                    ?.takeIf { it.trackingState == TrackingState.TRACKING }
                    ?.let {
                      // The hit seen from the anchor: x to its right, z behind it.
                      val local = it.pose.inverse().compose(hit.hitPose)
                      onGroundTapped(local.tx().toDouble(), local.tz().toDouble())
                    }
            GroundTap.NONE -> Unit
          }
        }
      },
      onGestureListener =
          rememberOnGestureListener(
              onSingleTapUp = { event, node ->
                val tapped = currentPlacements.firstOrNull { it.objectId == node?.name }
                if (tapped != null && currentGroundTap == GroundTap.NONE) {
                  onObjectTapped(tapped.objectId)
                } else {
                  pendingTap.set(Offset(event.x, event.y))
                }
              }
          ),
  ) {
    anchor
        ?.takeIf { showsAnchor }
        ?.let {
          // A moved anchor gets a new node, and what hangs from it must be built again under it:
          // without the key it stays under the node of the old anchor, which is gone, and
          // disappears.
          key(it) {
            AnchorNode(anchor = it) {
              SphereNode(
                  radius = MARKER_RADIUS_METERS,
                  materialInstance = markerMaterial,
                  // Resting on the ground, not half sunk in it.
                  position = Position(y = MARKER_RADIUS_METERS),
              )
              placements.forEach { placement ->
                // One node per object: Compose adds, moves and removes it alone.
                key(placement.objectId) {
                  val height = placement.size.heightMeters.toFloat()
                  val x = placement.placement.x.toFloat()
                  val z = placement.placement.z.toFloat()
                  CubeNode(
                      size =
                          Size(
                              placement.size.widthMeters.toFloat(),
                              height,
                              placement.size.depthMeters.toFloat(),
                          ),
                      materialInstance =
                          if (placement.selected) selectedBoxMaterial else boxMaterial,
                      position = Position(x = x, y = height * HALF, z = z),
                      rotation = Rotation(y = placement.placement.yawDegrees.toFloat()),
                      apply = { name = placement.objectId },
                  )
                  TextNode(
                      text = placement.name,
                      fontSize = remember(placement.name) { objectLabelFontSize(placement.name) },
                      position = Position(x = x, y = height + LABEL_GAP_METERS, z = z),
                      cameraPositionProvider = { cameraNode.worldPosition },
                      apply = { name = placement.objectId },
                  )
                }
              }
            }
          }
        }
  }
}

/**
 * The compass heading of an anchor at [anchorPose] seen by a camera at [cameraPose] whose compass
 * heading is [cameraHeading]. Both face their -z axis. `null` without a compass, or when the camera
 * looks straight down and so faces no direction on the ground.
 */
private fun headingOf(anchorPose: Pose, cameraPose: Pose, cameraHeading: Double?): Double? {
  if (cameraHeading == null) return null
  val camera = cameraPose.zAxis
  val anchor = anchorPose.zAxis
  return anchorHeadingDegrees(
      cameraHeading,
      -camera[0].toDouble(),
      -camera[2].toDouble(),
      -anchor[0].toDouble(),
      -anchor[2].toDouble(),
  )
}

/**
 * Why this camera does not track, `null` when it does, and while it only starts: ARCore then gives
 * no reason, and the hint of the screen already says to move the phone.
 */
private fun Camera.trackingProblem(): ArTrackingProblem? =
    if (trackingState != TrackingState.PAUSED) null
    else
        when (trackingFailureReason) {
          TrackingFailureReason.EXCESSIVE_MOTION -> ArTrackingProblem.MOVING_TOO_FAST
          TrackingFailureReason.INSUFFICIENT_LIGHT -> ArTrackingProblem.TOO_DARK
          TrackingFailureReason.INSUFFICIENT_FEATURES -> ArTrackingProblem.TOO_FEW_DETAILS
          TrackingFailureReason.CAMERA_UNAVAILABLE -> ArTrackingProblem.CAMERA_BUSY
          TrackingFailureReason.BAD_STATE -> ArTrackingProblem.OTHER
          TrackingFailureReason.NONE -> null
        }

private fun Plane.isTrackedGround() =
    trackingState == TrackingState.TRACKING && type == Plane.Type.HORIZONTAL_UPWARD_FACING

/**
 * Where the tap at [tap], in pixels of the view, meets the ground, or `null` when it meets none:
 * only inside a piece of ground ARCore is tracking, not next to it, on a ceiling or on a loose
 * point.
 */
private fun Frame.groundHitAt(tap: Offset): HitResult? =
    hitTest(tap.x, tap.y).firstOrNull { it.isOnTheGround() }

private fun HitResult.isOnTheGround() =
    isValid(
        planeTypes = setOf(Plane.Type.HORIZONTAL_UPWARD_FACING),
        point = false,
        depthPoint = false,
        instantPlacementPoint = false,
    )
