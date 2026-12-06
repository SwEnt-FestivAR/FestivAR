// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.components.map

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.android.festivar.R
import com.android.festivar.model.map.Location

/**
 * The test tags of the menu under a location field. Each screen passes its own, so that the tags of
 * the create and the edit screens differ, as in the Figma frames; the defaults suit a component
 * test.
 *
 * @property list The menu under the field, whatever it holds.
 * @property result Each suggestion of the menu.
 * @property divider Each line between two suggestions.
 * @property attribution The "© OpenStreetMap contributors" credit.
 * @property noResult The "No place found" message.
 * @property error The "Search is not available" message.
 */
data class LocationSearchTags(
    val list: String = "locationSearchList",
    val result: String = "locationSearchResult",
    val attribution: String = "locationSearchAttribution",
    val noResult: String = "locationSearchNoResult",
    val error: String = "locationSearchError",
    val divider: String = "locationSearchDivider",
)

/** Above and below each line of the menu, so that a name that wraps stays clear of the dividers. */
private val LineVerticalPadding = 8.dp

/** The padding the menu already puts at each side of its items. */
private val ItemHorizontalPadding =
    MenuDefaults.DropdownMenuItemContentPadding.calculateStartPadding(LayoutDirection.Ltr)

/**
 * The width of the icon of a suggestion, and the gap between it and the name. Material 3 keeps
 * these two values private in `DropdownMenuItem` (a 24dp icon, then 12dp), so they are copied here.
 * If a Material update changes them, the divider drifts from the name: check the previews.
 */
private val ItemIconSize = 24.dp
private val ItemIconGap = 12.dp

/** Where the name of a suggestion starts, and so the divider above it. */
private val DividerStartPadding = ItemHorizontalPadding + ItemIconSize + ItemIconGap

/** The corners of the menu, as in the Figma frames: rounder than the default menu. */
internal val locationMenuShape: Shape
  @Composable get() = MaterialTheme.shapes.medium

/** The fill of the menu, as in the Figma frames: white, not the tinted default menu. */
internal val locationMenuColor: Color
  @Composable get() = MaterialTheme.colorScheme.surfaceContainerLowest

/**
 * Whether [LocationSuggestions] has something to show for this state: the places and both messages
 * do, and the states without a frame in Figma do not. It is a `when` without `else`, so a new state
 * does not build until it is placed here.
 */
internal fun LocationSearchState.hasSuggestions(): Boolean =
    when (this) {
      LocationSearchState.Idle,
      LocationSearchState.Searching -> false
      is LocationSearchState.Results,
      LocationSearchState.NoResult,
      LocationSearchState.Error -> true
    }

/**
 * What a menu under a location field holds for [state]: the places found, a line between each, then
 * the credit, or the message that none was found or that the search failed. It is meant for the
 * content of the menu.
 *
 * It shows nothing for [LocationSearchState.Idle] and [LocationSearchState.Searching], which have
 * no frame in Figma.
 *
 * @param onSelect Called with the place the user taps.
 * @param tags Test tags of the parts of the menu.
 */
@Composable
internal fun LocationSuggestions(
    state: LocationSearchState,
    onSelect: (Location) -> Unit,
    tags: LocationSearchTags,
) {
  when (state) {
    LocationSearchState.Idle,
    LocationSearchState.Searching -> Unit
    is LocationSearchState.Results -> {
      state.locations.forEachIndexed { index, location ->
        if (index > 0) SuggestionDivider(Modifier.testTag(tags.divider))
        DropdownMenuItem(
            text = { Text(location.name) },
            onClick = { onSelect(location) },
            // Decorative: the name next to it already says what the line is.
            leadingIcon = { Icon(Icons.Outlined.LocationOn, contentDescription = null) },
            modifier = Modifier.testTag(tags.result),
            contentPadding =
                PaddingValues(horizontal = ItemHorizontalPadding, vertical = LineVerticalPadding),
        )
      }
      // The credit the Nominatim usage policy requires.
      Text(
          text = stringResource(R.string.location_search_attribution),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.messagePadding().testTag(tags.attribution),
      )
    }
    LocationSearchState.NoResult ->
        Message(
            title = R.string.location_search_no_result_title,
            hint = R.string.location_search_no_result_hint,
            modifier = Modifier.testTag(tags.noResult),
        )
    LocationSearchState.Error ->
        Message(
            title = R.string.location_search_error_title,
            hint = R.string.location_search_error_hint,
            modifier = Modifier.testTag(tags.error),
        )
  }
}

/** The line that tells two suggestions apart, since long addresses wrap over several lines. */
@Composable
private fun SuggestionDivider(modifier: Modifier = Modifier) {
  HorizontalDivider(
      modifier = modifier.padding(start = DividerStartPadding),
      color = MaterialTheme.colorScheme.outlineVariant,
  )
}

/** The padding of the lines of a menu that are not items, aligned with the text of the items. */
private fun Modifier.messagePadding(): Modifier =
    padding(MenuDefaults.DropdownMenuItemContentPadding).padding(vertical = LineVerticalPadding)

/** A title and a hint, for a search that has no place to offer. */
@Composable
private fun Message(
    @StringRes title: Int,
    @StringRes hint: Int,
    modifier: Modifier = Modifier,
) {
  Column(modifier = modifier.messagePadding()) {
    Text(text = stringResource(title), style = MaterialTheme.typography.bodyLarge)
    Text(
        text = stringResource(hint),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}
