// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.chat

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.People
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.android.festivar.R
import com.android.festivar.model.event.Event
import com.android.festivar.model.user.User
import com.android.festivar.ui.components.RetryButton
import com.android.festivar.ui.components.datetime.formatEventDateAndLocation
import com.android.festivar.ui.components.forms.FestivarFieldError
import com.android.festivar.ui.components.forms.FestivarFieldWithError
import com.android.festivar.ui.components.forms.FestivarTextField
import com.android.festivar.ui.components.people.Avatar
import com.android.festivar.ui.event.details.labelRes

/** Corner radius of the form's buttons and member picker card. */
private val ControlCornerRadius = 12.dp

/** Horizontal padding of the form content, submit button and member sheet. */
private val ScreenHorizontalPadding = 16.dp

/** Vertical padding around the full-width buttons. */
private val ButtonVerticalPadding = 12.dp

/** Height of the full-width buttons. */
private val ButtonHeight = 52.dp

/** Size of the loading indicators. */
private val ProgressIndicatorSize = 20.dp

/** Stroke width of the loading indicators. */
private val ProgressStrokeWidth = 2.dp

/** Vertical padding of the scrollable form content. */
private val ContentVerticalPadding = 8.dp

/** Space between the sections of the form. */
private val SectionSpacing = 16.dp

/** Space between the event title and its date and location. */
private val EventInfoSpacing = 4.dp

/** Inner padding of the member picker card. */
private val PickerCardPadding = 16.dp

/** Horizontal padding of the member picker card's texts. */
private val PickerTextHorizontalPadding = 12.dp

/** Space between the member picker card's title and summary. */
private val PickerTextSpacing = 2.dp

/** Vertical padding of a selected member summary row. */
private val MemberSummaryVerticalPadding = 4.dp

/** Space between a member's avatar and their name. */
private val MemberTextStartPadding = 12.dp

/** Maximum height of the member selection sheet. */
private val MemberSheetMaxHeight = 640.dp

/** Space above the member sheet's hint. */
private val MemberSheetHintTopPadding = 4.dp

/** Vertical padding around the member sheet's selected count. */
private val MemberCountVerticalPadding = 8.dp

/** Vertical padding of a member choice row. */
private val MemberChoiceVerticalPadding = 8.dp

/** Test tags for [ChatFormContent]. */
object ChatFormTestTags {
  const val BACK_BUTTON = "chatFormBackButton"
  const val TITLE = "chatFormTitle"
  const val NAME_FIELD = "chatFormNameField"
  const val NAME_ERROR = "chatFormNameError"
  const val MEMBERS_PICKER = "chatFormMembersPicker"
  const val MEMBER_SHEET = "chatFormMemberSheet"
  const val MEMBER_COUNT = "chatFormMemberCount"
  const val MEMBER_ROW_PREFIX = "chatFormMember-"
  const val SAVE_ERROR = "chatFormSaveError"
  const val SUBMIT = "chatFormSubmit"
}

/** The strings that vary between creating and editing a chat. */
data class ChatFormLabels(
    @param:StringRes val title: Int,
    @param:StringRes val submit: Int,
    @param:StringRes val description: Int,
    @param:StringRes val memberHint: Int,
)

/**
 * Stateless chat form shared by create and edit screens.
 *
 * [selectedMemberIds] contains all selected members, including [pinnedMemberIds]. A pinned member
 * is shown as selected and cannot be removed from the form.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatFormContent(
    form: ChatFormState,
    event: Event?,
    members: List<User>,
    selectedMemberIds: Set<String>,
    pinnedMemberIds: Set<String>,
    isLoading: Boolean,
    isEditable: Boolean,
    isSaving: Boolean,
    canSubmit: Boolean,
    errorMessage: Int?,
    showRetry: Boolean,
    labels: ChatFormLabels,
    onBack: () -> Unit,
    onNameChange: (String) -> Unit,
    onToggleMember: (String) -> Unit,
    onRetryLoad: () -> Unit,
    onSubmit: () -> Unit,
    modifier: Modifier = Modifier,
) {
  var showMemberSheet by remember { mutableStateOf(false) }

  Scaffold(
      modifier = modifier,
      containerColor = MaterialTheme.colorScheme.background,
      topBar = {
        TopAppBar(
            title = {
              Text(
                  text = stringResource(labels.title),
                  modifier = Modifier.testTag(ChatFormTestTags.TITLE),
              )
            },
            navigationIcon = {
              IconButton(
                  onClick = onBack,
                  enabled = !isSaving,
                  modifier = Modifier.testTag(ChatFormTestTags.BACK_BUTTON),
              ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                    contentDescription = stringResource(R.string.chat_form_back),
                )
              }
            },
            colors =
                TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
        )
      },
      bottomBar = {
        Column {
          errorMessage?.let {
            FestivarFieldError(
                message = stringResource(it),
                modifier = Modifier.testTag(ChatFormTestTags.SAVE_ERROR),
            )
          }
          Button(
              onClick = onSubmit,
              enabled = canSubmit,
              shape = RoundedCornerShape(ControlCornerRadius),
              colors =
                  ButtonDefaults.buttonColors(
                      disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                      disabledContentColor = MaterialTheme.colorScheme.onSurface,
                  ),
              modifier =
                  Modifier.fillMaxWidth()
                      .padding(
                          horizontal = ScreenHorizontalPadding,
                          vertical = ButtonVerticalPadding,
                      )
                      .height(ButtonHeight)
                      .testTag(ChatFormTestTags.SUBMIT),
          ) {
            if (isSaving) {
              CircularProgressIndicator(
                  modifier = Modifier.height(ProgressIndicatorSize),
                  color = LocalContentColor.current,
                  strokeWidth = ProgressStrokeWidth,
              )
            } else {
              Text(stringResource(labels.submit), style = MaterialTheme.typography.labelLarge)
            }
          }
        }
      },
  ) { padding ->
    Column(
        modifier =
            Modifier.fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = ScreenHorizontalPadding, vertical = ContentVerticalPadding),
        verticalArrangement = Arrangement.spacedBy(SectionSpacing),
    ) {
      event?.let {
        Column(verticalArrangement = Arrangement.spacedBy(EventInfoSpacing)) {
          Text(it.title, style = MaterialTheme.typography.titleMedium)
          Text(
              formatEventDateAndLocation(it),
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
      Text(
          text = stringResource(labels.description),
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      FestivarFieldWithError(form.nameError, ChatFormTestTags.NAME_ERROR) {
        FestivarTextField(
            value = form.name,
            onValueChange = onNameChange,
            label = stringResource(R.string.chat_form_name_label),
            enabled = isEditable && !isSaving,
            isError = form.nameError != null,
            maxLength = com.android.festivar.model.chat.CHAT_NAME_MAX_LENGTH,
            modifier = Modifier.testTag(ChatFormTestTags.NAME_FIELD),
        )
      }

      Card(
          onClick = { showMemberSheet = true },
          enabled = event != null && isEditable && !isLoading && !isSaving,
          shape = RoundedCornerShape(ControlCornerRadius),
          modifier = Modifier.fillMaxWidth().testTag(ChatFormTestTags.MEMBERS_PICKER),
      ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(PickerCardPadding),
            verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(
              imageVector = Icons.Outlined.People,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Column(
              modifier = Modifier.weight(1f).padding(horizontal = PickerTextHorizontalPadding),
              verticalArrangement = Arrangement.spacedBy(PickerTextSpacing),
          ) {
            Text(
                stringResource(R.string.chat_form_members),
                style = MaterialTheme.typography.titleSmall,
            )
            Text(
                text =
                    when {
                      isLoading || (event == null && errorMessage == null) ->
                          stringResource(R.string.chat_form_loading_members)
                      members.isEmpty() -> stringResource(R.string.chat_form_members_unavailable)
                      selectedMemberIds.none { it !in pinnedMemberIds } ->
                          stringResource(R.string.chat_form_choose_members)
                      else ->
                          pluralStringResource(
                              R.plurals.chat_form_members_selected,
                              selectedMemberIds.size,
                              selectedMemberIds.size,
                          )
                    },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          if (isLoading || (event == null && errorMessage == null)) {
            CircularProgressIndicator(
                modifier = Modifier.height(ProgressIndicatorSize),
                strokeWidth = ProgressStrokeWidth,
            )
          } else {
            Icon(
                imageVector = Icons.Outlined.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }

      val hasAdditionalMembers = selectedMemberIds.any { it !in pinnedMemberIds }
      val selectedMembers =
          if (hasAdditionalMembers) members.filter { it.uid in selectedMemberIds } else emptyList()
      if (selectedMembers.isEmpty() && event != null) {
        Text(
            text = stringResource(labels.memberHint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      } else {
        selectedMembers.forEachIndexed { index, user ->
          ChatMemberSummary(user = user, event = event)
          if (index < selectedMembers.lastIndex) HorizontalDivider()
        }
      }

      if (showRetry) {
        RetryButton(onClick = onRetryLoad)
      }
    }
  }

  if (showMemberSheet && event != null) {
    ChatMemberSelectionSheet(
        members = members,
        event = event,
        selectedMemberIds = selectedMemberIds,
        pinnedMemberIds = pinnedMemberIds,
        isEditable = isEditable && !isSaving,
        memberHint = labels.memberHint,
        onToggleMember = onToggleMember,
        onDismiss = { showMemberSheet = false },
    )
  }
}

@Composable
private fun ChatMemberSummary(user: User, event: Event?) {
  Row(
      modifier = Modifier.fillMaxWidth().padding(vertical = MemberSummaryVerticalPadding),
      verticalAlignment = Alignment.CenterVertically,
  ) {
    Avatar(user)
    Column(modifier = Modifier.weight(1f).padding(start = MemberTextStartPadding)) {
      Text(
          text = user.fullName(),
          style = MaterialTheme.typography.bodyMedium,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
      )
      event?.let {
        Text(
            text = stringResource(it.roleOf(user.uid).labelRes()),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChatMemberSelectionSheet(
    members: List<User>,
    event: Event,
    selectedMemberIds: Set<String>,
    pinnedMemberIds: Set<String>,
    isEditable: Boolean,
    @StringRes memberHint: Int,
    onToggleMember: (String) -> Unit,
    onDismiss: () -> Unit,
) {
  ModalBottomSheet(
      onDismissRequest = onDismiss,
      sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
      modifier = Modifier.testTag(ChatFormTestTags.MEMBER_SHEET),
  ) {
    Column(
        modifier =
            Modifier.fillMaxWidth()
                .heightIn(max = MemberSheetMaxHeight)
                .padding(horizontal = ScreenHorizontalPadding),
    ) {
      Text(
          text = stringResource(R.string.chat_form_choose_members),
          style = MaterialTheme.typography.titleLarge,
      )
      Text(
          text = stringResource(memberHint),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.padding(top = MemberSheetHintTopPadding),
      )
      Text(
          text =
              pluralStringResource(
                  R.plurals.chat_form_members_selected,
                  selectedMemberIds.size,
                  selectedMemberIds.size,
              ),
          style = MaterialTheme.typography.bodySmall,
          modifier =
              Modifier.padding(
                      top = MemberCountVerticalPadding,
                      bottom = MemberCountVerticalPadding,
                  )
                  .testTag(ChatFormTestTags.MEMBER_COUNT),
      )
      LazyColumn(modifier = Modifier.weight(1f, fill = false)) {
        items(members, key = User::uid) { user ->
          val isPinned = user.uid in pinnedMemberIds
          ChatMemberChoice(
              user = user,
              event = event,
              selected = user.uid in selectedMemberIds,
              enabled = isEditable && !isPinned,
              onClick = { onToggleMember(user.uid) },
          )
        }
      }
      Button(
          onClick = onDismiss,
          shape = RoundedCornerShape(ControlCornerRadius),
          modifier =
              Modifier.fillMaxWidth()
                  .padding(vertical = ButtonVerticalPadding)
                  .height(ButtonHeight),
      ) {
        Text(stringResource(R.string.chat_form_done))
      }
    }
  }
}

@Composable
private fun ChatMemberChoice(
    user: User,
    event: Event,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
  Row(
      modifier =
          Modifier.fillMaxWidth()
              .clickable(enabled = enabled, onClick = onClick)
              .padding(vertical = MemberChoiceVerticalPadding)
              .testTag("${ChatFormTestTags.MEMBER_ROW_PREFIX}${user.uid}"),
      verticalAlignment = Alignment.CenterVertically,
  ) {
    Avatar(user)
    Column(modifier = Modifier.weight(1f).padding(start = MemberTextStartPadding)) {
      Text(user.fullName(), style = MaterialTheme.typography.bodyMedium)
      Text(
          text = stringResource(event.roleOf(user.uid).labelRes()),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    Checkbox(checked = selected, onCheckedChange = null, enabled = enabled)
  }
}

private fun User.fullName(): String =
    listOf(name, surname).filter(String::isNotBlank).joinToString(" ").ifBlank { email }

@Preview(showBackground = true)
@Composable
internal fun ChatFormContentPreview() {
  ChatFormPreview()
}
