// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.components.offline

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.android.festivar.R

/**
 * Whether the app is online, provided once at the root of the app from the shared
 * [com.android.festivar.model.connectivity.ConnectivityRepository]. Online by default, so that the
 * previews and the tests that do not care about the network show the normal screens.
 */
val LocalIsOnline = compositionLocalOf { true }

/** Test tags of the offline components. */
object OfflineTestTags {
  /** Tag of the message that says why an action is greyed out for [reason]. */
  fun reason(reason: OfflineReason): String = "OfflineReason_${reason.name}"
}

/** Why an action is greyed out while the app is offline. */
enum class OfflineReason(@StringRes val message: Int) {
  /**
   * A delete: if someone deletes something while offline, the others do not know yet, and may
   * keep working on it.
   */
  DELETE(R.string.offline_delete_disabled),

  /** The action needs an answer from the server: sign in, sign up, password reset, join by code. */
  NEEDS_SERVER(R.string.offline_needs_server),
}

/**
 * Greys out an action while the app is offline, and says why under it.
 *
 * [content] gets whether the action is enabled and must pass it to its button: a disabled button
 * does nothing when clicked.
 *
 * @param reason why the action needs a connection.
 * @param isOnline whether the app is online; [LocalIsOnline] by default.
 */
@Composable
fun OnlineOnly(
    reason: OfflineReason,
    modifier: Modifier = Modifier,
    isOnline: Boolean = LocalIsOnline.current,
    content: @Composable (enabled: Boolean) -> Unit,
) {
  Column(modifier) {
    content(isOnline)
    if (!isOnline) {
      Text(
          stringResource(reason.message),
          Modifier.padding(top = 4.dp).testTag(OfflineTestTags.reason(reason)),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}
