// Co-authored-by: Claude Fable 5.2 <noreply@anthropic.com>
package com.android.festivar.ui.ar

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.android.festivar.R
import com.android.festivar.ui.theme.AppTheme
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

/** Test tags of the AR screen. */
object ArScreenTestTags {
  const val BACK = "arScreenBack"
  const val TITLE_PILL = "arScreenTitlePill"
  const val STATE_PILL = "arScreenStatePill"
  const val HINT = "arScreenHint"
  const val SHEET_TITLE = "arScreenSheetTitle"
  const val SHEET_BODY = "arScreenSheetBody"
  const val FAILED_TITLE = "arScreenFailedTitle"
  const val TRY_AGAIN = "arScreenTryAgain"
}

/** The radius of the ball that marks the anchor, in metres. */
private const val MARKER_RADIUS_METERS = 0.05f

/**
 * AR from the first tap to the camera: [ArEntryRoute] checks the phone and the camera permission,
 * then [ArScreen] takes over. When the AR view fails, "Try again" goes through the checks again, so
 * that AR services removed meanwhile, or a camera taken back, get their own screen.
 *
 * @param title what the AR view is of, shown at its top: the name of the event.
 * @param onBack called by the back arrow of every screen, and by "Not now" on the camera request.
 * @param onOpenMap called when AR is not available and the user takes the map instead, or `null`
 *   when there is no map to offer.
 */
@Composable
fun ArRoute(
    title: String,
    onBack: () -> Unit,
    onOpenMap: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
  val entry = arEntryViewModel()
  // Counts the tries, so that each one gets an AR view of its own. The check alone is not enough
  // to rebuild it: when ARCore answers at once the state is ready again before the screen saw it
  // leave, and the failed view would stay.
  var attempt by rememberSaveable { mutableIntStateOf(0) }
  ArEntryRoute(
      onNotNow = onBack,
      onOpenMap = onOpenMap,
      onBack = onBack,
      ready = {
        key(attempt) {
          ArScreen(
              title = title,
              onBack = onBack,
              onCheckAgain = {
                attempt++
                entry.retry()
              },
              modifier = modifier,
          )
        }
      },
      modifier = modifier,
      viewModel = entry,
  )
}

/**
 * The AR screen: the camera with the ground it detects, a hint that tells the user what to do next,
 * and an anchor placed where the user taps the ground. A second tap moves the anchor.
 *
 * It expects a phone that can show AR with the camera granted, which is what [ArEntryRoute] checks.
 * A session that still cannot run, or that stops, shows [ArFailedMessage] over the camera.
 *
 * @param title what the AR view is of, shown at its top: the name of the event.
 * @param onBack called by the back arrow.
 * @param onCheckAgain called by "Try again" after a failure. It is expected to check the phone
 *   again and to show this screen anew if AR can start, which is what [ArRoute] does.
 */
@Composable
fun ArScreen(
    title: String,
    onBack: () -> Unit,
    onCheckAgain: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ArViewModel = viewModel(),
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()
  ArScreenContent(
      state = state,
      title = title,
      onBack = onBack,
      onRetry = {
        viewModel.onRetry()
        onCheckAgain()
      },
      modifier = modifier,
  ) {
    ArCamera(
        onSessionStarted = viewModel::onSessionStarted,
        onSessionResumed = viewModel::onSessionResumed,
        onPlaneFound = viewModel::onPlaneFound,
        onAnchorPlaced = viewModel::onAnchorPlaced,
        onSessionFailed = viewModel::onSessionFailed,
    )
  }
}

/**
 * What the AR screen stacks, without logic: the [camera], [ArFailedMessage] over it when [state]
 * failed, whose "Try again" calls [onRetry], and [ArOverlay] on top, with [title] and a back arrow
 * that calls [onBack]. The camera is a parameter so that a test can put a stand-in there.
 */
@Composable
fun ArScreenContent(
    state: ArUiState,
    title: String,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    camera: @Composable () -> Unit,
) {
  Box(modifier.fillMaxSize()) {
    camera()
    if (state.failed) ArFailedMessage(onRetry = onRetry)
    ArOverlay(state = state, title = title, onBack = onBack)
  }
}

/**
 * The camera view, the only part that talks to ARCore. It draws the detected planes, reports the
 * first piece of ground it sees, and keeps one anchor where the user last tapped the ground, shown
 * as a ball. It cannot run without a real AR session, so it holds no decision: those are in
 * [ArViewModel].
 *
 * Whatever keeps the session from running is reported as a failure, the missing AR services
 * included: the checks before this screen are where each case gets its own words.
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
  val markerColor = MaterialTheme.colorScheme.primary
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
      onSessionFailure = {
        forgetTheSession()
        onSessionFailed()
      },
      // No frame comes while the session is paused or cannot run: a tap made just before must not
      // be placed when the frames come back, maybe minutes later.
      onSessionPaused = { pendingTap.set(null) },
      onSessionResumed = { onSessionResumed() },
      onARCoreAvailability = { problem ->
        pendingTap.set(null)
        if (problem != null) onSessionFailed()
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

/**
 * What is drawn over the camera, without logic, as the AR frames of the Figma: the back arrow,
 * which calls [onBack], a pill with [title] and the step of [state], a dark hint in the middle
 * while the ground is looked for, and a sheet at the bottom that says what to do next. Only the
 * back arrow is left while the message of a failure has the screen.
 */
@Composable
fun ArOverlay(state: ArUiState, title: String, onBack: () -> Unit) {
  Box(Modifier.fillMaxSize()) {
    // Clear of the status bar and of a camera cutout, in portrait and in landscape.
    Row(
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            Modifier.align(Alignment.TopCenter)
                .fillMaxWidth()
                .windowInsetsPadding(
                    WindowInsets.safeDrawing.only(
                        WindowInsetsSides.Top + WindowInsetsSides.Horizontal
                    )
                )
                .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
      FilledIconButton(
          onClick = onBack,
          colors =
              IconButtonDefaults.filledIconButtonColors(
                  containerColor = MaterialTheme.colorScheme.surface,
                  contentColor = MaterialTheme.colorScheme.onSurface,
              ),
          modifier = Modifier.size(48.dp).testTag(ArScreenTestTags.BACK),
      ) {
        Icon(
            Icons.AutoMirrored.Filled.ArrowBack,
            contentDescription = stringResource(R.string.ar_back),
        )
      }
      if (state.showsHint) ArTitlePill(title = title, phase = state.phase)
    }
    if (state.showsHint) {
      if (state.phase == ArPhase.SCANNING) {
        ArScanningHint(Modifier.align(Alignment.Center).padding(horizontal = 24.dp))
      }
      ArSheet(phase = state.phase, modifier = Modifier.align(Alignment.BottomCenter))
    }
  }
}

/** The pill at the top of the AR view: [title], cut when too long, and the step of [phase]. */
@Composable
private fun ArTitlePill(title: String, phase: ArPhase) {
  Surface(
      shape = CircleShape,
      color = MaterialTheme.colorScheme.surface,
      contentColor = MaterialTheme.colorScheme.onSurface,
      modifier = Modifier.padding(start = 12.dp).testTag(ArScreenTestTags.TITLE_PILL),
  ) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
    ) {
      Text(
          title,
          style = MaterialTheme.typography.titleSmall,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f, fill = false),
      )
      Surface(
          shape = CircleShape,
          color = MaterialTheme.colorScheme.surfaceContainerHigh,
          contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
      ) {
        Text(
            stringResource(
                when (phase) {
                  ArPhase.SCANNING -> R.string.ar_state_scanning
                  ArPhase.PLANE_FOUND -> R.string.ar_state_found
                  ArPhase.ANCHOR_PLACED -> R.string.ar_state_placed
                }
            ),
            style = MaterialTheme.typography.labelMedium,
            maxLines = 1,
            modifier =
                Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    .testTag(ArScreenTestTags.STATE_PILL),
        )
      }
    }
  }
}

/** The dark hint in the middle of the camera while the ground is looked for. */
@Composable
private fun ArScanningHint(modifier: Modifier) {
  Surface(
      shape = CircleShape,
      color = MaterialTheme.colorScheme.inverseSurface,
      contentColor = MaterialTheme.colorScheme.inverseOnSurface,
      modifier = modifier,
  ) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
      Icon(Icons.Outlined.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
      Text(
          stringResource(R.string.ar_hint_scanning),
          style = MaterialTheme.typography.labelLarge,
          textAlign = TextAlign.Center,
          modifier = Modifier.testTag(ArScreenTestTags.HINT),
      )
    }
  }
}

/** The sheet at the bottom of the AR view: what the step of [phase] is, and what to do in it. */
@Composable
private fun ArSheet(phase: ArPhase, modifier: Modifier) {
  Surface(
      shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
      color = MaterialTheme.colorScheme.surface,
      contentColor = MaterialTheme.colorScheme.onSurface,
      modifier = modifier.fillMaxWidth(),
  ) {
    Column(
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier =
            Modifier.windowInsetsPadding(
                    WindowInsets.safeDrawing.only(
                        WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal
                    )
                )
                .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 20.dp),
    ) {
      Box(
          Modifier.align(Alignment.CenterHorizontally)
              .padding(bottom = 12.dp)
              .size(width = 32.dp, height = 4.dp)
              .background(MaterialTheme.colorScheme.outlineVariant, CircleShape)
      )
      Text(
          stringResource(
              when (phase) {
                ArPhase.SCANNING -> R.string.ar_sheet_scanning_title
                ArPhase.PLANE_FOUND -> R.string.ar_sheet_found_title
                ArPhase.ANCHOR_PLACED -> R.string.ar_sheet_placed_title
              }
          ),
          style = MaterialTheme.typography.titleMedium,
          modifier =
              Modifier.testTag(ArScreenTestTags.SHEET_TITLE)
                  // Read out when it changes: the user is looking at the ground, not at the text.
                  .semantics { liveRegion = LiveRegionMode.Polite },
      )
      Text(
          stringResource(
              when (phase) {
                ArPhase.SCANNING -> R.string.ar_sheet_scanning_body
                ArPhase.PLANE_FOUND -> R.string.ar_sheet_found_body
                ArPhase.ANCHOR_PLACED -> R.string.ar_sheet_placed_body
              }
          ),
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.testTag(ArScreenTestTags.SHEET_BODY),
      )
    }
  }
}

/**
 * The message that covers the camera when the AR session could not start or stopped, on a plain
 * background. "Try again" calls [onRetry].
 */
@Composable
fun ArFailedMessage(onRetry: () -> Unit) {
  Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterVertically),
      modifier =
          Modifier.fillMaxSize()
              .background(MaterialTheme.colorScheme.background)
              // A tap on the message stops here, and does not go on to the camera under it.
              .pointerInput(Unit) { detectTapGestures {} }
              .safeDrawingPadding(),
  ) {
    ArEntryMessage(
        icon = Icons.Outlined.ErrorOutline,
        title = stringResource(R.string.ar_failed_title),
        body = stringResource(R.string.ar_failed_body),
        titleTag = ArScreenTestTags.FAILED_TITLE,
    )
    Button(
        onClick = onRetry,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.testTag(ArScreenTestTags.TRY_AGAIN),
    ) {
      Text(stringResource(R.string.ar_try_again))
    }
  }
}

private const val PREVIEW_TITLE = "Fête de l'Asso"

/** The view while the camera looks for the ground, over a stand-in for the camera. */
@Preview(showBackground = true, backgroundColor = 0xFF3A3A3A, showSystemUi = true)
@Composable
internal fun ArOverlayScanningPreview() {
  AppTheme { ArOverlay(ArUiState(ArPhase.SCANNING), PREVIEW_TITLE, onBack = {}) }
}

/** The view once the anchor is placed. */
@Preview(showBackground = true, backgroundColor = 0xFF3A3A3A, showSystemUi = true)
@Composable
internal fun ArOverlayPlacedPreview() {
  AppTheme { ArOverlay(ArUiState(ArPhase.ANCHOR_PLACED), PREVIEW_TITLE, onBack = {}) }
}

/** The message of a session that could not start, with the back arrow over it. */
@Preview(showBackground = true, showSystemUi = true)
@Composable
internal fun ArFailedPreview() {
  AppTheme {
    ArFailedMessage(onRetry = {})
    ArOverlay(ArUiState(failed = true), PREVIEW_TITLE, onBack = {})
  }
}
