// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.components.map

import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.testTag
import com.android.festivar.model.map.Location
import com.android.festivar.ui.components.forms.FestivarTextField

/**
 * Maximum number of characters of the text typed in a [LocationSearchField]. It is big on purpose:
 * the name of a place comes from the search and can be long (OpenStreetMap allows 255 characters
 * for the name alone, and the address is added to it), but it is not infinite.
 *
 * It limits what is typed, not the places: a chosen place with a longer name is kept whole, see
 * [LocationSearchField].
 */
const val LOCATION_FIELD_MAX_LENGTH = 1000

/**
 * The text field of a place, with the places that match what is typed in a Material 3 menu under
 * it, as in the Figma sections "Map in the event, location from the forms" and "Map in the task,
 * location from the forms". The four forms of an event and a task use it.
 *
 * It only shows [state]: the ViewModel owns a [LocationSearch], and passes its `query`, `state`,
 * `onQueryChange` and `select` here. The menu is open while the field is enabled, has the focus and
 * there is something to show, and it places itself above the field when there is no room under it.
 * A new query forgets the last list: the menu closes while the search runs. Text typed or pasted is
 * cut at [LOCATION_FIELD_MAX_LENGTH]. The name of a chosen place that is longer is shown whole, is
 * not drawn as invalid and cannot grow.
 *
 * @param query The text of the field.
 * @param state What the menu shows.
 * @param onQueryChange Called with the new text when the user types.
 * @param onSelect Called with the place the user taps in the menu.
 * @param label The label of the field.
 * @param modifier Applied to the text field: pass the test tag of the field here.
 * @param enabled Whether the field can be edited, `false` for instance while a form is saving.
 * @param tags The test tags of the menu.
 * @param onFocusLost Called when the field loses the focus, for the form to pass
 *   `LocationSearch.onFocusLost`: a text that names no chosen place is then blanked.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LocationSearchField(
    query: String,
    state: LocationSearchState,
    onQueryChange: (String) -> Unit,
    onSelect: (Location) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tags: LocationSearchTags = LocationSearchTags(),
    onFocusLost: () -> Unit = {},
) {
  var focused by remember { mutableStateOf(false) }
  // A field that gets disabled loses the focus, so `focused` also closes the menu then.
  val expanded = focused && state.hasSuggestions()

  // The menu follows the focus and the state only: a tap on the field does not toggle it.
  ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = {}) {
    FestivarTextField(
        value = query,
        onValueChange = onQueryChange,
        label = label,
        modifier =
            modifier
                .onFocusChanged {
                  if (focused && !it.hasFocus) onFocusLost()
                  focused = it.hasFocus
                }
                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryEditable, enabled),
        enabled = enabled,
        // Follows the text: a longer chosen name is kept and not drawn as invalid.
        maxLength = maxOf(LOCATION_FIELD_MAX_LENGTH, query.length),
    )
    ExposedDropdownMenu(
        expanded = expanded,
        onDismissRequest = {},
        modifier = Modifier.testTag(tags.list),
        shape = locationMenuShape,
        containerColor = locationMenuColor,
    ) {
      LocationSuggestions(state, onSelect, tags)
    }
  }
}
