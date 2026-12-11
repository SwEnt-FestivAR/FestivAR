// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.event.map

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.android.festivar.R
import com.android.festivar.ui.components.states.FilterChip

/** The horizontal space around the row of chips. */
private val ChipsHorizontalPadding = 16.dp

/** The space between two chips. */
private val ChipSpacing = 8.dp

/**
 * The chips of the full-screen map of an event, each with the number of tasks on the map that it
 * keeps. The chip of the filter of [state] is selected, and [onSelectFilter] is called when the
 * user taps one.
 */
@Composable
internal fun EventMapFilterChips(
    state: EventMapUIState,
    onSelectFilter: (EventMapFilter) -> Unit,
    modifier: Modifier = Modifier,
) {
  Row(
      // Scrolls when large text makes the chips wider than the screen
      modifier =
          modifier
              .horizontalScroll(rememberScrollState())
              .padding(horizontal = ChipsHorizontalPadding),
      horizontalArrangement = Arrangement.spacedBy(ChipSpacing),
  ) {
    EventMapFilter.entries.forEach { filter ->
      val (label, tag) =
          when (filter) {
            EventMapFilter.OPEN -> R.string.event_map_chip_open to EventMapTestTags.CHIP_OPEN
            EventMapFilter.MINE -> R.string.event_map_chip_mine to EventMapTestTags.CHIP_MINE
            EventMapFilter.ALL -> R.string.event_map_chip_all to EventMapTestTags.CHIP_ALL
          }
      FilterChip(
          label = stringResource(label),
          count = state.tasksOnMap(filter).size,
          selected = state.filter == filter,
          onClick = { onSelectFilter(filter) },
          // An unselected chip is transparent, so it needs a fill to be read over the map
          modifier =
              Modifier.testTag(tag)
                  .background(MaterialTheme.colorScheme.surfaceContainerLowest, CircleShape),
      )
    }
  }
}
