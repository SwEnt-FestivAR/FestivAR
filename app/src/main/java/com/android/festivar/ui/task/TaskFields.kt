// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
package com.android.festivar.ui.task

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.android.festivar.R
import com.android.festivar.model.map.Location
import com.android.festivar.model.task.Priority
import com.android.festivar.ui.components.datetime.DatesAndTimesFieldTags
import com.android.festivar.ui.components.datetime.FestivarDatesAndTimes
import com.android.festivar.ui.components.forms.FestivarChipSelector
import com.android.festivar.ui.components.forms.FestivarFieldWithError
import com.android.festivar.ui.components.forms.FestivarStepper
import com.android.festivar.ui.components.forms.FestivarTextField
import com.android.festivar.ui.components.forms.FieldError
import com.android.festivar.ui.components.forms.LONG_TEXT_MAX_LENGTH
import com.android.festivar.ui.components.map.LocationSearchField
import com.android.festivar.ui.components.map.LocationSearchState
import com.android.festivar.ui.components.map.LocationSearchTags
import com.android.festivar.ui.task.create.CreateTaskActions
import com.android.festivar.ui.task.create.CreateTaskScreenTestTags
import com.android.festivar.ui.task.create.CreateTaskUiState
import com.android.festivar.ui.task.create.MAX_MAX_ASSIGN
import com.android.festivar.ui.task.create.MIN_MAX_ASSIGN

/**
 * The fields shared by the task forms: title, description, location, dates and times, priority,
 * people needed and estimated time, one below the other. The test tags are those of
 * [CreateTaskScreenTestTags] on every form.
 *
 * @param state The values of the fields and their errors.
 * @param actions Where the input of the fields is reported.
 * @param maxAssignError The error shown under the people needed, or null for none.
 * @param modifier Applied to the column of the fields.
 * @param locationSuggestions What the location field lists below the text;
 *   [LocationSearchState.Idle] lists nothing.
 * @param onLocationSelect Called with the place the user taps in that list.
 * @param locationSuggestionTags The test tags of that list.
 * @param onLocationFocusLost Called when the location field loses the focus.
 */
@Composable
internal fun TaskFields(
    state: CreateTaskUiState,
    actions: CreateTaskActions,
    modifier: Modifier = Modifier,
    maxAssignError: FieldError? = null,
    locationSuggestions: LocationSearchState = LocationSearchState.Idle,
    onLocationSelect: (Location) -> Unit = {},
    locationSuggestionTags: LocationSearchTags = LocationSearchTags(),
    onLocationFocusLost: () -> Unit = {},
) {
  Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(16.dp)) {
    FestivarFieldWithError(state.titleError, CreateTaskScreenTestTags.TITLE_ERROR) {
      FestivarTextField(
          value = state.title,
          onValueChange = actions.onTitleChange,
          label = stringResource(R.string.create_task_field_title),
          enabled = !state.isSaving,
          isError = state.titleError != null,
          modifier = Modifier.testTag(CreateTaskScreenTestTags.TITLE_FIELD),
      )
    }
    FestivarTextField(
        value = state.description,
        onValueChange = actions.onDescriptionChange,
        label = stringResource(R.string.create_task_field_description),
        singleLine = false,
        maxLength = LONG_TEXT_MAX_LENGTH,
        showCounter = true,
        enabled = !state.isSaving,
        modifier = Modifier.testTag(CreateTaskScreenTestTags.DESCRIPTION_FIELD),
    )
    LocationSearchField(
        query = state.location,
        state = locationSuggestions,
        onQueryChange = actions.onLocationChange,
        onSelect = onLocationSelect,
        label = stringResource(R.string.create_task_field_location),
        modifier = Modifier.testTag(CreateTaskScreenTestTags.LOCATION_FIELD),
        enabled = !state.isSaving,
        tags = locationSuggestionTags,
        onFocusLost = onLocationFocusLost,
    )
    FestivarDatesAndTimes(
        range = state.range,
        onRangeChange = actions.onRangeChange,
        enabled = !state.isSaving,
        timesError = state.endDateError,
        allowPast = state.allowPast,
        tags =
            DatesAndTimesFieldTags(
                dates = CreateTaskScreenTestTags.DATES_FIELD,
                startTime = CreateTaskScreenTestTags.START_TIME_FIELD,
                endTime = CreateTaskScreenTestTags.END_TIME_FIELD,
                timesError = CreateTaskScreenTestTags.END_DATE_ERROR,
            ),
    )
    FestivarChipSelector(
        options = Priority.entries,
        selected = state.priority,
        onSelect = actions.onPriorityChange,
        label = stringResource(R.string.create_task_field_priority),
        optionLabelRes = ::priorityLabelRes,
        enabled = !state.isSaving,
        modifier =
            Modifier.padding(bottom = 8.dp).testTag(CreateTaskScreenTestTags.PRIORITY_SELECTOR),
    )
    FestivarFieldWithError(maxAssignError, CreateTaskScreenTestTags.MAX_ASSIGN_ERROR) {
      FestivarStepper(
          value = state.maxAssign,
          label = stringResource(R.string.create_task_field_max_assign),
          onDecrease = actions.onMaxAssignDecrease,
          onIncrease = actions.onMaxAssignIncrease,
          decreaseDescription = stringResource(R.string.create_task_max_assign_decrease),
          increaseDescription = stringResource(R.string.create_task_max_assign_increase),
          minValue = MIN_MAX_ASSIGN,
          maxValue = MAX_MAX_ASSIGN,
          typeable = true,
          onValueChange = actions.onMaxAssignChange,
          enabled = !state.isSaving,
          modifier = Modifier.testTag(CreateTaskScreenTestTags.MAX_ASSIGN_FIELD),
          decreaseModifier = Modifier.testTag(CreateTaskScreenTestTags.MAX_ASSIGN_DECREASE_BUTTON),
          increaseModifier = Modifier.testTag(CreateTaskScreenTestTags.MAX_ASSIGN_INCREASE_BUTTON),
      )
    }
    FestivarFieldWithError(
        state.estimatedTimeError,
        CreateTaskScreenTestTags.ESTIMATED_TIME_ERROR,
    ) {
      FestivarTextField(
          value = state.estimatedMinutes,
          onValueChange = actions.onEstimatedMinutesChange,
          label = stringResource(R.string.create_task_field_estimated_time),
          isError = state.estimatedTimeError != null,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          enabled = !state.isSaving,
          modifier = Modifier.testTag(CreateTaskScreenTestTags.ESTIMATED_TIME_FIELD),
      )
    }
  }
}
