// Co-authored-by: Claude Fable 5.2 <noreply@anthropic.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: OpenAI Codex <noreply@openai.com>
package com.android.festivar.ui.ar

import android.content.Context
import android.content.pm.ActivityInfo
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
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
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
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
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.android.festivar.R
import com.android.festivar.model.ar.CompassHeadingSource
import com.android.festivar.model.ar.magneticDeclinationDegrees
import com.android.festivar.model.datarepository.DataRepository
import com.android.festivar.ui.components.RetryButton
import com.android.festivar.ui.components.layout.FestivarBackButton
import com.android.festivar.ui.theme.AppTheme

/** The space on each side of what sits at the top of the camera. */
private val OverlayHorizontalPadding = 12.dp

/** The space above and below what sits at the top of the camera. */
private val OverlayVerticalPadding = 8.dp

/** The size of the back button. */
private val BackButtonSize = 48.dp

/** The space on each side of the scanning hint. */
private val ScanningHintHorizontalMargin = 24.dp

/** The space between the back button and the title pill. */
private val TitlePillStartMargin = 12.dp

/** The space between the items inside a pill. */
private val PillContentSpacing = 8.dp

/** The space before the title, inside the title pill. */
private val TitlePillStartPadding = 16.dp

/** The space after the state pill, inside the title pill. */
private val TitlePillEndPadding = 8.dp

/** The space above and below the content of the title pill. */
private val TitlePillVerticalPadding = 8.dp

/** The space on each side of the text of the state pill. */
private val StatePillHorizontalPadding = 10.dp

/** The space above and below the text of the state pill. */
private val StatePillVerticalPadding = 6.dp

/** The space on each side of the content of the scanning hint. */
private val ScanningHintHorizontalPadding = 16.dp

/** The space above and below the content of the scanning hint. */
private val ScanningHintVerticalPadding = 12.dp

/** The size of the icon of the scanning hint. */
private val ScanningHintIconSize = 18.dp

/** The radius of the top corners of the sheet. */
private val SheetCornerRadius = 28.dp

/** The space between the items of the sheet. */
private val SheetSpacing = 4.dp

/** The space on each side of the content of the sheet. */
private val SheetHorizontalPadding = 20.dp

/** The space above the content of the sheet. */
private val SheetTopPadding = 12.dp

/** The space below the content of the sheet. */
private val SheetBottomPadding = 20.dp

/** The space below the handle of the sheet. */
private val SheetHandleBottomPadding = 12.dp

/** The width of the handle of the sheet. */
private val SheetHandleWidth = 32.dp

/** The height of the handle of the sheet. */
private val SheetHandleHeight = 4.dp

/** The space between the parts of the failure message. */
private val FailedMessageSpacing = 24.dp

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

/**
 * AR from the first tap to the camera: [ArEntryRoute] checks the role of the user, the phone and
 * the camera permission, then [ArScreen] takes over. When the AR view fails, "Retry" goes through
 * the checks again, so that AR services removed meanwhile, or a camera taken back, get their own
 * screen.
 *
 * @param eventId the event whose objects are drawn around the anchor.
 * @param userId the signed-in user, whose role in the event decides whether they may edit them.
 * @param dataRepository the app's data, where the event and its objects are read and written.
 * @param title what the AR view is of, shown at its top: the name of the event.
 * @param onBack called by the back arrow of every screen, and by "Not now" on the camera request.
 * @param onOpenMap called when AR is not available and the user takes the map instead, or `null`
 *   when there is no map to offer.
 * @param modifier applied to the screens of the checks and to the AR screen.
 * @param entry the checks before AR, by default the role of [userId] in [eventId] and the ones of
 *   this phone.
 * @param viewModel the state of the AR view, by default the one of the route's owner, with the
 *   compass of this phone.
 * @param camera the camera view of [ArScreen], by default [ArCamera].
 */
@Composable
fun ArRoute(
    eventId: String,
    userId: String,
    dataRepository: DataRepository,
    title: String,
    onBack: () -> Unit,
    onOpenMap: (() -> Unit)?,
    modifier: Modifier = Modifier,
    entry: ArEntryViewModel = arEntryViewModel(eventId, userId, dataRepository.eventsRepository),
    viewModel: ArViewModel = arViewModel(eventId, userId, dataRepository),
    camera: @Composable (ArViewModel) -> Unit = { ArCamera(it) },
) {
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
              viewModel = viewModel,
              modifier = modifier,
              camera = camera,
          )
        }
      },
      modifier = modifier,
      viewModel = entry,
  )
}

/**
 * The [ArViewModel] of the AR view of [eventId] for [userId], kept by the screen's owner, with the
 * compass of this phone corrected by the declination at the place of the event.
 */
@Composable
internal fun arViewModel(
    eventId: String,
    userId: String,
    dataRepository: DataRepository,
): ArViewModel {
  val context = LocalContext.current.applicationContext
  val factory = arViewModelFactory(eventId, userId, dataRepository, context)
  return viewModel(factory = factory)
}

/**
 * What builds the view model of [arViewModel], with the compass of [context]. It is outside the
 * composable so that its lambda is a plain one, not one Compose remembers.
 */
private fun arViewModelFactory(
    eventId: String,
    userId: String,
    dataRepository: DataRepository,
    context: Context,
) = viewModelFactory {
  initializer {
    ArViewModel(
        eventId,
        userId,
        dataRepository,
        CompassHeadingSource(context),
        ::magneticDeclinationDegrees,
    )
  }
}

/**
 * The AR screen: the camera with the ground it detects, a hint that tells the user what to do next,
 * an anchor placed where the user taps the ground, and the objects of the event around it, with the
 * controls of [ArLayoutOverlay]. The anchor moves only when the user asks to realign it.
 *
 * It expects a phone that can show AR with the camera granted, which is what [ArEntryRoute] checks.
 * A session that still cannot run, or that stops, shows [ArFailedMessage] over the camera.
 *
 * The orientation of the screen is locked while it is shown, and given back when it leaves: a
 * rotation would build the activity anew, and the AR session and its anchor with it.
 *
 * @param title what the AR view is of, shown at its top: the name of the event.
 * @param onBack called by the back arrow.
 * @param onCheckAgain called by "Retry" after a failure. It is expected to check the phone again
 *   and to show this screen anew if AR can start, which is what [ArRoute] does.
 * @param viewModel holds the step and the failure of the AR session, and the objects around the
 *   anchor.
 * @param modifier applied to the whole screen.
 * @param camera the camera view, which tells [viewModel] what the AR session saw. It is [ArCamera]
 *   by default, and a parameter so that a test can put a stand-in there.
 */
@Composable
fun ArScreen(
    title: String,
    onBack: () -> Unit,
    onCheckAgain: () -> Unit,
    viewModel: ArViewModel,
    modifier: Modifier = Modifier,
    camera: @Composable (ArViewModel) -> Unit = { ArCamera(it) },
) {
  val activity = LocalActivity.current
  DisposableEffect(activity) {
    val previous = activity?.requestedOrientation
    activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LOCKED
    onDispose { previous?.let { activity.requestedOrientation = it } }
  }
  val state by viewModel.uiState.collectAsStateWithLifecycle()
  val actions =
      remember(viewModel) {
        ArLayoutActions(
            onKindToggled = viewModel::onKindToggled,
            onAddRequested = viewModel::onAddRequested,
            onAddCancelled = viewModel::onAddCancelled,
            onDeleteSelected = viewModel::onDeleteSelected,
            onAnchorReferenceChosen = viewModel::onAnchorReferenceChosen,
            onHeadingNudged = viewModel::onHeadingNudged,
            onRealignRequested = viewModel::onRealignRequested,
            onRealignCancelled = viewModel::onRealignCancelled,
            onChangeShown = viewModel::onChangeShown,
            areas =
                ArAreaActions(
                    onAreaChosen = viewModel::onAreaChosen,
                    onAreaCreated = viewModel::onAreaCreated,
                    onAreaRenamed = viewModel::onAreaRenamed,
                    onAreaDeleted = viewModel::onAreaDeleted,
                    onAreaRemovedShown = viewModel::onAreaRemovedShown,
                ),
        )
      }
  ArScreenContent(
      state = state,
      title = title,
      onBack = onBack,
      onRetry = {
        viewModel.onRetry()
        onCheckAgain()
      },
      actions = actions,
      modifier = modifier,
  ) {
    camera(viewModel)
  }
}

/**
 * What the AR screen stacks, without logic: the [camera], [ArFailedMessage] over it when [state]
 * failed, whose "Retry" calls [onRetry], and [ArOverlay] on top, with [title], a back arrow that
 * calls [onBack], and the controls of the layout, which call [actions]. The camera is a parameter
 * so that a test can put a stand-in there. An event that is gone gets [ArGoneMessage] there
 * instead, whose button leaves through [onBack].
 */
@Composable
fun ArScreenContent(
    state: ArUiState,
    title: String,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    actions: ArLayoutActions,
    modifier: Modifier = Modifier,
    camera: @Composable () -> Unit,
) {
  Box(modifier.fillMaxSize()) {
    camera()
    if (state.isGone) ArGoneMessage(onClose = onBack)
    else if (state.failed) ArFailedMessage(onRetry = onRetry)
    ArOverlay(state = state, title = title, onBack = onBack, actions = actions)
  }
}

/**
 * What is drawn over the camera, without logic, as the AR frames of the Figma: the back arrow,
 * which calls [onBack], a pill with [title] and the step of [state], a dark hint in the middle
 * while the ground is looked for, and a sheet at the bottom that says what to do next. Between the
 * top row and the sheet, [ArAreaPicker] says which area is shown and lets the user change it, also
 * while the ground is looked for, and [ArLayoutOverlay] draws the controls of the layout, which
 * call [actions]. Only the back arrow is left while the message of a failure has the screen.
 */
@Composable
fun ArOverlay(state: ArUiState, title: String, onBack: () -> Unit, actions: ArLayoutActions) {
  Column(Modifier.fillMaxSize()) {
    // Clear of the status bar and of a camera cutout, in portrait and in landscape.
    Row(
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            Modifier.fillMaxWidth()
                .windowInsetsPadding(
                    WindowInsets.safeDrawing.only(
                        WindowInsetsSides.Top + WindowInsetsSides.Horizontal
                    )
                )
                .padding(horizontal = OverlayHorizontalPadding, vertical = OverlayVerticalPadding),
    ) {
      // The shared back button, on a disc of the surface colour so it reads over the camera.
      Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surface) {
        FestivarBackButton(
            onBack = onBack,
            contentDescription = stringResource(R.string.ar_back),
            modifier = Modifier.size(BackButtonSize).testTag(ArScreenTestTags.BACK),
        )
      }
      if (state.showsHint) ArTitlePill(title = title, phase = state.phase)
    }
    if (state.showsHint) {
      ArAreaPicker(state, actions.areas, Modifier.padding(horizontal = 12.dp))
    }
    // The top row and the sheet already keep clear of the system bars above and below: the
    // controls between them must not leave that room a second time.
    Box(
        Modifier.weight(1f)
            .fillMaxWidth()
            .consumeWindowInsets(WindowInsets.safeDrawing.only(WindowInsetsSides.Vertical))
    ) {
      if (state.showsHint && state.phase == ArPhase.SCANNING) {
        state.trackingProblem?.let { problem ->
          Box(
              Modifier.align(Alignment.TopCenter)
                  .padding(
                      horizontal = OverlayHorizontalPadding,
                      vertical = OverlayVerticalPadding,
                  )
          ) {
            ArTrackingNotice(problem)
          }
        }
        ArScanningHint(
            Modifier.align(Alignment.Center).padding(horizontal = ScanningHintHorizontalMargin)
        )
      } else if (state.showsHint) {
        ArLayoutOverlay(state, actions)
      }
    }
    if (state.showsHint) ArSheet(phase = state.phase)
  }
}

/** The pill at the top of the AR view: [title], cut when too long, and the step of [phase]. */
@Composable
private fun ArTitlePill(title: String, phase: ArPhase) {
  Surface(
      shape = CircleShape,
      color = MaterialTheme.colorScheme.surface,
      contentColor = MaterialTheme.colorScheme.onSurface,
      modifier =
          Modifier.padding(start = TitlePillStartMargin).testTag(ArScreenTestTags.TITLE_PILL),
  ) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(PillContentSpacing),
        modifier =
            Modifier.padding(
                start = TitlePillStartPadding,
                end = TitlePillEndPadding,
                top = TitlePillVerticalPadding,
                bottom = TitlePillVerticalPadding,
            ),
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
                Modifier.padding(
                        horizontal = StatePillHorizontalPadding,
                        vertical = StatePillVerticalPadding,
                    )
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
        horizontalArrangement = Arrangement.spacedBy(PillContentSpacing),
        modifier =
            Modifier.padding(
                horizontal = ScanningHintHorizontalPadding,
                vertical = ScanningHintVerticalPadding,
            ),
    ) {
      Icon(
          Icons.Outlined.Sync,
          contentDescription = null,
          modifier = Modifier.size(ScanningHintIconSize),
      )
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
private fun ArSheet(phase: ArPhase) {
  Surface(
      shape = RoundedCornerShape(topStart = SheetCornerRadius, topEnd = SheetCornerRadius),
      color = MaterialTheme.colorScheme.surface,
      contentColor = MaterialTheme.colorScheme.onSurface,
      modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
        verticalArrangement = Arrangement.spacedBy(SheetSpacing),
        modifier =
            Modifier.windowInsetsPadding(
                    WindowInsets.safeDrawing.only(
                        WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal
                    )
                )
                .padding(
                    start = SheetHorizontalPadding,
                    end = SheetHorizontalPadding,
                    top = SheetTopPadding,
                    bottom = SheetBottomPadding,
                ),
    ) {
      Box(
          Modifier.align(Alignment.CenterHorizontally)
              .padding(bottom = SheetHandleBottomPadding)
              .size(width = SheetHandleWidth, height = SheetHandleHeight)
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
 * background. "Retry" calls [onRetry].
 */
@Composable
fun ArFailedMessage(onRetry: () -> Unit) {
  Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(FailedMessageSpacing, Alignment.CenterVertically),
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
    RetryButton(onClick = onRetry, modifier = Modifier.testTag(ArScreenTestTags.TRY_AGAIN))
  }
}

private const val PREVIEW_TITLE = "Fête de l'Asso"

/** The view while the camera looks for the ground, over a stand-in for the camera. */
@Preview(showBackground = true, backgroundColor = 0xFF3A3A3A, showSystemUi = true)
@Composable
internal fun ArOverlayScanningPreview() {
  AppTheme {
    ArOverlay(ArUiState(ArPhase.SCANNING), PREVIEW_TITLE, onBack = {}, actions = PREVIEW_ACTIONS)
  }
}

/** The view once the anchor is placed. */
@Preview(showBackground = true, backgroundColor = 0xFF3A3A3A, showSystemUi = true)
@Composable
internal fun ArOverlayPlacedPreview() {
  AppTheme {
    ArOverlay(
        ArUiState(ArPhase.ANCHOR_PLACED),
        PREVIEW_TITLE,
        onBack = {},
        actions = PREVIEW_ACTIONS,
    )
  }
}

/** The message of a session that could not start, with the back arrow over it. */
@Preview(showBackground = true, showSystemUi = true)
@Composable
internal fun ArFailedPreview() {
  AppTheme {
    ArFailedMessage(onRetry = {})
    ArOverlay(ArUiState(failed = true), PREVIEW_TITLE, onBack = {}, actions = PREVIEW_ACTIONS)
  }
}
