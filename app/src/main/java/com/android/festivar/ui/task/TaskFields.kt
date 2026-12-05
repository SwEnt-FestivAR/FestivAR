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

/** The test tags of the task forms, the same on the create and the edit screen. */
object TaskFormTags {
  const val BACK_BUTTON = "createTaskBackButton"
  const val TITLE = "createTaskTitle"
  const val TITLE_FIELD = "createTaskTitleField"
  const val DESCRIPTION_FIELD = "createTaskDescriptionField"
  const val LOCATION_FIELD = "createTaskLocationField"
  const val LOCATION_RESULT = "createTaskLocationResult"
  const val LOCATION_ATTRIBUTION = "createTaskLocationAttribution"
  const val LOCATION_NO_RESULT = "createTaskLocationNoResult"
  const val LOCATION_ERROR = "createTaskLocationError"
  const val DATES_FIELD = "createTaskDatesField"
  const val START_TIME_FIELD = "createTaskStartTimeField"
  const val END_TIME_FIELD = "createTaskEndTimeField"
  const val PRIORITY_SELECTOR = "createTaskPrioritySelector"
  const val MAX_ASSIGN_FIELD = "createTaskMaxAssignField"
  const val MAX_ASSIGN_DECREASE_BUTTON = "createTaskMaxAssignDecreaseButton"
  const val MAX_ASSIGN_INCREASE_BUTTON = "createTaskMaxAssignIncreaseButton"
  const val MAX_ASSIGN_ERROR = "createTaskMaxAssignError"
  const val ESTIMATED_TIME_FIELD = "createTaskEstimatedTimeField"
  const val ESTIMATED_TIME_ERROR = "createTaskEstimatedTimeError"
  const val TITLE_ERROR = "createTaskTitleError"
  const val END_DATE_ERROR = "createTaskEndDateError"
  const val SAVE_ERROR = "createTaskSaveError"
  const val SUBMIT_BUTTON = "createTaskCreateButton"
  const val DISCARD_DIALOG = "createTaskDiscardDialog"
  const val KEEP_EDITING_BUTTON = "createTaskKeepEditingButton"
  const val DISCARD_BUTTON = "createTaskDiscardButton"
}

/** The test tags of the places suggested for the location. */
internal val taskLocationTags =
    LocationSearchTags(
        result = TaskFormTags.LOCATION_RESULT,
        attribution = TaskFormTags.LOCATION_ATTRIBUTION,
        noResult = TaskFormTags.LOCATION_NO_RESULT,
        error = TaskFormTags.LOCATION_ERROR,
    )

/**
 * The fields shared by the task forms: title, description, location, dates and times, priority,
 * people needed and estimated time, one below the other. The test tags are those of [TaskFormTags]
 * on every form.
 *
 * @param state The values of the fields and their errors.
 * @param actions Where the input of the fields is reported.
 * @param maxAssignError The error shown under the people needed, or null for none.
 * @param enabled Whether the fields take input.
 * @param modifier Applied to the column of the fields.
 * @param locationSuggestions What the location field lists below the text;
 *   [LocationSearchState.Idle] lists nothing.
 * @param locationSuggestionTags The test tags of that list.
 */
@Composable
internal fun TaskFields(
    state: TaskFormState,
    actions: TaskFormActions,
    modifier: Modifier = Modifier,
    maxAssignError: FieldError? = null,
    enabled: Boolean = true,
    locationSuggestions: LocationSearchState = LocationSearchState.Idle,
    locationSuggestionTags: LocationSearchTags = taskLocationTags,
) {
  Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(16.dp)) {
    FestivarFieldWithError(state.titleError, TaskFormTags.TITLE_ERROR) {
      FestivarTextField(
          value = state.title,
          onValueChange = actions.onTitleChange,
          label = stringResource(R.string.create_task_field_title),
          enabled = enabled,
          isError = state.titleError != null,
          modifier = Modifier.testTag(TaskFormTags.TITLE_FIELD),
      )
    }
    FestivarTextField(
        value = state.description,
        onValueChange = actions.onDescriptionChange,
        label = stringResource(R.string.create_task_field_description),
        singleLine = false,
        maxLength = LONG_TEXT_MAX_LENGTH,
        showCounter = true,
        enabled = enabled,
        modifier = Modifier.testTag(TaskFormTags.DESCRIPTION_FIELD),
    )
    LocationSearchField(
        query = state.location,
        state = locationSuggestions,
        onQueryChange = actions.onLocationChange,
        onSelect = actions.onLocationSelect,
        label = stringResource(R.string.create_task_field_location),
        modifier = Modifier.testTag(TaskFormTags.LOCATION_FIELD),
        enabled = enabled,
        tags = locationSuggestionTags,
        onFocusLost = actions.onLocationFocusLost,
    )
    FestivarDatesAndTimes(
        range = state.range,
        onRangeChange = actions.onRangeChange,
        enabled = enabled,
        timesError = state.endDateError,
        allowPast = state.allowPast,
        tags =
            DatesAndTimesFieldTags(
                dates = TaskFormTags.DATES_FIELD,
                startTime = TaskFormTags.START_TIME_FIELD,
                endTime = TaskFormTags.END_TIME_FIELD,
                timesError = TaskFormTags.END_DATE_ERROR,
            ),
    )
    FestivarChipSelector(
        options = Priority.entries,
        selected = state.priority,
        onSelect = actions.onPriorityChange,
        label = stringResource(R.string.create_task_field_priority),
        optionLabelRes = ::priorityLabelRes,
        enabled = enabled,
        modifier = Modifier.padding(bottom = 8.dp).testTag(TaskFormTags.PRIORITY_SELECTOR),
    )
    FestivarFieldWithError(maxAssignError, TaskFormTags.MAX_ASSIGN_ERROR) {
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
          enabled = enabled,
          modifier = Modifier.testTag(TaskFormTags.MAX_ASSIGN_FIELD),
          decreaseModifier = Modifier.testTag(TaskFormTags.MAX_ASSIGN_DECREASE_BUTTON),
          increaseModifier = Modifier.testTag(TaskFormTags.MAX_ASSIGN_INCREASE_BUTTON),
      )
    }
    FestivarFieldWithError(
        state.estimatedTimeError,
        TaskFormTags.ESTIMATED_TIME_ERROR,
    ) {
      FestivarTextField(
          value = state.estimatedMinutes,
          onValueChange = actions.onEstimatedMinutesChange,
          label = stringResource(R.string.create_task_field_estimated_time),
          isError = state.estimatedTimeError != null,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          enabled = enabled,
          modifier = Modifier.testTag(TaskFormTags.ESTIMATED_TIME_FIELD),
      )
    }
  }
}
