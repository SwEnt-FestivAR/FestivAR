// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.event

// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>

// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.android.festivar.R
import com.android.festivar.model.map.Location
import com.android.festivar.ui.components.datetime.DateTimeRange
import com.android.festivar.ui.components.datetime.DatesAndTimesFieldTags
import com.android.festivar.ui.components.datetime.FestivarDatesAndTimes
import com.android.festivar.ui.components.forms.FestivarFieldWithError
import com.android.festivar.ui.components.forms.FestivarTextField
import com.android.festivar.ui.components.forms.FieldError
import com.android.festivar.ui.components.forms.LONG_TEXT_MAX_LENGTH
import com.android.festivar.ui.components.map.LocationSearchField
import com.android.festivar.ui.components.map.LocationSearchState
import com.android.festivar.ui.components.map.LocationSearchTags

/** The space under the name, the dates and times, and the notes fields. */
private val FieldSpacing = 14.dp

/** The space between the location field and the notes field. */
private val LocationNotesSpacing = 8.dp

/** The test tags of the places suggested under the location of the event forms. */
private val eventLocationSuggestionTags =
    LocationSearchTags(
        result = EventFormTestTags.LOCATION_RESULT,
        attribution = EventFormTestTags.LOCATION_ATTRIBUTION,
        noResult = EventFormTestTags.LOCATION_NO_RESULT,
        error = EventFormTestTags.LOCATION_ERROR,
    )

/**
 * Renders the shared title, dates and times, location, and notes fields.
 *
 * The caller owns the form state and handles the callbacks. The test tags are those of
 * [EventFormTestTags], the same on both event forms. [timesError] is shown under the times;
 * [allowPast] lets the dates picker choose days that are over, for the screen that edits an
 * existing event.
 *
 * The location is a [LocationSearchField]: [location] is its text, [locationSuggestions] the list
 * under it, [onLocationSelect] the place the user taps and [onLocationFocusLost] called when the
 * location loses the focus, for the form to blank a text that names no chosen place.
 */
@Composable
fun EventFields(
    name: String,
    nameError: FieldError?,
    range: DateTimeRange,
    timesError: FieldError?,
    location: String,
    notes: String,
    allowPast: Boolean,
    enabled: Boolean = true,
    onNameChange: (String) -> Unit,
    onRangeChange: (DateTimeRange) -> Unit,
    onLocationChange: (String) -> Unit,
    onNotesChange: (String) -> Unit,
    locationSuggestions: LocationSearchState = LocationSearchState.Idle,
    onLocationSelect: (Location) -> Unit = {},
    onLocationFocusLost: () -> Unit = {},
) {
  Column {
    FestivarFieldWithError(nameError, EventFormTestTags.NAME_ERROR) {
      FestivarTextField(
          value = name,
          onValueChange = onNameChange,
          label = stringResource(R.string.create_event_field_name),
          enabled = enabled,
          isError = nameError != null,
          modifier = Modifier.testTag(EventFormTestTags.NAME_FIELD),
      )
    }
    Spacer(modifier = Modifier.height(FieldSpacing))

    FestivarDatesAndTimes(
        range = range,
        onRangeChange = onRangeChange,
        enabled = enabled,
        timesError = timesError,
        allowPast = allowPast,
        tags =
            DatesAndTimesFieldTags(
                dates = EventFormTestTags.DATES_FIELD,
                startTime = EventFormTestTags.START_TIME_FIELD,
                endTime = EventFormTestTags.END_TIME_FIELD,
                timesError = EventFormTestTags.END_DATE_ERROR,
            ),
    )
    Spacer(modifier = Modifier.height(FieldSpacing))

    LocationSearchField(
        query = location,
        state = locationSuggestions,
        onQueryChange = onLocationChange,
        onSelect = onLocationSelect,
        label = stringResource(R.string.create_event_field_location),
        modifier = Modifier.testTag(EventFormTestTags.LOCATION_FIELD),
        enabled = enabled,
        tags = eventLocationSuggestionTags,
        onFocusLost = onLocationFocusLost,
    )
    Spacer(modifier = Modifier.height(LocationNotesSpacing))

    FestivarTextField(
        value = notes,
        onValueChange = onNotesChange,
        label = stringResource(R.string.create_event_field_notes),
        singleLine = false,
        maxLength = LONG_TEXT_MAX_LENGTH,
        showCounter = true,
        enabled = enabled,
        modifier = Modifier.testTag(EventFormTestTags.DESCRIPTION_FIELD),
    )
    Spacer(modifier = Modifier.height(FieldSpacing))
  }
}
