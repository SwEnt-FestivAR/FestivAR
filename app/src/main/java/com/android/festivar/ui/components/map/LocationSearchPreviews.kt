// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.components.map

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.android.festivar.model.map.Location
import com.android.festivar.model.map.geometry.GeoPosition
import com.android.festivar.ui.theme.AppTheme

// The previews of the location field, with the sample data they share.

private val PreviewPadding = 20.dp
private val PreviewSpacing = 16.dp
private val PreviewElevation = 3.dp
private const val PREVIEW_LABEL = "Location"
private const val PREVIEW_QUERY = "vidy"

/** The place the previews list, the one a search for [PREVIEW_QUERY] finds first. */
internal val PreviewPlace = Location("Parc de Vidy, Lausanne, Vaud", GeoPosition(46.51, 6.60))

/** More places for the previews that list several, the last one with a name long enough to wrap. */
private val PreviewOtherPlaces =
    listOf(
        Location("Plage de Vidy, Route de Vidy, Lausanne, Vaud", GeoPosition(46.52, 6.60)),
        Location(
            "Stade Olympique de la Pontaise, Avenue de la Pontaise, Lausanne, Vaud, Switzerland",
            GeoPosition(46.54, 6.62),
        ),
    )

/** A field of the previews: a preview draws no popup, so a menu is drawn under it by hand. */
@Composable
private fun PreviewField(query: String, enabled: Boolean = true) {
  LocationSearchField(
      query = query,
      state = LocationSearchState.Idle,
      onQueryChange = {},
      onSelect = {},
      label = PREVIEW_LABEL,
      enabled = enabled,
  )
}

/** What a menu looks like for [state], drawn the way the popup draws it. */
@Composable
private fun PreviewMenu(state: LocationSearchState) {
  Surface(shape = MaterialTheme.shapes.extraSmall, shadowElevation = PreviewElevation) {
    Column { LocationSuggestions(state, onSelect = {}, tags = LocationSearchTags()) }
  }
}

/** The field empty, typed in with its menu under it, and disabled. */
@Preview(showBackground = true)
@Composable
internal fun LocationSearchFieldPreview() {
  AppTheme {
    Column(
        Modifier.padding(PreviewPadding),
        verticalArrangement = Arrangement.spacedBy(PreviewSpacing),
    ) {
      PreviewField(query = "")
      Column {
        PreviewField(query = PREVIEW_QUERY)
        PreviewMenu(LocationSearchState.Results(listOf(PreviewPlace)))
      }
      PreviewField(query = PREVIEW_QUERY, enabled = false)
    }
  }
}

/** Every menu: the places, with a long name that wraps, then the no-result and the error menus. */
@Preview(showBackground = true)
@Composable
internal fun LocationSuggestionsPreview() {
  AppTheme {
    Column(
        Modifier.padding(PreviewPadding),
        verticalArrangement = Arrangement.spacedBy(PreviewSpacing),
    ) {
      PreviewMenu(LocationSearchState.Results(listOf(PreviewPlace) + PreviewOtherPlaces))
      PreviewMenu(LocationSearchState.NoResult)
      PreviewMenu(LocationSearchState.Error)
    }
  }
}
