// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.components.datetime

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePickerColors
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.DateRangePickerState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.android.festivar.R
import com.android.festivar.ui.components.layout.FixedBottomBar
import com.android.festivar.ui.theme.AppTheme
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit

/** Test tags of [FestivarDateRangePickerDialog]. */
object DateRangePickerTestTags {
  const val BACK_BUTTON = "dateRangePickerBackButton"
  const val TITLE = "dateRangePickerTitle"
  const val SUMMARY = "dateRangePickerSummary"
  const val CALENDAR = "dateRangePickerCalendar"
  const val SAVE_BUTTON = "dateRangePickerSaveButton"
  const val CLEAR_BUTTON = "dateRangePickerClearButton"
}

/** The date picker works in UTC milliseconds; this is the value that shows [this] date. */
internal fun LocalDate.toPickerMillis(): Long =
    atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

/** Inverse of [toPickerMillis]. */
internal fun Long.toPickerDate(): LocalDate =
    Instant.ofEpochMilli(this).atZone(ZoneOffset.UTC).toLocalDate()

/** The width of Material's calendar, which it keeps whatever the room it gets. */
private val MATERIAL_CALENDAR_WIDTH = 360.dp

/** The side margin of the calendar card in the design, kept while the phone is wide enough. */
private val CALENDAR_MARGIN = 20.dp

/** The opacity of a disabled element, as in the design. */
private const val DISABLED_ALPHA = 0.38f

/** The height of the top bar. */
private val TopBarHeight = 64.dp

/** The start padding of the top bar. */
private val TopBarStartPadding = 8.dp

/** The end padding of the top bar. */
private val TopBarEndPadding = 12.dp

/** The gap between the items of the top bar. */
private val TopBarSpacing = 4.dp

/** The start padding of the summary line. */
private val SummaryStartPadding = 24.dp

/** The top padding of the summary line. */
private val SummaryTopPadding = 8.dp

/** The end padding of the summary line. */
private val SummaryEndPadding = 20.dp

/** The bottom padding of the summary line. */
private val SummaryBottomPadding = 16.dp

/** The gap between the items of the summary line. */
private val SummarySpacing = 8.dp

/** The size of the calendar icon of the summary line. */
private val SummaryIconSize = 20.dp

/** The margin below the calendar card. */
private val CalendarBottomPadding = 12.dp

/** The corner radius of the calendar card. */
private val CalendarCornerRadius = 20.dp

/** The border width of the calendar card. */
private val CalendarBorderWidth = 1.dp

/** The corner radius of the save button. */
private val SaveButtonCornerRadius = 12.dp

/** The height of the save button. */
private val SaveButtonHeight = 52.dp

/**
 * Full-screen dialog to pick a start and an end day in one calendar. One tap picks a single day
 * (the end is the start), a second tap on a later day sets the end, a tap before the start begins a
 * new range. The summary line is display only: the calendar is the only input.
 *
 * @param initialStart The first day selected when the dialog opens, or `null` for none. The
 *   calendar opens on its month, or on today's.
 * @param initialEnd The last day selected when the dialog opens: the start when `null` or before
 *   [initialStart]. Ignored without [initialStart].
 * @param onConfirm Called with the first and the last day when the user saves, or with `null` when
 *   no day is chosen: the dates are removed. Dates are never required, they are both filled or
 *   none.
 * @param onDismiss Called when the user goes back, which discards the choice.
 * @param allowPast Whether days before [today] can be chosen, for the screens that edit an event. A
 *   range that starts before [today] opens empty when they cannot. Read when the dialog opens.
 * @param today The first day that can be chosen unless [allowPast], and the month shown while
 *   nothing is selected. Read when the dialog opens. The ring around today is drawn by Material
 *   from the system date.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FestivarDateRangePickerDialog(
    initialStart: LocalDate?,
    initialEnd: LocalDate?,
    onConfirm: (range: Pair<LocalDate, LocalDate>?) -> Unit,
    onDismiss: () -> Unit,
    allowPast: Boolean = false,
    today: LocalDate = LocalDate.now(),
) {
  // The calendar refuses these days, so a range that starts on one of them opens empty.
  val first = initialStart?.takeIf { allowPast || !it.isBefore(today) }
  val last = first?.let { day -> initialEnd?.takeIf { !it.isBefore(day) } ?: day }
  val state =
      rememberDateRangePickerState(
          initialSelectedStartDateMillis = first?.toPickerMillis(),
          initialSelectedEndDateMillis = last?.toPickerMillis(),
          initialDisplayedMonthMillis = (first ?: today).toPickerMillis(),
          selectableDates = remember { selectableDays(today, allowPast) },
      )
  val start = state.selectedStartDateMillis?.toPickerDate()
  // The calendar leaves the end empty after one tap; for the form that day is also the end.
  val end = state.selectedEndDateMillis?.toPickerDate() ?: start

  Dialog(
      onDismissRequest = onDismiss,
      properties =
          DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
  ) {
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
      Column(Modifier.statusBarsPadding()) {
        DateRangePickerTopBar(
            showClear = start != null,
            onBack = onDismiss,
            onClear = { state.setSelection(null, null) },
        )
        DateRangeSummary(start, end)
        DateRangeCalendar(state, Modifier.weight(1f))
        FixedBottomBar {
          DateRangeSaveButton {
            onConfirm(if (start != null && end != null) start to end else null)
          }
        }
      }
    }
  }
}

/** The days the calendar accepts: all of them when [allowPast], else [today] and the later ones. */
@OptIn(ExperimentalMaterial3Api::class)
private fun selectableDays(today: LocalDate, allowPast: Boolean) =
    object : SelectableDates {
      // The calendar works in UTC milliseconds.
      override fun isSelectableDate(utcTimeMillis: Long) =
          allowPast || !utcTimeMillis.toPickerDate().isBefore(today)

      override fun isSelectableYear(year: Int) = allowPast || year >= today.year
    }

@Composable
private fun DateRangePickerTopBar(showClear: Boolean, onBack: () -> Unit, onClear: () -> Unit) {
  Row(
      Modifier.fillMaxWidth()
          .height(TopBarHeight)
          .padding(start = TopBarStartPadding, end = TopBarEndPadding),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(TopBarSpacing),
  ) {
    IconButton(onClick = onBack, Modifier.testTag(DateRangePickerTestTags.BACK_BUTTON)) {
      Icon(
          Icons.AutoMirrored.Outlined.ArrowBack,
          contentDescription = stringResource(R.string.date_range_picker_back),
      )
    }
    Text(
        stringResource(R.string.date_range_picker_title),
        style = MaterialTheme.typography.titleLarge,
        modifier = Modifier.weight(1f).testTag(DateRangePickerTestTags.TITLE),
    )
    if (showClear) {
      TextButton(
          onClick = onClear,
          colors =
              ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
          modifier = Modifier.testTag(DateRangePickerTestTags.CLEAR_BUTTON),
      ) {
        Text(
            stringResource(R.string.date_range_picker_clear),
            style = MaterialTheme.typography.labelLarge,
        )
      }
    }
  }
}

/**
 * The chosen days on one line, or a hint while there are none. Display only. The days shorten
 * before the number of days does.
 */
@Composable
private fun DateRangeSummary(start: LocalDate?, end: LocalDate?) {
  val muted = MaterialTheme.colorScheme.onSurfaceVariant
  Row(
      Modifier.fillMaxWidth()
          .padding(
              start = SummaryStartPadding,
              top = SummaryTopPadding,
              end = SummaryEndPadding,
              bottom = SummaryBottomPadding,
          )
          .testTag(DateRangePickerTestTags.SUMMARY),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(SummarySpacing),
  ) {
    Icon(
        Icons.Outlined.CalendarToday,
        contentDescription = null,
        modifier = Modifier.size(SummaryIconSize),
        tint = muted,
    )
    if (start == null || end == null) {
      Text(
          stringResource(R.string.date_range_picker_hint),
          style = MaterialTheme.typography.bodyLarge,
          color = muted,
      )
    } else {
      val count = ChronoUnit.DAYS.between(start, end).toInt() + 1
      val counted = pluralStringResource(R.plurals.date_range_picker_days, count, count)
      Text(
          formatDateRange(start, end, stringResource(R.string.date_range_join)),
          style = MaterialTheme.typography.labelLarge,
          color = MaterialTheme.colorScheme.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f, fill = false),
      )
      Text(
          "· $counted",
          style = MaterialTheme.typography.bodyLarge,
          color = muted,
          maxLines = 1,
          softWrap = false,
          // A screen reader would read the dot out loud.
          modifier = Modifier.semantics { contentDescription = counted },
      )
    }
  }
}

/**
 * The calendar in a white card. Today is ringed in the error colour, never filled.
 *
 * The side margin of the card gives way first on a narrow phone, so that the calendar keeps its
 * full size on a 360dp one; the margin is gone at that width.
 */
@Composable
private fun DateRangeCalendar(state: DateRangePickerState, modifier: Modifier) {
  BoxWithConstraints(modifier.fillMaxWidth()) {
    val margin = ((maxWidth - MATERIAL_CALENDAR_WIDTH) / 2).coerceIn(0.dp, CALENDAR_MARGIN)
    DateRangeCalendarCard(
        state,
        Modifier.fillMaxSize()
            .padding(start = margin, end = margin, bottom = CalendarBottomPadding),
    )
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DateRangeCalendarCard(state: DateRangePickerState, modifier: Modifier) {
  val scheme = MaterialTheme.colorScheme
  Surface(
      modifier = modifier,
      shape = RoundedCornerShape(CalendarCornerRadius),
      color = scheme.surfaceBright,
      border = BorderStroke(CalendarBorderWidth, scheme.outlineVariant),
  ) {
    // Material's calendar is 360dp wide whatever the room it gets, so a phone narrower than that
    // would cut off its last column. It is drawn at that size and scaled down to fit: the days then
    // get smaller than 48dp, which is the price of showing the whole month.
    BoxWithConstraints(contentAlignment = Alignment.Center) {
      val scale = minOf(1f, maxWidth / MATERIAL_CALENDAR_WIDTH)
      val pickerModifier =
          if (scale == 1f) Modifier
          else
              Modifier.requiredSize(MATERIAL_CALENDAR_WIDTH, maxHeight / scale).graphicsLayer {
                scaleX = scale
                scaleY = scale
              }
      DateRangePickerCalendar(state, pickerModifier)
    }
  }
}

/** Material's range picker without its own header, in the colours of the design. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DateRangePickerCalendar(state: DateRangePickerState, modifier: Modifier) {
  DateRangePicker(
      state = state,
      modifier = modifier.testTag(DateRangePickerTestTags.CALENDAR),
      title = null,
      headline = null,
      showModeToggle = false,
      colors = calendarColors(),
  )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun calendarColors(): DatePickerColors {
  val scheme = MaterialTheme.colorScheme
  return DatePickerDefaults.colors(
      containerColor = scheme.surfaceBright,
      todayContentColor = scheme.error,
      todayDateBorderColor = scheme.error,
      selectedDayContainerColor = scheme.primary,
      selectedDayContentColor = scheme.onPrimary,
      dayInSelectionRangeContainerColor = scheme.primaryContainer,
      dayInSelectionRangeContentColor = scheme.onSurface,
      disabledDayContentColor = scheme.onSurface.copy(alpha = DISABLED_ALPHA),
      disabledSelectedDayContentColor = scheme.onSurface.copy(alpha = DISABLED_ALPHA),
  )
}

/** The primary button that saves the days, or no dates while no day is chosen. */
@Composable
private fun DateRangeSaveButton(onClick: () -> Unit) {
  val scheme = MaterialTheme.colorScheme
  Button(
      onClick = onClick,
      shape = RoundedCornerShape(SaveButtonCornerRadius),
      colors =
          ButtonDefaults.buttonColors(
              containerColor = scheme.primary,
              contentColor = scheme.onPrimary,
          ),
      modifier =
          Modifier.fillMaxWidth()
              .height(SaveButtonHeight)
              .testTag(DateRangePickerTestTags.SAVE_BUTTON),
  ) {
    Text(
        stringResource(R.string.date_range_picker_save),
        style = MaterialTheme.typography.labelLarge,
    )
  }
}

@Preview(name = "Past days refused")
@Composable
internal fun FestivarDateRangePickerDialogPreview() {
  AppTheme {
    FestivarDateRangePickerDialog(
        initialStart = LocalDate.now().plusDays(9),
        initialEnd = LocalDate.now().plusDays(15),
        onConfirm = {},
        onDismiss = {},
    )
  }
}

@Preview(name = "Past days allowed")
@Composable
internal fun FestivarDateRangePickerDialogPastAllowedPreview() {
  AppTheme {
    FestivarDateRangePickerDialog(
        initialStart = LocalDate.now().minusDays(3),
        initialEnd = LocalDate.now().plusDays(2),
        onConfirm = {},
        onDismiss = {},
        allowPast = true,
    )
  }
}
