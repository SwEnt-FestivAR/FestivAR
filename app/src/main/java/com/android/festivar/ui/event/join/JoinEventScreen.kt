// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.event.join

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.android.festivar.R
import com.android.festivar.model.event.JOIN_CODE_LENGTH
import com.android.festivar.ui.components.datetime.formatDate
import com.android.festivar.ui.components.datetime.formatTime
import com.android.festivar.ui.components.forms.FormBackHandling
import com.android.festivar.ui.components.offline.LocalIsOnline
import com.android.festivar.ui.components.offline.OfflineReason
import com.android.festivar.ui.components.offline.OnlineOnly
import com.android.festivar.ui.theme.AppTheme
import java.time.ZoneId
import java.time.ZonedDateTime

/** The horizontal space between the edges of the screen and its content. */
private val ScreenHorizontalPadding = 12.dp

/** The space between the title and the subtitle. */
private val TitleSubtitleSpacing = 8.dp

/** The space between the subtitle and the code cells. */
private val SubtitleCodeSpacing = 24.dp

/** The space between two code cells. */
private val CodeCellSpacing = 8.dp

/** The opacity Material gives to disabled content. */
private const val DISABLED_CONTENT_ALPHA = 0.38f

/** The height of a code cell. */
private val CodeCellHeight = 60.dp

/** The border width of the code cell the next character goes in. */
private val ActiveCellBorderWidth = 2.dp

/** The border width of the other code cells. */
private val CellBorderWidth = 1.dp

/** The corner radius of a code cell. */
private val CodeCellCornerRadius = 12.dp

/** The space between the code cells and the results under them. */
private val CodeResultsSpacing = 16.dp

/** The space under the message saying several events match. */
private val SeveralMessageSpacing = 8.dp

/** The space under each matched event card. */
private val FoundCardSpacing = 12.dp

/** The space above the error message. */
private val ErrorMessageSpacing = 8.dp

/** The corner radius of a matched event card. */
private val FoundCardCornerRadius = 16.dp

/** The space inside a matched event card. */
private val FoundCardPadding = 16.dp

/** The space above the join button of a matched event card. */
private val JoinButtonTopSpacing = 12.dp

/** The height of the join button. */
private val JoinButtonHeight = 48.dp

/** The corner radius of the join button. */
private val JoinButtonCornerRadius = 8.dp

/** Test tags of the join event screen. */
object JoinEventScreenTestTags {
  const val BACK = "joinEventBack"
  const val TITLE = "joinEventTitle"
  const val CODE_INPUT = "joinEventCodeInput"
  const val SEVERAL = "joinEventSeveral"
  const val LOOKING_UP = "joinEventLookingUp"
  const val NOT_FOUND = "joinEventNotFound"
  const val ERROR_MESSAGE = "joinEventError"

  fun cell(i: Int) = "joinEventCodeCell$i"

  fun result(eventId: String) = "joinEventResult$eventId"

  fun resultName(eventId: String) = "joinEventResultName$eventId"

  fun resultLine(eventId: String) = "joinEventResultLine$eventId"

  /** The line telling the person they already belong to the event [eventId]. */
  fun alreadyMember(eventId: String) = "joinEventAlreadyMember$eventId"

  fun join(eventId: String) = "joinEventJoin$eventId"
}

/**
 * Joins an event by the six character code its organizer shared.
 *
 * Collects the state of [viewModel], hands it to [JoinEventContent], and calls [onOpenEvent] with
 * the event id once the join succeeded. Back does nothing while a join runs.
 */
@Composable
fun JoinEventScreen(
    viewModel: JoinEventViewModel,
    onBack: () -> Unit = {},
    onOpenEvent: (eventId: String) -> Unit = {},
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  LaunchedEffect(uiState.joinedEventId) {
    uiState.joinedEventId?.let {
      onOpenEvent(it)
      viewModel.onEventOpened()
    }
  }
  // Back does nothing while a join runs: leaving would not stop it.
  FormBackHandling(isSaving = { viewModel.uiState.value.isJoining }, onBack = onBack) { requestBack
    ->
    JoinEventContent(
        state = uiState,
        onBack = requestBack,
        onCode = viewModel::setCode,
        onJoin = viewModel::join,
        requestFocusOnEntry = true,
        onBackOnline = viewModel::lookUpAgain,
    )
  }
}

/**
 * The stateless join screen: six code cells over one hidden text field, then one card per event the
 * code matched (or a not found line), each with its own Join button since two events can share a
 * code. [onJoin] gets the id of the tapped card. The code field takes focus on entry only when
 * [requestFocusOnEntry] is set, which [JoinEventScreen] does.
 *
 * Offline, the code field, its cells and the card buttons are disabled, with one "Needs a
 * connection." under the code; the typed code and the cards already found stay, but the progress
 * mark, the not found line and the lookup error are hidden, since offline they would be wrong or
 * meaningless. [onBackOnline] is called when the connection comes back after the app went offline
 * while the screen was open; the code field then gets its focus and the keyboard back.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JoinEventContent(
    state: JoinEventUIState,
    onBack: () -> Unit,
    onCode: (String) -> Unit,
    onJoin: (eventId: String) -> Unit,
    requestFocusOnEntry: Boolean = false,
    onBackOnline: () -> Unit = {},
) {
  val focus = remember { FocusRequester() }
  LaunchedEffect(Unit) { if (requestFocusOnEntry) focus.requestFocus() }
  val keyboard = LocalSoftwareKeyboardController.current
  val isOnline = LocalIsOnline.current
  // A failed join leaves the field disabled then enabled again, which drops its focus and closes
  // the keyboard; give both back so the person can retry without tapping a cell. Not offline: the
  // field stays greyed out, and the reconnection below gives them back.
  LaunchedEffect(state.isJoining, state.errorRes) {
    if (!state.isJoining && state.errorRes != null && isOnline) {
      focus.requestFocus()
      keyboard?.show()
    }
  }
  // Offline greys the code field out, which drops its focus. Back online, the code is looked up
  // again and the field gets its focus and the keyboard back. Keyed on isOnline, so it runs once
  // the field is enabled again; not at a first composition online, which is no reconnection.
  var wentOffline by remember { mutableStateOf(false) }
  LaunchedEffect(isOnline) {
    if (!isOnline) {
      wentOffline = true
    } else if (wentOffline) {
      onBackOnline()
      focus.requestFocus()
      keyboard?.show()
    }
  }
  val codeFieldLabel = stringResource(R.string.join_event_code_field)
  val codeSoFar =
      if (state.code.isEmpty()) stringResource(R.string.join_event_code_empty)
      else stringResource(R.string.join_event_code_so_far, state.code)
  Scaffold(
      containerColor = MaterialTheme.colorScheme.surface,
      topBar = {
        TopAppBar(
            title = {},
            navigationIcon = {
              IconButton(
                  onClick = onBack,
                  modifier = Modifier.testTag(JoinEventScreenTestTags.BACK),
              ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                    contentDescription = stringResource(R.string.join_event_back),
                )
              }
            },
        )
      },
  ) { padding ->
    Column(
        Modifier.fillMaxSize()
            .padding(padding)
            .padding(horizontal = ScreenHorizontalPadding)
            .verticalScroll(rememberScrollState())
    ) {
      Text(
          text = stringResource(R.string.join_event_title),
          style = MaterialTheme.typography.headlineLarge,
          modifier = Modifier.testTag(JoinEventScreenTestTags.TITLE),
      )
      Spacer(Modifier.height(TitleSubtitleSpacing))
      Text(
          text = stringResource(R.string.join_event_subtitle),
          style = MaterialTheme.typography.bodyLarge,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Spacer(Modifier.height(SubtitleCodeSpacing))
      OnlineOnly(
          modifier = Modifier.fillMaxWidth(),
          reason = OfflineReason.NEEDS_SERVER,
      ) { online ->
        Box {
          BasicTextField(
              value = state.code,
              onValueChange = onCode,
              enabled = !state.isJoining && online,
              singleLine = true,
              keyboardOptions =
                  KeyboardOptions(
                      capitalization = KeyboardCapitalization.Characters,
                      keyboardType = KeyboardType.Ascii,
                      autoCorrectEnabled = false,
                  ),
              modifier =
                  Modifier.matchParentSize()
                      .alpha(0f)
                      .focusRequester(focus)
                      .semantics { contentDescription = codeFieldLabel }
                      .testTag(JoinEventScreenTestTags.CODE_INPUT),
          )
          Row(
              horizontalArrangement = Arrangement.spacedBy(CodeCellSpacing),
              modifier =
                  Modifier.semantics { contentDescription = codeSoFar }
                      // 0.38 is the opacity Material gives to disabled content (as EventLinkRow).
                      .alpha(if (online) 1f else DISABLED_CONTENT_ALPHA),
          ) {
            for (i in 0 until JOIN_CODE_LENGTH) {
              val active = i == state.code.length
              val cellLabel = stringResource(R.string.join_event_code_cell, i + 1)
              Box(
                  Modifier.weight(1f)
                      .height(CodeCellHeight)
                      .border(
                          if (active) ActiveCellBorderWidth else CellBorderWidth,
                          if (active) MaterialTheme.colorScheme.onSurface
                          else MaterialTheme.colorScheme.outline,
                          RoundedCornerShape(CodeCellCornerRadius),
                      )
                      .clickable(enabled = !state.isJoining && online) {
                        focus.requestFocus()
                        keyboard?.show()
                      }
                      .semantics {
                        role = Role.Button
                        contentDescription = cellLabel
                      }
                      .testTag(JoinEventScreenTestTags.cell(i)),
                  contentAlignment = Alignment.Center,
              ) {
                Text(
                    state.code.getOrNull(i)?.toString().orEmpty(),
                    style = MaterialTheme.typography.headlineMedium,
                )
              }
            }
          }
        }
      }
      Spacer(Modifier.height(CodeResultsSpacing))
      if (state.isLookingUp && isOnline) {
        val lookingUp = stringResource(R.string.join_event_looking_up)
        CircularProgressIndicator(
            modifier =
                Modifier.align(Alignment.CenterHorizontally)
                    .semantics { contentDescription = lookingUp }
                    .testTag(JoinEventScreenTestTags.LOOKING_UP),
            // The default colour is the lime of the theme, which does not show on the surface.
            color = MaterialTheme.colorScheme.onSurface,
        )
      }
      if (state.matches.size > 1) {
        Text(
            stringResource(R.string.join_event_several),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.testTag(JoinEventScreenTestTags.SEVERAL),
        )
        Spacer(Modifier.height(SeveralMessageSpacing))
      }
      state.matches.forEach { found ->
        FoundCard(found, enabled = !state.isJoining && isOnline, onJoin = { onJoin(found.id) })
        Spacer(Modifier.height(FoundCardSpacing))
      }
      if (state.notFound && isOnline) {
        Text(
            stringResource(R.string.join_event_not_found),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.testTag(JoinEventScreenTestTags.NOT_FOUND),
        )
      }
      state.errorRes
          ?.takeIf { isOnline }
          ?.let {
            Spacer(Modifier.height(ErrorMessageSpacing))
            Text(
                stringResource(it),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.testTag(JoinEventScreenTestTags.ERROR_MESSAGE),
            )
          }
    }
  }
}

/**
 * One matched event: its name, start and member count, and the button that joins it. When the
 * person already belongs to it, a line says so and the button opens the event instead.
 */
@Composable
private fun FoundCard(found: FoundEventUi, enabled: Boolean, onJoin: () -> Unit) {
  Column(
      Modifier.fillMaxWidth()
          .background(
              MaterialTheme.colorScheme.surfaceContainerLow,
              RoundedCornerShape(FoundCardCornerRadius),
          )
          .padding(FoundCardPadding)
          .testTag(JoinEventScreenTestTags.result(found.id))
  ) {
    Text(
        found.name,
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.testTag(JoinEventScreenTestTags.resultName(found.id)),
    )
    Text(
        stringResource(
            R.string.join_event_found_line,
            formatDate(found.start.toLocalDate()),
            formatTime(found.start.toLocalTime()),
            pluralStringResource(R.plurals.join_event_members, found.members, found.members),
        ),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.testTag(JoinEventScreenTestTags.resultLine(found.id)),
    )
    if (found.isMember) {
      Text(
          stringResource(R.string.join_event_already_member),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.testTag(JoinEventScreenTestTags.alreadyMember(found.id)),
      )
    }
    Spacer(Modifier.height(JoinButtonTopSpacing))
    Button(
        onClick = onJoin,
        enabled = enabled,
        modifier =
            Modifier.fillMaxWidth()
                .height(JoinButtonHeight)
                .testTag(JoinEventScreenTestTags.join(found.id)),
        shape = RoundedCornerShape(JoinButtonCornerRadius),
    ) {
      val label = if (found.isMember) R.string.join_event_open else R.string.join_event_join
      Text(text = stringResource(label))
    }
  }
}

@Preview
@Composable
private fun JoinEventContentPreview() {
  val previewStart = ZonedDateTime.of(2026, 10, 17, 10, 0, 0, 0, ZoneId.of("Europe/Zurich"))
  AppTheme {
    JoinEventContent(
        state =
            JoinEventUIState(
                code = "VIDY26",
                matches =
                    listOf(
                        FoundEventUi("e1", "Vidy Festival", previewStart, 12),
                        FoundEventUi("e2", "Vidy Afterparty", previewStart, 3, isMember = true),
                    ),
            ),
        onBack = {},
        onCode = {},
        onJoin = {},
    )
  }
}
