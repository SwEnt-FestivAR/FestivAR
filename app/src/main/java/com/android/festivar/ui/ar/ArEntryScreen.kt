// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.ar

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.GetApp
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.android.festivar.R
import com.android.festivar.model.ar.ArSupportProvider
import com.android.festivar.model.event.EventsRepository
import com.android.festivar.ui.components.layout.FestivarBackButton
import com.android.festivar.ui.components.layout.FixedBottomBar
import com.android.festivar.ui.theme.AppTheme
import com.google.ar.core.ArCoreApk

/**
 * An answer to a permission request that comes back faster than this, in milliseconds, came from
 * the system and not from a person: no dialog was shown. A second is a margin and not a measure:
 * the system answers by itself without waiting for anyone, and a dialog has to open and be read.
 * Only a dialog dismissed faster than this is misread, as a refusal for good.
 */
private const val NO_DIALOG_ANSWER_MS = 1000L

/** The height of every button of the way into AR. */
private val BUTTON_HEIGHT = 52.dp

/** The space between the icon, the title and the body of a message. */
private val MessageSpacing = 16.dp

/** The space on each side of a message. */
private val MessageHorizontalPadding = 32.dp

/** The size of the round background of a message's icon. */
private val MessageIconBackgroundSize = 88.dp

/** The size of a message's icon. */
private val MessageIconSize = 36.dp

/** Test tags of the way into AR. */
object ArEntryTestTags {
  const val BACK = "arEntryBack"
  const val PERMISSION_TITLE = "arEntryPermissionTitle"
  const val ALLOW_CAMERA = "arEntryAllowCamera"
  const val NOT_NOW = "arEntryNotNow"
  const val INSTALL_TITLE = "arEntryInstallTitle"
  const val INSTALL = "arEntryInstall"
  const val UNAVAILABLE_TITLE = "arEntryUnavailableTitle"
  const val OPEN_MAP = "arEntryOpenMap"
  const val TRY_AGAIN = "arEntryTryAgain"
  const val CHECKING = "arEntryChecking"
}

/**
 * The way into AR: checks that the role of the user lets them see AR, that this phone can show AR
 * and that the camera is granted, then shows [ready]. It owns the camera permission dialog. A user
 * whose role does not let them see AR is sent back through [onBack], at once or as soon as a check
 * finds it, the AR view included.
 *
 * "Allow camera" shows the system dialog. Once the camera was refused for good the system dialog no
 * longer shows, so the button reads "Open settings" and calls [onOpenSettings]. The camera is
 * checked again each time the screen comes back, for instance from the settings, and so is AR
 * itself after the install of Google Play Services for AR.
 *
 * @param onNotNow called when the user declines the camera.
 * @param onOpenMap called when AR is not available and the user takes the map instead, or `null`
 *   when there is no map to offer.
 * @param onBack called by the back arrow.
 * @param ready what is shown once AR can start.
 * @param viewModel the state of the checks, by [arEntryViewModel] in the app.
 * @param onOpenSettings opens the settings of the app, by default the system page of this app.
 * @param onInstall starts the install or the update of Google Play Services for AR, by default
 *   through the Play Store.
 */
@Composable
fun ArEntryRoute(
    onNotNow: () -> Unit,
    onOpenMap: (() -> Unit)?,
    onBack: () -> Unit,
    ready: @Composable () -> Unit,
    viewModel: ArEntryViewModel,
    modifier: Modifier = Modifier,
    onOpenSettings: () -> Unit =
        LocalContext.current.let { context -> { context.openAppSettings() } },
    onInstall: () -> Unit = LocalActivity.current.let { activity -> { activity?.installArCore() } },
) {
  val context = LocalContext.current
  val activity = LocalActivity.current
  val state by viewModel.uiState.collectAsStateWithLifecycle()
  // Android never says "refused for good": the view model works it out from two facts that only
  // exist when the camera request leaves, kept here until its answer comes back.
  // rationaleBefore: what shouldShowRequestPermissionRationale said at that moment. A rationale
  // is the explanation of why the app wants the camera, and the system recommends showing one
  // only between a first refusal and the refusal for good. askedAtMs: when the request left,
  // since an answer in under a second means that no dialog was shown. Both are set by "Allow
  // camera" and read once, in the callback of the request below. They are saved because the
  // system dialog is another activity: this one can be rebuilt while it shows.
  var rationaleBefore by rememberSaveable { mutableStateOf(false) }
  var askedAtMs by rememberSaveable { mutableLongStateOf(0L) }
  // Whether a camera request is out with no answer yet. A second tap before the system dialog
  // covers the screen must not ask again: the system answers a second request at once as
  // cancelled, and its time would replace the time of the first, so that a dialog the user read
  // would pass for a refusal with no dialog.
  var asking by rememberSaveable { mutableStateOf(false) }
  val request =
      rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        asking = false
        viewModel.onCameraAnswered(
            granted = granted,
            rationaleBefore = rationaleBefore,
            rationaleAfter = activity.showsCameraRationale(),
            answeredAtOnce = SystemClock.elapsedRealtime() - askedAtMs < NO_DIALOG_ANSWER_MS,
        )
      }
  LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
    // The system dialog is gone when the screen is back. Should its answer never come, the
    // button must not stay dead.
    asking = false
    viewModel.onCameraChecked(context.hasCamera())
    // The role may have been lowered while the screen was away, the AR view included.
    viewModel.checkRole()
    // Back from the Play Store: the AR services may be there now.
    if (viewModel.uiState.value is ArEntryUiState.NeedsInstall) viewModel.retry()
  }
  // A user whose role does not let them see AR gets no message: the screen goes back.
  val refused = state is ArEntryUiState.Refused
  LaunchedEffect(refused) { if (refused) onBack() }
  if (state is ArEntryUiState.Ready) {
    // What the caller shows once AR can start: the AR screen itself.
    ready()
  } else {
    ArEntryContent(
        state = state,
        actions =
            ArEntryActions(
                onAllowCamera = {
                  if ((state as? ArEntryUiState.NeedsCamera)?.refusedForGood == true) {
                    onOpenSettings()
                  } else if (!asking) {
                    asking = true
                    rationaleBefore = activity.showsCameraRationale()
                    askedAtMs = SystemClock.elapsedRealtime()
                    request.launch(Manifest.permission.CAMERA)
                  }
                },
                onInstall = {
                  onInstall()
                  // retry() runs the availability check again. onInstall returns as soon as the
                  // Play Store is asked for, so this check runs before the user is back. It is
                  // there because the Play Store does not always open, for instance when the
                  // services turn out to be there: without this check the screen would then
                  // stay on "Install or update" for good. The check also runs when the screen
                  // comes back from the Play Store, in ON_RESUME above.
                  viewModel.retry()
                },
                onNotNow = onNotNow,
                onOpenMap = onOpenMap,
                onTryAgain = viewModel::retry,
                onBack = onBack,
            ),
        modifier = modifier,
    )
  }
}

/**
 * The [ArEntryViewModel] of the AR view of [eventId] for [userId], kept by the screen's owner, with
 * the AR support of this phone and the role read from [eventsRepository].
 */
@Composable
internal fun arEntryViewModel(
    eventId: String,
    userId: String,
    eventsRepository: EventsRepository,
): ArEntryViewModel {
  val context = LocalContext.current.applicationContext
  return viewModel(factory = arEntryViewModelFactory(eventId, userId, eventsRepository, context))
}

/**
 * What builds the view model of [arEntryViewModel], with the AR support of [context]. It is outside
 * the composable so that its lambda is a plain one, not one Compose remembers.
 */
private fun arEntryViewModelFactory(
    eventId: String,
    userId: String,
    eventsRepository: EventsRepository,
    context: Context,
) = viewModelFactory {
  initializer { ArEntryViewModel(ArSupportProvider.of(context), eventId, userId, eventsRepository) }
}

private fun Context.hasCamera() =
    ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) ==
        PackageManager.PERMISSION_GRANTED

private fun Activity?.showsCameraRationale() =
    this != null &&
        ActivityCompat.shouldShowRequestPermissionRationale(this, Manifest.permission.CAMERA)

/**
 * Asks the Play Store for Google Play Services for AR. The answer is not read here: the route
 * checks AR again right after, and when the screen comes back. A refusal, or a phone that turns out
 * not to support AR, throws, and that check says which it is.
 */
private fun Activity.installArCore() {
  runCatching { ArCoreApk.getInstance().requestInstall(this, true) }
      .onFailure { Log.w("ArEntryScreen", "The install of the AR services could not start", it) }
}

private fun Context.openAppSettings() =
    startActivity(
        Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", packageName, null),
        )
    )

/**
 * What the user can do on the screens of the way into AR. Lets [ArEntryContent] stay stateless.
 *
 * @property onAllowCamera called by "Allow camera", which reads "Open settings" once the camera was
 *   refused for good.
 * @property onInstall called by "Install or update".
 * @property onNotNow called when the user declines the camera.
 * @property onOpenMap called by "Open the map", or `null` when there is no map to offer.
 * @property onTryAgain called by "Retry" when the check could not tell.
 * @property onBack called by the back arrow of every screen.
 */
class ArEntryActions(
    val onAllowCamera: () -> Unit = {},
    val onInstall: () -> Unit = {},
    val onNotNow: () -> Unit = {},
    val onOpenMap: (() -> Unit)? = null,
    val onTryAgain: () -> Unit = {},
    val onBack: () -> Unit = {},
)

/**
 * The screens on the way into AR, without logic: a quiet loader while [state] is
 * [ArEntryUiState.Checking], the install of the AR services for [ArEntryUiState.NeedsInstall], the
 * camera request for [ArEntryUiState.NeedsCamera], and a message for [ArEntryUiState.Unavailable],
 * which says so when the check could not tell. Each has its buttons at the bottom, and the back
 * arrow is on every screen. [ArEntryUiState.Ready] shows nothing, the route shows the AR content
 * instead, and neither does [ArEntryUiState.Refused], which the route leaves.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArEntryContent(
    state: ArEntryUiState,
    actions: ArEntryActions,
    modifier: Modifier = Modifier,
) {
  Scaffold(
      modifier = modifier,
      containerColor = MaterialTheme.colorScheme.background,
      topBar = {
        TopAppBar(
            title = {},
            navigationIcon = {
              FestivarBackButton(
                  onBack = actions.onBack,
                  contentDescription = stringResource(R.string.ar_back),
                  modifier = Modifier.testTag(ArEntryTestTags.BACK),
              )
            },
            colors =
                TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                ),
        )
      },
      bottomBar = {
        when (state) {
          is ArEntryUiState.NeedsInstall -> ArNeedsInstallBottomBar(onInstall = actions.onInstall)
          is ArEntryUiState.NeedsCamera ->
              ArNeedsCameraBottomBar(
                  refusedForGood = state.refusedForGood,
                  onAllowCamera = actions.onAllowCamera,
                  onNotNow = actions.onNotNow,
              )
          is ArEntryUiState.Unavailable ->
              ArUnavailableBottomBar(
                  canRetry = state.canRetry,
                  onTryAgain = actions.onTryAgain,
                  onOpenMap = actions.onOpenMap,
              )
          else -> Unit
        }
      },
  ) { padding ->
    Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
      when (state) {
        is ArEntryUiState.Checking -> {
          val label = stringResource(R.string.ar_checking)
          CircularProgressIndicator(
              Modifier.testTag(ArEntryTestTags.CHECKING).semantics { contentDescription = label }
          )
        }
        is ArEntryUiState.NeedsInstall ->
            ArEntryMessage(
                icon = Icons.Outlined.GetApp,
                title = stringResource(R.string.ar_install_title),
                body = stringResource(R.string.ar_install_body),
                titleTag = ArEntryTestTags.INSTALL_TITLE,
            )
        is ArEntryUiState.NeedsCamera ->
            ArEntryMessage(
                icon = Icons.Outlined.PhotoCamera,
                title = stringResource(R.string.ar_camera_title),
                body =
                    stringResource(
                        if (state.refusedForGood) R.string.ar_camera_settings_body
                        else R.string.ar_camera_body
                    ),
                titleTag = ArEntryTestTags.PERMISSION_TITLE,
            )
        is ArEntryUiState.Unavailable ->
            if (state.canRetry) {
              ArEntryMessage(
                  icon = Icons.Outlined.CloudOff,
                  title = stringResource(R.string.ar_unknown_title),
                  body = stringResource(R.string.ar_unknown_body),
                  titleTag = ArEntryTestTags.UNAVAILABLE_TITLE,
              )
            } else {
              ArEntryMessage(
                  icon = Icons.Outlined.VisibilityOff,
                  title = stringResource(R.string.ar_unavailable_title),
                  body = stringResource(R.string.ar_unavailable_body),
                  titleTag = ArEntryTestTags.UNAVAILABLE_TITLE,
              )
            }
        // Ready: the route shows the AR content in place of this screen.
        else -> Unit
      }
    }
  }
}

/** The button of a phone that lacks Google Play Services for AR: "Install or update". */
@Composable
private fun ArNeedsInstallBottomBar(onInstall: () -> Unit) {
  FixedBottomBar {
    ArEntryButton(
        text = stringResource(R.string.ar_install_action),
        tag = ArEntryTestTags.INSTALL,
        onClick = onInstall,
        colors = ButtonDefaults.buttonColors(),
    )
  }
}

/**
 * The buttons of the camera request: "Allow camera", which reads "Open settings" once the camera
 * was [refusedForGood], and "Not now".
 */
@Composable
private fun ArNeedsCameraBottomBar(
    refusedForGood: Boolean,
    onAllowCamera: () -> Unit,
    onNotNow: () -> Unit,
) {
  FixedBottomBar {
    ArEntryButton(
        text =
            stringResource(
                if (refusedForGood) R.string.ar_open_settings else R.string.ar_allow_camera
            ),
        tag = ArEntryTestTags.ALLOW_CAMERA,
        onClick = onAllowCamera,
        colors = ButtonDefaults.buttonColors(),
    )
    TextButton(
        onClick = onNotNow,
        modifier = Modifier.fillMaxWidth().height(BUTTON_HEIGHT).testTag(ArEntryTestTags.NOT_NOW),
    ) {
      Text(stringResource(R.string.ar_not_now), color = MaterialTheme.colorScheme.onSurface)
    }
  }
}

/**
 * The buttons under the message that AR cannot be shown: "Retry" when the check could not tell
 * ([canRetry]), and "Open the map" when [onOpenMap] is not `null`. No bar at all with neither.
 */
@Composable
private fun ArUnavailableBottomBar(
    canRetry: Boolean,
    onTryAgain: () -> Unit,
    onOpenMap: (() -> Unit)?,
) {
  if (!canRetry && onOpenMap == null) return
  FixedBottomBar {
    if (canRetry) {
      ArEntryButton(
          text = stringResource(R.string.action_retry),
          tag = ArEntryTestTags.TRY_AGAIN,
          onClick = onTryAgain,
          colors = ButtonDefaults.buttonColors(),
      )
    }
    if (onOpenMap != null) {
      ArEntryButton(
          text = stringResource(R.string.ar_open_map),
          tag = ArEntryTestTags.OPEN_MAP,
          onClick = onOpenMap,
          colors =
              ButtonDefaults.buttonColors(
                  containerColor = MaterialTheme.colorScheme.inverseSurface,
                  contentColor = MaterialTheme.colorScheme.inverseOnSurface,
              ),
      )
    }
  }
}

/** A filled button of the way into AR, as wide as the screen, in [colors] and tagged [tag]. */
@Composable
private fun ArEntryButton(
    text: String,
    tag: String,
    onClick: () -> Unit,
    colors: ButtonColors,
) {
  Button(
      onClick = onClick,
      shape = MaterialTheme.shapes.medium,
      colors = colors,
      modifier = Modifier.fillMaxWidth().height(BUTTON_HEIGHT).testTag(tag),
  ) {
    Text(text)
  }
}

/** A round [icon], a [title] tagged [titleTag] and a [body], centred. */
@Composable
internal fun ArEntryMessage(icon: ImageVector, title: String, body: String, titleTag: String) {
  Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(MessageSpacing),
      modifier = Modifier.padding(horizontal = MessageHorizontalPadding),
  ) {
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            Modifier.size(MessageIconBackgroundSize)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh, CircleShape),
    ) {
      Icon(
          icon,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.onSurface,
          modifier = Modifier.size(MessageIconSize),
      )
    }
    Text(
        title,
        style = MaterialTheme.typography.titleLarge,
        color = MaterialTheme.colorScheme.onSurface,
        textAlign = TextAlign.Center,
        modifier = Modifier.testTag(titleTag).semantics { heading() },
    )
    Text(
        body,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
    )
  }
}

/** The loader shown while the phone is checked, as the Figma frame "AR, checking". */
@Preview(showBackground = true, showSystemUi = true)
@Composable
internal fun ArEntryCheckingPreview() {
  AppTheme { ArEntryContent(ArEntryUiState.Checking, ArEntryActions()) }
}

/** The install of the AR services, as the Figma frame "AR, install the AR services". */
@Preview(showBackground = true, showSystemUi = true)
@Composable
internal fun ArEntryInstallPreview() {
  AppTheme { ArEntryContent(ArEntryUiState.NeedsInstall, ArEntryActions()) }
}

/** The camera request, as the Figma frame "AR, camera permission". */
@Preview(showBackground = true, showSystemUi = true)
@Composable
internal fun ArEntryCameraPreview() {
  AppTheme { ArEntryContent(ArEntryUiState.NeedsCamera(refusedForGood = false), ArEntryActions()) }
}

/** A phone without AR and no map to offer: the message alone, with no button. */
@Preview(showBackground = true, showSystemUi = true)
@Composable
internal fun ArEntryUnavailableCannotRetryPreview() {
  AppTheme { ArEntryContent(ArEntryUiState.Unavailable(canRetry = false), ArEntryActions()) }
}

/** A check that could not tell and no map to offer, as the Figma frame "AR, could not check". */
@Preview(showBackground = true, showSystemUi = true)
@Composable
internal fun ArEntryUnavailableCanRetryPreview() {
  AppTheme { ArEntryContent(ArEntryUiState.Unavailable(canRetry = true), ArEntryActions()) }
}

/** A phone without AR with the map offered, as the Figma frame "AR, not available". */
@Preview(showBackground = true, showSystemUi = true)
@Composable
internal fun ArEntryUnavailableCanOpenMapPreview() {
  AppTheme {
    ArEntryContent(ArEntryUiState.Unavailable(canRetry = false), ArEntryActions(onOpenMap = {}))
  }
}

/** A check that could not tell with the map offered: "Retry" above "Open the map". */
@Preview(showBackground = true, showSystemUi = true)
@Composable
internal fun ArEntryUnavailableCanOpenMapAndRetryPreview() {
  AppTheme {
    ArEntryContent(ArEntryUiState.Unavailable(canRetry = true), ArEntryActions(onOpenMap = {}))
  }
}
