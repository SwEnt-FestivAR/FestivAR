// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.components.map

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.android.festivar.R
import com.android.festivar.ui.components.layout.FixedBottomBar
import com.android.festivar.ui.components.states.EmptyState
import com.android.festivar.ui.theme.AppTheme

/** The corner radius of the retry button. */
private val RetryButtonCornerRadius = 12.dp

/** The height of the retry button. */
private val RetryButtonHeight = 52.dp

/** Test tags of the screens shown by a full-screen map that has no map to show. */
object MapStateScreenTestTags {
  const val LOADING = "map_state_loading"
  const val ERROR = "map_state_error"
  const val RETRY = "map_state_retry"
  const val BACK_BUTTON = "map_state_back_button"
}

/**
 * The screen of a full-screen map whose subject is still loading: a spinner under the [title] and a
 * back button.
 *
 * @param title Shown in the top bar, for example "Event map".
 * @param onBack Called when the user taps the back button.
 */
@Composable
fun MapLoadingScreen(title: String, onBack: () -> Unit, modifier: Modifier = Modifier) {
  MapStateScaffold(title, onBack, modifier) {
    CircularProgressIndicator(
        Modifier.testTag(MapStateScreenTestTags.LOADING),
        color = MaterialTheme.colorScheme.onSurface,
    )
  }
}

/**
 * The screen of a full-screen map with nothing to show: the [message] and the [hint] under the
 * [title], with a retry button at the bottom of the screen and a back button.
 *
 * @param title Shown in the top bar, for example "Event map".
 * @param message Says what went wrong.
 * @param hint Says what the user can do about it.
 * @param onBack Called when the user taps the back button.
 * @param onRetry Called when the user taps the retry button.
 */
@Composable
fun MapErrorScreen(
    title: String,
    message: String,
    hint: String,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
  MapStateScaffold(
      title,
      onBack,
      modifier,
      bottomBar = {
        FixedBottomBar {
          Button(
              onClick = onRetry,
              shape = RoundedCornerShape(RetryButtonCornerRadius),
              modifier =
                  Modifier.fillMaxWidth()
                      .height(RetryButtonHeight)
                      .testTag(MapStateScreenTestTags.RETRY),
          ) {
            Text(stringResource(R.string.action_retry))
          }
        }
      },
  ) {
    EmptyState(
        icon = R.drawable.ic_map,
        title = message,
        subtitle = hint,
        modifier = Modifier.testTag(MapStateScreenTestTags.ERROR),
    )
  }
}

/**
 * The screen of a map that is not there: the [title] and the back button around a [body], with an
 * optional [bottomBar].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MapStateScaffold(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier,
    bottomBar: @Composable () -> Unit = {},
    body: @Composable () -> Unit,
) {
  Scaffold(
      modifier = modifier,
      containerColor = MaterialTheme.colorScheme.background,
      topBar = {
        TopAppBar(
            title = {
              Text(
                  text = title,
                  style = MaterialTheme.typography.titleLarge,
                  fontWeight = FontWeight.Bold,
              )
            },
            navigationIcon = {
              IconButton(
                  onClick = onBack,
                  modifier = Modifier.testTag(MapStateScreenTestTags.BACK_BUTTON),
              ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.full_screen_map_back),
                )
              }
            },
            colors =
                TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
        )
      },
      bottomBar = bottomBar,
  ) { padding ->
    Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { body() }
  }
}

@Preview(showBackground = true)
@Composable
internal fun MapLoadingScreenPreview() {
  AppTheme { MapLoadingScreen(title = "Event map", onBack = {}) }
}

@Preview(showBackground = true)
@Composable
internal fun MapErrorScreenPreview() {
  AppTheme {
    MapErrorScreen(
        title = "Event map",
        message = "The map couldn't be loaded.",
        hint = "Check your connection, then try again.",
        onBack = {},
        onRetry = {},
    )
  }
}
