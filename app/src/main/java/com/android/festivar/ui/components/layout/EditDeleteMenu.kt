// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.components.layout

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.android.festivar.ui.components.offline.LocalIsOnline
import com.android.festivar.ui.components.offline.OfflineReason
import com.android.festivar.ui.components.offline.OfflineTestTags

/**
 * The red item of an [EditDeleteMenu]: a deletion by default, or another action that takes
 * something away, with its own [icon].
 *
 * @property label text of the item.
 * @property testTag test tag of the item.
 * @property icon icon of the item, the bin by default.
 * @property offlineReason why the item is greyed out while offline, a deletion by default.
 * @property onClick called when the item is picked.
 */
class DeleteMenuItem(
    val label: String,
    val testTag: String,
    val icon: ImageVector = Icons.Filled.Delete,
    val offlineReason: OfflineReason = OfflineReason.DELETE,
    val onClick: () -> Unit,
)

/**
 * A "more actions" button that opens a Material 3 dropdown with an edit item (unless [showEdit] is
 * false) and, when [delete] is given, a red item. Picking an item closes the menu, then calls its
 * callback.
 *
 * While the app is offline ([LocalIsOnline]), the red item is greyed out, does nothing and says why
 * ([DeleteMenuItem.offlineReason]): the others would not know yet. While [enabled] is false, the
 * button stays in place but is greyed out and an open menu is closed.
 *
 * @param moreActionsDescription accessibility label of the "more actions" button.
 * @param moreActionsTag test tag of the "more actions" button.
 * @param editLabel text of the edit item.
 * @param editTag test tag of the edit item.
 * @param onEdit called when the edit item is picked.
 * @param delete the delete item, or null for a menu that cannot delete.
 * @param showEdit whether the edit item is drawn; false for a menu with the red item only.
 * @param enabled false while the menu must not be used, e.g. while its screen loads or saves: the
 *   button stays in place, greyed out, and an open menu is closed.
 */
@Composable
fun EditDeleteMenu(
    moreActionsDescription: String,
    moreActionsTag: String,
    editLabel: String,
    editTag: String,
    onEdit: () -> Unit,
    delete: DeleteMenuItem? = null,
    showEdit: Boolean = true,
    enabled: Boolean = true,
) {
  // Keyed on [enabled]: a menu that was open when the button got disabled is closed, and stays
  // closed when the button is enabled again.
  var expanded by remember(enabled) { mutableStateOf(false) }
  val isOnline = LocalIsOnline.current
  Box {
    IconButton(
        onClick = { expanded = true },
        modifier = Modifier.testTag(moreActionsTag),
        enabled = enabled,
    ) {
      Icon(Icons.Filled.MoreVert, contentDescription = moreActionsDescription)
    }
    DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
      if (showEdit) {
        DropdownMenuItem(
            text = { Text(editLabel) },
            onClick = {
              expanded = false
              onEdit()
            },
            leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
            modifier = Modifier.testTag(editTag),
        )
      }
      if (delete != null) {
        DropdownMenuItem(
            // No color is forced on the text and the icon: the item colors grey them out when the
            // item is disabled.
            text = {
              Column {
                Text(delete.label)
                if (!isOnline) {
                  Text(
                      stringResource(delete.offlineReason.message),
                      Modifier.testTag(OfflineTestTags.reason(delete.offlineReason)),
                      style = MaterialTheme.typography.bodySmall,
                  )
                }
              }
            },
            enabled = isOnline,
            onClick = {
              expanded = false
              delete.onClick()
            },
            leadingIcon = { Icon(delete.icon, contentDescription = null) },
            colors =
                MenuDefaults.itemColors(
                    textColor = MaterialTheme.colorScheme.error,
                    leadingIconColor = MaterialTheme.colorScheme.error,
                ),
            modifier = Modifier.testTag(delete.testTag),
        )
      }
    }
  }
}
