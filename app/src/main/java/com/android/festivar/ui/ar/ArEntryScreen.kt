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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.GetApp
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import com.android.festivar.R
import com.android.festivar.model.ar.ArCoreSupport
import com.android.festivar.ui.components.FixedBottomBar
import com.android.festivar.ui.theme.AppTheme
import com.google.ar.core.ArCoreApk

/**
 * An answer to a permission request that comes back faster than this, in milliseconds, came from
 * the system and not from a person: no dialog was shown.
 */
private const val NO_DIALOG_ANSWER_MS = 1000L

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
 * The way into AR: checks that this phone can show AR and that the camera is granted, then shows
 * [ready]. It owns the [viewModel] and the camera permission dialog.
 *
 * "Allow camera" shows the system dialog. Once the camera was refused for good the system dialog no
 * longer shows, so the button reads "Open settings" and calls [onOpenSettings]. The camera is
 * checked again each time the screen comes back, for instance from the settings, and so is AR
 * itself after the install of Google Play Services for AR.
 *
 * @param onReady called once each time the state becomes [ArEntryUiState.Ready], and not again when
 *   the screen is rebuilt in that state, for instance after a rotation.
 * @param onNotNow called when the user declines the camera.
 * @param onOpenMap called when AR is not available and the user takes the map instead, or `null`
 *   when there is no map to offer.
 * @param onBack called by the back arrow.
 * @param ready what is shown once AR can start.
 * @param onOpenSettings opens the settings of the app, by default the system page of this app.
 * @param onInstall starts the install or the update of Google Play Services for AR, by default
 *   through the Play Store.
 */
@Composable
fun ArEntryRoute(
    onReady: () -> Unit,
    onNotNow: () -> Unit,
    onOpenMap: (() -> Unit)?,
    onBack: () -> Unit,
    ready: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    onOpenSettings: () -> Unit =
        LocalContext.current.let { context -> { context.openAppSettings() } },
    onInstall: () -> Unit = LocalActivity.current.let { activity -> { activity?.installArCore() } },
    viewModel: ArEntryViewModel = arEntryViewModel(),
) {
  val context = LocalContext.current
  val activity = LocalActivity.current
  val state by viewModel.uiState.collectAsStateWithLifecycle()
  // What the system said about a rationale when the request left, and when it left, to compare
  // with its answer.
  var rationaleBefore by rememberSaveable { mutableStateOf(false) }
  var askedAtMs by rememberSaveable { mutableLongStateOf(0L) }
  val request =
      rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        viewModel.onCameraAnswered(
            granted = granted,
            rationaleBefore = rationaleBefore,
            rationaleAfter = activity.showsCameraRationale(),
            answeredAtOnce = SystemClock.elapsedRealtime() - askedAtMs < NO_DIALOG_ANSWER_MS,
        )
      }
  LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
    viewModel.onCameraChecked(context.hasCamera())
    // Back from the Play Store: the AR services may be there now.
    if (viewModel.uiState.value == ArEntryUiState.NeedsInstall) viewModel.retry()
  }
  val isReady = state == ArEntryUiState.Ready
  // Saved so that a rotation, which keeps the ViewModel in Ready, does not call onReady again
  var readyAnnounced by rememberSaveable { mutableStateOf(false) }
  LaunchedEffect(isReady) {
    if (isReady && !readyAnnounced) onReady()
    readyAnnounced = isReady
  }

  if (isReady) {
    ready()
  } else {
    ArEntryContent(
        state = state,
        onAllowCamera = {
          if ((state as? ArEntryUiState.NeedsCamera)?.refusedForGood == true) {
            onOpenSettings()
          } else {
            rationaleBefore = activity.showsCameraRationale()
            askedAtMs = SystemClock.elapsedRealtime()
            request.launch(Manifest.permission.CAMERA)
          }
        },
        onInstall = {
          onInstall()
          // The Play Store does not always open, for instance when the services are there after
          // all: the check runs now as well as when the screen comes back.
          viewModel.retry()
        },
        onNotNow = onNotNow,
        onOpenMap = onOpenMap,
        onTryAgain = viewModel::retry,
        onBack = onBack,
        modifier = modifier,
    )
  }
}

@Composable
internal fun arEntryViewModel(): ArEntryViewModel {
  val context = LocalContext.current.applicationContext
  return viewModel { ArEntryViewModel(ArCoreSupport(context)) }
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
}

private fun Context.openAppSettings() =
    startActivity(
        Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", packageName, null),
        )
    )

/**
 * The screens on the way into AR, without logic: a quiet loader while [state] is
 * [ArEntryUiState.Checking], the install of the AR services for [ArEntryUiState.NeedsInstall], the
 * camera request ("Allow camera", or "Open settings" once refused for good, and "Not now") for
 * [ArEntryUiState.NeedsCamera], and a message for [ArEntryUiState.Unavailable]. When the check
 * could not tell, the message says so and adds "Try again", which calls [onTryAgain]. "Open the
 * map" is offered with that message when [onOpenMap] is not `null`. The back arrow calls [onBack]
 * on every screen. [ArEntryUiState.Ready] shows nothing, the route shows the AR content instead.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArEntryContent(
    state: ArEntryUiState,
    onAllowCamera: () -> Unit,
    onInstall: () -> Unit,
    onNotNow: () -> Unit,
    onOpenMap: (() -> Unit)?,
    onTryAgain: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
  Scaffold(
      modifier = modifier,
      containerColor = MaterialTheme.colorScheme.background,
      topBar = {
        TopAppBar(
            title = {},
            navigationIcon = {
              IconButton(onClick = onBack, modifier = Modifier.testTag(ArEntryTestTags.BACK)) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.ar_back),
                )
              }
            },
            colors =
                TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                ),
        )
      },
      bottomBar = {
        when (state) {
          is ArEntryUiState.NeedsCamera ->
              FixedBottomBar {
                Button(
                    onClick = onAllowCamera,
                    shape = MaterialTheme.shapes.medium,
                    modifier =
                        Modifier.fillMaxWidth().height(52.dp).testTag(ArEntryTestTags.ALLOW_CAMERA),
                ) {
                  Text(
                      stringResource(
                          if (state.refusedForGood) R.string.ar_open_settings
                          else R.string.ar_allow_camera
                      )
                  )
                }
                TextButton(
                    onClick = onNotNow,
                    modifier =
                        Modifier.fillMaxWidth().height(52.dp).testTag(ArEntryTestTags.NOT_NOW),
                ) {
                  Text(
                      stringResource(R.string.ar_not_now),
                      color = MaterialTheme.colorScheme.onSurface,
                  )
                }
              }
          ArEntryUiState.NeedsInstall ->
              FixedBottomBar {
                Button(
                    onClick = onInstall,
                    shape = MaterialTheme.shapes.medium,
                    modifier =
                        Modifier.fillMaxWidth().height(52.dp).testTag(ArEntryTestTags.INSTALL),
                ) {
                  Text(stringResource(R.string.ar_install_action))
                }
              }
          is ArEntryUiState.Unavailable ->
              if (state.canRetry || onOpenMap != null)
                  FixedBottomBar {
                    if (state.canRetry) {
                      Button(
                          onClick = onTryAgain,
                          shape = MaterialTheme.shapes.medium,
                          modifier =
                              Modifier.fillMaxWidth()
                                  .height(52.dp)
                                  .testTag(ArEntryTestTags.TRY_AGAIN),
                      ) {
                        Text(stringResource(R.string.ar_try_again))
                      }
                    }
                    if (onOpenMap != null) {
                      Button(
                          onClick = onOpenMap,
                          shape = MaterialTheme.shapes.medium,
                          colors =
                              ButtonDefaults.buttonColors(
                                  containerColor = MaterialTheme.colorScheme.inverseSurface,
                                  contentColor = MaterialTheme.colorScheme.inverseOnSurface,
                              ),
                          modifier =
                              Modifier.fillMaxWidth()
                                  .height(52.dp)
                                  .testTag(ArEntryTestTags.OPEN_MAP),
                      ) {
                        Text(stringResource(R.string.ar_open_map))
                      }
                    }
                  }
          else -> {}
        }
      },
  ) { padding ->
    Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
      when (state) {
        ArEntryUiState.Checking -> {
          val label = stringResource(R.string.ar_checking)
          CircularProgressIndicator(
              Modifier.testTag(ArEntryTestTags.CHECKING).semantics { contentDescription = label }
          )
        }
        ArEntryUiState.NeedsInstall ->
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
        ArEntryUiState.Ready -> {}
      }
    }
  }
}

/** A round [icon], a [title] tagged [titleTag] and a [body], centred. */
@Composable
internal fun ArEntryMessage(icon: ImageVector, title: String, body: String, titleTag: String) {
  Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(16.dp),
      modifier = Modifier.padding(horizontal = 32.dp),
  ) {
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            Modifier.size(88.dp)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh, CircleShape),
    ) {
      Icon(
          icon,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.onSurface,
          modifier = Modifier.size(36.dp),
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

/** The camera request, as in the first AR frame of the S6 design. */
@Preview(showBackground = true, showSystemUi = true)
@Composable
internal fun ArEntryCameraPreview() {
  AppTheme {
    ArEntryContent(ArEntryUiState.NeedsCamera(refusedForGood = false), {}, {}, {}, {}, {}, {})
  }
}

/** The message of a phone without AR, as in the second AR frame of the S6 design. */
@Preview(showBackground = true, showSystemUi = true)
@Composable
internal fun ArEntryUnavailablePreview() {
  AppTheme {
    ArEntryContent(ArEntryUiState.Unavailable(canRetry = false), {}, {}, {}, null, {}, {})
  }
}
