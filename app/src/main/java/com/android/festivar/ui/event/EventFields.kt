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

/**
 * Identifies the event fields and validation messages rendered by [EventFields].
 *
 * Each screen supplies tags unique to its own form. [locationSuggestions] are the tags of the
 * places listed under the location, left at their defaults by a form that suggests none.
 */
data class EventFieldsTestTags(
    val name: String,
    val dates: String,
    val startTime: String,
    val endTime: String,
    val location: String,
    val notes: String,
    val nameError: String,
    val timesError: String,
    val locationSuggestions: LocationSearchTags = LocationSearchTags(),
)

/**
 * Renders the shared title, dates and times, location, and notes fields.
 *
 * The caller owns the form state, supplies screen-specific [testTags], and handles the callbacks.
 * [timesError] is shown under the times; [allowPast] lets the dates picker choose days that are
 * over, for the screen that edits an existing event.
 *
 * The location is a [LocationSearchField]: [location] is its text, [locationSuggestions] the list
 * under it, [onLocationSelect] the place the user taps and [onLocationFocusLost] called when the
 * location loses the focus, for the form to blank a text that names no chosen place. The test tags
 * of the list are [EventFieldsTestTags.locationSuggestions].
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
    testTags: EventFieldsTestTags,
    onNameChange: (String) -> Unit,
    onRangeChange: (DateTimeRange) -> Unit,
    onLocationChange: (String) -> Unit,
    onNotesChange: (String) -> Unit,
    locationSuggestions: LocationSearchState = LocationSearchState.Idle,
    onLocationSelect: (Location) -> Unit = {},
    onLocationFocusLost: () -> Unit = {},
) {
  Column {
    FestivarFieldWithError(nameError, testTags.nameError) {
      FestivarTextField(
          value = name,
          onValueChange = onNameChange,
          label = stringResource(R.string.create_event_field_name),
          enabled = enabled,
          isError = nameError != null,
          modifier = Modifier.testTag(testTags.name),
      )
    }
    Spacer(modifier = Modifier.height(14.dp))

    FestivarDatesAndTimes(
        range = range,
        onRangeChange = onRangeChange,
        enabled = enabled,
        timesError = timesError,
        allowPast = allowPast,
        tags =
            DatesAndTimesFieldTags(
                dates = testTags.dates,
                startTime = testTags.startTime,
                endTime = testTags.endTime,
                timesError = testTags.timesError,
            ),
    )
    Spacer(modifier = Modifier.height(14.dp))

    LocationSearchField(
        query = location,
        state = locationSuggestions,
        onQueryChange = onLocationChange,
        onSelect = onLocationSelect,
        label = stringResource(R.string.create_event_field_location),
        modifier = Modifier.testTag(testTags.location),
        enabled = enabled,
        tags = testTags.locationSuggestions,
        onFocusLost = onLocationFocusLost,
    )
    Spacer(modifier = Modifier.height(8.dp))

    FestivarTextField(
        value = notes,
        onValueChange = onNotesChange,
        label = stringResource(R.string.create_event_field_notes),
        singleLine = false,
        maxLength = LONG_TEXT_MAX_LENGTH,
        showCounter = true,
        enabled = enabled,
        modifier = Modifier.testTag(testTags.notes),
    )
    Spacer(modifier = Modifier.height(14.dp))
  }
}
