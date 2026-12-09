---
co-authored-by: Claude Fable 5.2 <noreply@anthropic.com>
co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
tags: [festivar, shared-components]
area: Shared components
---
# Date and time components

The `ui/components/datetime` package holds everything the forms use for days and times: the `DateTimeRange` value that a form keeps in its state, the `FestivarDatesAndTimes` block of three fields, the two pickers it opens (`FestivarDateRangePickerDialog` and `FestivarTimePickerDialog`), the validation function `endDateError`, and the formatting functions that turn a `LocalDate` or `LocalTime` into the text shown across the app. The composables keep no rule of their own on the times: the ViewModel of the form computes the error and passes it in.

## DateTimeRange

Data class for the start and end picked in a form. Every part may be unset.

- `startDate: LocalDate? = null`
- `startTime: LocalTime? = null`
- `endDate: LocalDate? = null`
- `endTime: LocalTime? = null`

The same file defines the defaults used when a date has no explicit time: `START_OF_DAY = LocalTime.MIDNIGHT` and `END_OF_DAY = LocalTime.of(23, 59)`, and `DateTimeRange.endTimePickerInitial(): LocalTime?`, the time the End time picker opens on (see [[#FestivarDatesAndTimes]]).

`DateTimeRange.startAt(zone)` and `endAt(zone)` give the start and the end as a `ZonedDateTime` in `zone`: the picked time, or `START_OF_DAY` / `END_OF_DAY` for a date without one, and `null` when the date is missing. The event forms, `TaskFormState` and `endDateError` all use them.

Used in: `ui/event/EventFields.kt`, `ui/event/EventFormHelpers.kt`, `ui/event/create/CreateEventScreen.kt`, `ui/event/create/CreateEventViewModel.kt`, `ui/event/edit/EditEventScreen.kt`, `ui/event/edit/EditEventViewModel.kt` ([[Events]]); `ui/task/TaskFormEditing.kt`, `ui/task/create/CreateTaskScreen.kt`, `ui/task/create/CreateTaskViewModel.kt`, `ui/task/edit/EditTaskScreen.kt`, `ui/task/edit/EditTaskViewModel.kt` ([[Tasks]]). `START_OF_DAY` and `END_OF_DAY` are also used in `ui/event/EventFormHelpers.kt`, `CreateTaskViewModel.kt` and `EditTaskViewModel.kt`.

## endDateError

`fun endDateError(range, zone, now, endZone, allowPast): FieldError?` validates the end of a `DateTimeRange`.

- It builds the start from `range.startDate` at `range.startTime ?: START_OF_DAY` in `zone`, and the end from `range.endDate` at `range.endTime ?: END_OF_DAY` in `endZone`.
- With no end date it returns `null`.
- With an end and a start, if the end is not strictly after the start it returns `FieldError.END_BEFORE_START`.
- Otherwise, if `allowPast` is false and the end is before `now`, it returns `FieldError.OUTDATED`.
- Otherwise it returns `null`. A start in the past is accepted as long as the end is still in the future.
- Parameters:
  - `range: DateTimeRange`: the range to check.
  - `zone: ZoneId = ZoneId.systemDefault()`: the zone of the start.
  - `now: ZonedDateTime = ZonedDateTime.now()`: the current time, a parameter so that it can be fixed.
  - `endZone: ZoneId = zone`: the zone of the end.
  - `allowPast: Boolean = false`: turns the `OUTDATED` check off, for screens that edit an item that may already have ended.
- `FieldError` and its messages ("Ends before it starts", "Ends in the past") are described in [[Form components]].
- Used in: `ui/event/create/CreateEventViewModel.kt`, `ui/event/edit/EditEventViewModel.kt` ([[Events]]) and `ui/task/create/CreateTaskViewModel.kt` ([[Tasks]]).

## FestivarDatesAndTimes

- Shows a column with 14dp between its rows: one "Dates" picker field (`R.string.dates_and_times_dates`), then a row with the "Start time" and "End time" picker fields side by side (`R.string.dates_and_times_start_time`, `R.string.dates_and_times_end_time`), each taking half the width with 12dp between them. The fields are `FestivarPickerField` from [[Form components]].
- The Dates field shows `formatDateRange(startDate, endDate ?: startDate, join)` with `join` = `R.string.date_range_join` ("%1$s to %2$s"), or an empty text while there is no start date. The time fields show `formatTime` of the time, or an empty text.
- The two time fields are enabled only when `enabled` is true and `range.startDate` is not null, so the times stay greyed out until a day is chosen.
- `timesError` is shown under the row of times through `FestivarFieldWithError`, and it also draws both time fields as invalid (`isError`). The component computes no error itself.
- Tapping a field opens one picker. Which one is open is kept in `rememberSaveable` (a private enum `DatesAndTimesPicker` with `DATES`, `START_TIME`, `END_TIME`), so it survives a configuration change.
  - Dates opens `FestivarDateRangePickerDialog` with the current start and end. On save with days, it calls `onRangeChange(range.copy(startDate = first, endDate = second))`. On save with no day, it calls `onRangeChange(DateTimeRange())`, which clears the times too.
  - Start time opens `FestivarTimePickerDialog` on `range.startTime`. On confirm it calls `onRangeChange(range.copy(startTime = it))`.
  - End time opens `FestivarTimePickerDialog` on `range.endTimePickerInitial()`: the end time if set; else the start time when the end is on the start day (or no end day yet); else `null`, so the picker opens on its own default, 09:00, when the end is on another day (the start time says nothing about another day) or both times are null. On confirm it calls `onRangeChange(range.copy(endTime = it))`.
  - Dismissing any picker closes it without calling `onRangeChange`.
- Parameters:
  - `range: DateTimeRange`: the current days and times, owned by the form.
  - `onRangeChange: (DateTimeRange) -> Unit`: called with the new range after a picker is confirmed.
  - `modifier: Modifier = Modifier`: applied to the whole column.
  - `enabled: Boolean = true`: whether the fields react to taps. Forms turn it off while saving.
  - `timesError: FieldError? = null`: the error shown under the times.
  - `allowPast: Boolean = false`: passed to the date picker, whether days before `today` can be chosen.
  - `today: LocalDate = LocalDate.now()`: passed to the date picker, the first day that can be chosen unless `allowPast`.
  - `tags: DatesAndTimesFieldTags = DatesAndTimesFieldTags()`: the test tags of the fields.
- Test tags: `DatesAndTimesTestTags` holds the defaults: `DATES_FIELD = "datesAndTimesDatesField"`, `START_TIME_FIELD = "datesAndTimesStartTimeField"`, `END_TIME_FIELD = "datesAndTimesEndTimeField"`, `TIMES_ERROR = "datesAndTimesTimesError"`. The data class `DatesAndTimesFieldTags(dates, startTime, endTime, timesError)` carries the four tags and defaults to those values; a screen passes its own so that its tests can tell several instances apart.
- Used in: `ui/event/EventFields.kt` ([[Events]]) and `ui/task/create/CreateTaskScreen.kt` ([[Tasks]]). Both pass their own `DatesAndTimesFieldTags`.

## FestivarDateRangePickerDialog

- A full-screen `Dialog` (`usePlatformDefaultWidth = false`, `decorFitsSystemWindows = false`) on the `background` colour, to pick a first and a last day in one Material 3 `DateRangePicker`. From top to bottom:
  - A 64dp top bar: a back arrow (content description "Navigate back", `R.string.date_range_picker_back`) that calls `onDismiss`, the title "Select dates" (`R.string.date_range_picker_title`), and a "Clear" text button (`R.string.date_range_picker_clear`) shown only while a start day is selected. Clear calls `state.setSelection(null, null)`.
  - A summary line with a calendar icon. With no day it shows the hint "Tap a start day, then an end day" (`R.string.date_range_picker_hint`). With days it shows `formatDateRange(start, end, join)` followed by "· N day(s)" from the plural `R.plurals.date_range_picker_days` ("%d day" / "%d days"); the count is `ChronoUnit.DAYS.between(start, end) + 1`. The range text is the one that ellipsizes when the line is too narrow; the count has a content description without the dot. The summary is display only.
  - The calendar in a card (`surfaceBright`, 20dp corners, 1dp `outlineVariant` border). Material's own title, headline and mode toggle are removed. Colours: today is ringed and written in `error`, selected days are `primary` with `onPrimary` text, days inside the range are `primaryContainer`, disabled days are `onSurface` at 0.38 alpha.
  - A `FixedBottomBar` ([[Layout components]]) with a full-width 52dp "Save dates" button (`R.string.date_range_picker_save`).
- Selection behaviour comes from Material's range picker: one tap picks a start, a second tap on a later day sets the end, a tap before the start begins a new range. When only a start is selected, the dialog treats it as the end too (`end = selectedEnd ?: start`).
- Initial selection: `initialStart` is kept only if `allowPast` is true or it is not before `today`; otherwise the picker opens empty. `initialEnd` is kept only if it is not before the kept start; otherwise the end is the start. The calendar opens on the month of the kept start, or of `today`.
- Selectable days: all of them when `allowPast`; otherwise only `today` and later days, and only years `>= today.year`.
- Save calls `onConfirm(start to end)` when a start is selected, and `onConfirm(null)` when no day is selected. Save is always enabled.
- Layout on narrow phones: Material's calendar is 360dp wide (`MATERIAL_CALENDAR_WIDTH`). The side margin of the card is `((maxWidth - 360dp) / 2)` clamped between 0dp and 20dp (`CALENDAR_MARGIN`). If the card is still narrower than 360dp, the calendar is laid out at 360dp and scaled down with `graphicsLayer` to fit.
- Parameters:
  - `initialStart: LocalDate?`: the first day selected when the dialog opens, or `null`.
  - `initialEnd: LocalDate?`: the last day selected when the dialog opens. Ignored without a kept `initialStart`.
  - `onConfirm: (range: Pair<LocalDate, LocalDate>?) -> Unit`: called on save with the first and last day, or `null` when no day is chosen.
  - `onDismiss: () -> Unit`: called by the back arrow and by the dialog's dismiss request. The choice is discarded.
  - `allowPast: Boolean = false`: whether days before `today` can be chosen. Read when the dialog opens.
  - `today: LocalDate = LocalDate.now()`: the first selectable day unless `allowPast`, and the month shown when nothing is selected. Read when the dialog opens. The ring around today is drawn by Material from the system date, not from this parameter.
- Test tags: `DateRangePickerTestTags`: `BACK_BUTTON = "dateRangePickerBackButton"`, `TITLE = "dateRangePickerTitle"`, `SUMMARY = "dateRangePickerSummary"`, `CALENDAR = "dateRangePickerCalendar"`, `SAVE_BUTTON = "dateRangePickerSaveButton"`, `CLEAR_BUTTON = "dateRangePickerClearButton"`.
- Helpers in the same file (`internal`): `LocalDate.toPickerMillis()` gives the UTC start-of-day milliseconds the picker works in, and `Long.toPickerDate()` is its inverse.
- Used in: only `FestivarDatesAndTimes` in this package. No screen calls it directly.

## FestivarTimePickerDialog

- A Material `AlertDialog` whose content is a Material 3 `TimePicker` on a 24-hour clock (`is24Hour = true`). It opens on `initial`, or on 09:00 when `initial` is `null`.
- Buttons: "OK" (`R.string.action_ok`) calls `onConfirm(LocalTime.of(state.hour, state.minute))`; "Cancel" (`R.string.action_cancel`) and a tap outside call `onDismiss`. Both buttons are the internal `DialogButton` from [[Dialogs]]. The "OK" label is drawn in `primary` and the "Cancel" label in `onSurfaceVariant`.
- The clock keeps Material's colours: the hand, centre dot and selector are drawn in `primary` and the selected number in `onPrimary`.
- Parameters:
  - `initial: LocalTime?`: the time selected when the dialog opens, `null` for 09:00.
  - `onConfirm: (LocalTime) -> Unit`: called with the chosen time.
  - `onDismiss: () -> Unit`: called when the dialog is cancelled.
- Test tags: none.
- Used in: only `FestivarDatesAndTimes` in this package.

## Formatting functions

All patterns use `Locale.getDefault()`.

| Function | Result | Example from the KDoc |
|---|---|---|
| `formatDate(date: LocalDate)` | pattern `EEE d MMM` | `Sat 17 Oct` |
| `formatDateWithYear(date: LocalDate)` | pattern `EEE d MMM yyyy` | `Sat 17 Oct 2026` |
| `formatWeekday(date: LocalDate)` | pattern `EEE` | `Sat` |
| `formatDay(date: LocalDate)` | pattern `EEE d` | `Sat 17` |
| `formatTime(time: LocalTime)` | pattern `HH:mm` | `09:30` |
| `formatDateRange(start, end, join: String)` | see below | `Fri 16 to Sun 18 Oct` |
| `formatEventDate(event: Event, join: String)` | `formatDateRange` of `event.startDate.toLocalDate()` and `event.endDate.toLocalDate()` | |
| `@Composable formatEventDateAndLocation(event: Event)` | the event dates, then the location name | "Fri 16 to Sun 18 Oct · Parc de Vidy" |

`formatDateRange` takes `join`, a format string with one placeholder per day (`R.string.date_range_join`, "%1$s to %2$s"), and returns:
- `formatDate(start)` when both days are equal;
- `join` of `formatDay(start)` and `formatDate(end)` when they share the month and the year;
- `join` of `formatDate(start)` and `formatDate(end)` when they share only the year;
- `join` of `formatDateWithYear` of both when the years differ.

`formatEventDateAndLocation` reads `R.string.date_range_join` itself. If `event.location?.name` is null it returns only the dates; otherwise it returns `R.string.event_dates_location` ("%1$s · %2$s") with the dates and the name.

Used in:
- `formatDate`, `formatTime`: `ui/announcement/details/AnnouncementDetailsScreen.kt`, `ui/announcement/feed/AnnouncementFeedScreen.kt` ([[Announcements]]); `ui/chat/ChatScreen.kt`, `ui/chat/overview/ChatsOverviewScreen.kt` ([[Chat]]); `ui/event/join/JoinEventScreen.kt` ([[Events]]); `ui/task/details/TaskDetailsScreen.kt` ([[Tasks]]); `ui/event/map/TaskSheet.kt`, which imports `formatTime` only ([[Event and task maps]]); `ui/voicenote/VoiceNoteFormat.kt` ([[Voice notes and audio]]). `ui/task/mytasks/MyTasksScreen.kt` ([[Tasks]]) imports `formatDate` only.
- `formatDateWithYear`: `ui/voicenote/VoiceNoteFormat.kt` ([[Voice notes and audio]]).
- `formatWeekday`: `ui/announcement/feed/AnnouncementFeedScreen.kt` ([[Announcements]]), `ui/chat/overview/ChatsOverviewScreen.kt` ([[Chat]]).
- `formatEventDateAndLocation`: `ui/chat/ChatFormContent.kt` ([[Chat]]), `ui/event/details/EventDetailsScreen.kt`, `ui/event/overview/EventsOverviewScreen.kt` ([[Events]]).
- `formatDay`, `formatDateRange` and `formatEventDate` are called only inside this package.

## Files

- `app/src/main/java/com/android/festivar/ui/components/datetime/DateTimeRange.kt`: `DateTimeRange`, `START_OF_DAY`, `END_OF_DAY`, `endTimePickerInitial`.
- `app/src/main/java/com/android/festivar/ui/components/datetime/DateErrors.kt`: `endDateError`.
- `app/src/main/java/com/android/festivar/ui/components/datetime/DatesAndTimes.kt`: `DatesAndTimesTestTags`, `DatesAndTimesFieldTags`, `FestivarDatesAndTimes`, seven previews.
- `app/src/main/java/com/android/festivar/ui/components/datetime/DateRangePicker.kt`: `DateRangePickerTestTags`, `FestivarDateRangePickerDialog`, its private parts (top bar, summary, calendar card, save button), two previews.
- `app/src/main/java/com/android/festivar/ui/components/datetime/TimePickerDialog.kt`: `FestivarTimePickerDialog`, one preview.
- `app/src/main/java/com/android/festivar/ui/components/datetime/DateTimeFormatters.kt`: the formatting functions.
- Strings: `app/src/main/res/values/strings_dates_and_times.xml`, `app/src/main/res/values/strings_date_range_picker.xml`, and `action_ok`, `action_cancel`, `event_dates_location` in `strings.xml`.

## Related

- [[Shared components]]
- [[Form components]] (`FestivarPickerField`, `FestivarFieldWithError`, `FieldError`)
- [[Dialogs]] (`DialogButton`)
- [[Layout components]] (`FixedBottomBar`)
- [[Events]], [[Tasks]]
