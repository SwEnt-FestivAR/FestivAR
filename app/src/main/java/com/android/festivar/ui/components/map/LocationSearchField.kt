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
 * The text field of a place, with the places that match what is typed in a Material 3 menu under
 * it, as in the Figma sections "Map in the event, location from the forms" and "Map in the task,
 * location from the forms". The four forms of an event and a task use it.
 *
 * It only shows [state]: the ViewModel owns a [LocationSearch], and passes its `query`, `state`,
 * `onQueryChange` and `select` here. The menu is open while the field has the focus and there is
 * something to show, and it places itself above the field when there is no room under it. While a
 * new search runs, the list of the last one stays, so that it does not blink on every key.
 *
 * @param query The text of the field.
 * @param state What the menu shows.
 * @param onQueryChange Called with the new text when the user types.
 * @param onSelect Called with the place the user taps in the menu.
 * @param label The label of the field.
 * @param modifier Applied to the text field: pass the test tag of the field here.
 * @param enabled Whether the field can be edited, `false` for instance while a form is saving.
 * @param tags The test tags of the menu.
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
) {
  var focused by remember { mutableStateOf(false) }
  val shown = rememberShown(state)
  val expanded = focused && shown.hasSuggestions()

  // The menu follows the focus and the state only: a tap on the field does not toggle it.
  ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = {}) {
    FestivarTextField(
        value = query,
        onValueChange = onQueryChange,
        label = label,
        modifier =
            modifier
                .onFocusChanged { focused = it.hasFocus }
                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryEditable, enabled),
        enabled = enabled,
    )
    ExposedDropdownMenu(
        expanded = expanded,
        onDismissRequest = {},
        modifier = Modifier.testTag(tags.list),
        shape = locationMenuShape,
        containerColor = locationMenuColor,
    ) {
      LocationSuggestions(shown, onSelect, tags)
    }
  }
}

/** The state last shown, kept by [rememberShown]. */
private class LastShown(var state: LocationSearchState)

/**
 * What the menu shows for [state]: [state] itself, except while a search runs, which keeps what the
 * menu showed before. The list of the places found and the messages stay until the new answer
 * replaces them, and an empty field (`Idle`) closes the menu at once.
 *
 * What is kept is the latest answer, so a composition that is discarded and run again writes the
 * same value. A rotation forgets it: a search running at that moment shows no menu until it
 * answers, which is accepted, as the new list comes a moment later.
 */
@Composable
private fun rememberShown(state: LocationSearchState): LocationSearchState {
  val last = remember { LastShown(state) }
  if (state != LocationSearchState.Searching) last.state = state
  return last.state
}
