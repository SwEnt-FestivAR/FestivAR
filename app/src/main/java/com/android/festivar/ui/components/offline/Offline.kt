// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.components.offline

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.android.festivar.R
import com.android.festivar.ui.theme.AppTheme

/** The gap between an online-only control and the reason it is disabled. */
private val ReasonTopPadding = 4.dp

/** The horizontal padding of the offline banner. */
private val BannerHorizontalPadding = 16.dp

/** The vertical padding of the offline banner. */
private val BannerVerticalPadding = 8.dp

/** The gap between the icon and the text of the offline banner. */
private val BannerSpacing = 8.dp

/** The size of the icon of the offline banner. */
private val BannerIconSize = 18.dp

/**
 * Whether the app is online, provided once at the root of the app from the shared
 * [com.android.festivar.model.connectivity.ConnectivityRepository]. Online by default, so that the
 * previews and the tests that do not care about the network show the normal screens.
 */
val LocalIsOnline = compositionLocalOf { true }

/** Test tags of the offline components. */
object OfflineTestTags {
  /** Tag of the offline indicator. */
  const val BANNER = "OfflineBanner"

  /** Tag of the message that says why an action is greyed out for [reason]. */
  fun reason(reason: OfflineReason): String = "OfflineReason_${reason.name}"
}

/** Why an action is greyed out while the app is offline. */
enum class OfflineReason(@StringRes val message: Int) {
  /**
   * A delete: if someone deletes something while offline, the others do not know yet, and may keep
   * working on it.
   */
  DELETE(R.string.offline_delete_disabled),

  /** Leaving an event: the others would not know yet that the member is gone. */
  LEAVE(R.string.offline_leave_disabled),

  /**
   * The action needs the server: sign in, sign up, password reset, joining an event (the event is
   * looked up on the server), and the AR screens (they are not usable without a connection).
   */
  NEEDS_SERVER(R.string.offline_needs_server),
}

/**
 * Greys out an action while the app is offline. A greyed out action cannot be tapped.
 *
 * [content] gets whether the action is enabled and must pass it to its button or row: a disabled
 * button does nothing when tapped.
 *
 * @param reason why the action needs a connection, shown under it while offline; null shows no
 *   message, for an action with no room for one (for example a row or a floating menu item).
 * @param isOnline whether the app is online; null, the default, follows [LocalIsOnline].
 */
@Composable
fun OnlineOnly(
    modifier: Modifier = Modifier,
    reason: OfflineReason? = null,
    isOnline: Boolean? = null,
    content: @Composable (enabled: Boolean) -> Unit,
) {
  // Read here rather than as the default value, so that Compose adds no code that never runs.
  val online = isOnline ?: LocalIsOnline.current
  Column(modifier) {
    content(online)
    if (!online && reason != null) {
      Text(
          stringResource(reason.message),
          Modifier.padding(top = ReasonTopPadding).testTag(OfflineTestTags.reason(reason)),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

/**
 * The shared offline indicator: a band that slides in while the app is offline and slides out when
 * the connection comes back. Each screen places it under its top bar.
 *
 * @param isOnline whether the app is online; null, the default, follows [LocalIsOnline].
 */
@Composable
fun OfflineBanner(modifier: Modifier = Modifier, isOnline: Boolean? = null) {
  val online = isOnline ?: LocalIsOnline.current
  AnimatedVisibility(visible = !online, modifier = modifier) {
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        modifier = Modifier.fillMaxWidth().testTag(OfflineTestTags.BANNER),
    ) {
      Row(
          Modifier.padding(horizontal = BannerHorizontalPadding, vertical = BannerVerticalPadding),
          horizontalArrangement = Arrangement.spacedBy(BannerSpacing),
          verticalAlignment = Alignment.CenterVertically,
      ) {
        Icon(Icons.Outlined.CloudOff, contentDescription = null, Modifier.size(BannerIconSize))
        Text(stringResource(R.string.offline_banner), style = MaterialTheme.typography.labelLarge)
      }
    }
  }
}

@Preview(showBackground = true)
@Composable
internal fun OfflinePreview() {
  AppTheme {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
      OfflineBanner(isOnline = false)
      OnlineOnly(
          modifier = Modifier.padding(horizontal = 16.dp),
          reason = OfflineReason.NEEDS_SERVER,
          isOnline = false,
      ) { enabled ->
        Button(onClick = {}, enabled = enabled) { Text("Sign in") }
      }
      OnlineOnly(modifier = Modifier.padding(horizontal = 16.dp), isOnline = false) { enabled ->
        Button(onClick = {}, enabled = enabled) { Text("Join") }
      }
    }
  }
}
