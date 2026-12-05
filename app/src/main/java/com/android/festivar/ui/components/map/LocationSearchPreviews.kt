// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.components.map

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MenuDefaults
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
private const val PREVIEW_LABEL = "Location"
private const val PREVIEW_QUERY = "vidy"

/** The place the previews list, the one a search for [PREVIEW_QUERY] finds first. */
internal val PreviewPlace = Location("Parc de Vidy, Lausanne, Vaud", GeoPosition(46.51, 6.60))

/** A second place for the previews that list several. */
private val PreviewSecondPlace =
    Location("Plage de Vidy, Route de Vidy, Lausanne, Vaud", GeoPosition(46.52, 6.60))

/** A place whose name is long enough to wrap on a phone. */
private val PreviewLongPlace =
    Location(
        "Stade Olympique de la Pontaise, Avenue de la Pontaise, Lausanne, Vaud, Switzerland",
        GeoPosition(46.54, 6.62),
    )

/** A second long name, to show that two of them in a row can be told apart. */
private val PreviewSecondLongPlace =
    Location(
        "Théâtre de Vidy, Avenue Émile-Henri-Jaques-Dalcroze, Lausanne, Vaud, Switzerland",
        GeoPosition(46.52, 6.60),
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

/** What a menu looks like for [state], drawn the way the popup draws it, as wide as the field. */
@Composable
private fun PreviewMenu(state: LocationSearchState) {
  Surface(
      modifier = Modifier.fillMaxWidth(),
      shape = locationMenuShape,
      color = locationMenuColor,
      shadowElevation = MenuDefaults.ShadowElevation,
  ) {
    Column { LocationSuggestions(state, onSelect = {}, tags = LocationSearchTags()) }
  }
}

/** A typed field with the menu that [state] gives under it: the only case where a menu exists. */
@Composable
private fun PreviewFieldWithMenu(state: LocationSearchState) {
  Column {
    PreviewField(query = PREVIEW_QUERY)
    PreviewMenu(state)
  }
}

/**
 * The field alone: empty, holding a chosen place, and disabled with its place. A field that holds a
 * place, enabled or not, never holds a query: a place comes from a tap on the menu or the database.
 */
@Preview(showBackground = true)
@Composable
internal fun LocationSearchFieldPreview() {
  AppTheme {
    Column(
        Modifier.padding(PreviewPadding),
        verticalArrangement = Arrangement.spacedBy(PreviewSpacing),
    ) {
      PreviewField(query = "")
      PreviewField(query = PreviewPlace.name)
      PreviewField(query = PreviewPlace.name, enabled = false)
    }
  }
}

/**
 * The typed field with each menu under it: one place, which has no divider, several places, long
 * names that wrap, no result, an error.
 */
@Preview(showBackground = true)
@Composable
internal fun LocationSuggestionsPreview() {
  AppTheme {
    Column(
        Modifier.verticalScroll(rememberScrollState()).padding(PreviewPadding),
        verticalArrangement = Arrangement.spacedBy(PreviewSpacing),
    ) {
      PreviewFieldWithMenu(LocationSearchState.Results(listOf(PreviewPlace)))
      PreviewFieldWithMenu(LocationSearchState.Results(listOf(PreviewPlace, PreviewSecondPlace)))
      PreviewFieldWithMenu(
          LocationSearchState.Results(listOf(PreviewLongPlace, PreviewSecondLongPlace))
      )
      PreviewFieldWithMenu(LocationSearchState.NoResult)
      PreviewFieldWithMenu(LocationSearchState.Error)
    }
  }
}
