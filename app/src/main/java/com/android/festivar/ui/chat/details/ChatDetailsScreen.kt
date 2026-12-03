// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.chat.details

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.android.festivar.R
import com.android.festivar.model.chat.Chat
import com.android.festivar.model.event.role.Role
import com.android.festivar.model.user.User
import com.android.festivar.ui.components.RetryButton
import com.android.festivar.ui.components.dialogs.FestivarConfirmDialog
import com.android.festivar.ui.components.layout.DeleteMenuItem
import com.android.festivar.ui.components.layout.EditDeleteMenu
import com.android.festivar.ui.components.people.UserList
import com.android.festivar.ui.components.states.NoticeSnackbar
import com.android.festivar.ui.event.details.labelRes
import com.android.festivar.ui.theme.AppTheme

object ChatDetailsScreenTestTags {
  const val BACK_BUTTON = "chatDetailsBackButton"
  const val TITLE = "chatDetailsTitle"
  const val MORE_BUTTON = "chatDetailsMoreButton"
  const val EDIT_CHAT = "chatDetailsEditChat"
  const val DELETE_CHAT = "chatDetailsDeleteChat"
  const val MEMBER_COUNT = "chatDetailsMemberCount"
  const val LOADING = "chatDetailsLoading"
  const val ERROR_MESSAGE = "chatDetailsErrorMessage"
  const val DELETE_DIALOG = "chatDetailsDeleteDialog"
  const val DELETE_CONFIRM_BUTTON = "chatDetailsDeleteConfirmButton"
  const val DELETE_DISMISS_BUTTON = "chatDetailsDeleteDismissButton"
  const val ACTION_ERROR = "chatDetailsActionError"
  const val ACTION_ERROR_DISMISS = "chatDetailsActionErrorDismiss"
}

/**
 * Screen showing a chat: its name in the top bar, the number of its members and the members with
 * their role. A user whose role may edit the chat gets a menu to edit or delete it. The chat is
 * fetched again every time the screen comes back to the front, e.g. after editing it.
 *
 * A user who may not see the chat leaves the screen, and so does everyone once the chat is deleted.
 *
 * @param viewModel The ViewModel providing the chat, its members and the user's permissions.
 * @param onBack Called when the user clicks on the back arrow, or when they may not see the chat.
 * @param onEditChat Called with the identifier of the chat when the user picks "Edit chat".
 * @param onChatDeleted Called once the chat is deleted.
 * @param modifier The [Modifier] applied to the screen.
 */
@Composable
fun ChatDetailsScreen(
    viewModel: ChatDetailsViewModel,
    onBack: () -> Unit,
    onEditChat: (chatId: String) -> Unit,
    onChatDeleted: () -> Unit,
    modifier: Modifier = Modifier,
) {
  val uiState by viewModel.uiState.collectAsState()
  val currentOnChatDeleted by rememberUpdatedState(onChatDeleted)

  LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.load() }
  LaunchedEffect(uiState.isDeleted) { if (uiState.isDeleted) currentOnChatDeleted() }
  val canSeeChat = uiState.permissions.canSeeChat
  LaunchedEffect(canSeeChat) { if (!canSeeChat) onBack() }

  ChatDetailsContent(
      uiState = uiState,
      modifier = modifier,
      onBack = onBack,
      onEditChat = onEditChat,
      onDeleteChat = viewModel::deleteChat,
      onRetry = viewModel::load,
      onErrorShown = viewModel::clearError,
  )
}

/**
 * Stateless content of the [ChatDetailsScreen], displaying the given [uiState]. The menu is shown
 * only if [ChatDetailsPermissions.canEditChat] of [uiState] is `true` and the chat is not being
 * deleted, and its delete item only if [ChatDetailsUIState.canDelete] is `true`.
 *
 * @param uiState The state to display.
 * @param modifier The [Modifier] applied to the screen.
 * @param onBack Called when the user clicks on the back arrow.
 * @param onEditChat Called with the identifier of the chat when the user picks "Edit chat".
 * @param onDeleteChat Called when the user confirms the deletion of the chat.
 * @param onRetry Called when the user clicks on "Retry" after the chat failed to load.
 * @param onErrorShown Called when the user dismisses the notice of a failure.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatDetailsContent(
    uiState: ChatDetailsUIState,
    modifier: Modifier = Modifier,
    onBack: () -> Unit = {},
    onEditChat: (chatId: String) -> Unit = {},
    onDeleteChat: () -> Unit = {},
    onRetry: () -> Unit = {},
    onErrorShown: () -> Unit = {},
) {
  val chat = uiState.chat
  var showDeleteConfirmation by rememberSaveable { mutableStateOf(false) }

  Scaffold(
      modifier = modifier,
      topBar = {
        TopAppBar(
            navigationIcon = {
              IconButton(
                  onClick = onBack,
                  modifier = Modifier.testTag(ChatDetailsScreenTestTags.BACK_BUTTON),
                  colors =
                      IconButtonDefaults.iconButtonColors(
                          containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                      ),
              ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                    contentDescription = stringResource(R.string.chat_details_navigate_back),
                    tint = MaterialTheme.colorScheme.onSurface,
                )
              }
            },
            title = {
              Text(
                  // The chat is null until the first load succeeds
                  text = chat?.name ?: stringResource(R.string.chat_details_title_fallback),
                  style = MaterialTheme.typography.titleLarge,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                  modifier = Modifier.testTag(ChatDetailsScreenTestTags.TITLE),
              )
            },
            actions = {
              if (chat != null && uiState.permissions.canEditChat && !uiState.isDeleting) {
                EditDeleteMenu(
                    moreActionsDescription = stringResource(R.string.chat_details_more_actions),
                    moreActionsTag = ChatDetailsScreenTestTags.MORE_BUTTON,
                    editLabel = stringResource(R.string.chat_details_edit_chat),
                    editTag = ChatDetailsScreenTestTags.EDIT_CHAT,
                    onEdit = { onEditChat(chat.chatId) },
                    delete =
                        if (uiState.canDelete) {
                          DeleteMenuItem(
                              label = stringResource(R.string.chat_details_delete_chat),
                              testTag = ChatDetailsScreenTestTags.DELETE_CHAT,
                              onClick = { showDeleteConfirmation = true },
                          )
                        } else null,
                )
              }
            },
        )
      },
      snackbarHost = {
        if (chat != null && uiState.errorMsg != null) {
          NoticeSnackbar(
              message = stringResource(uiState.errorMsg),
              actionLabel = stringResource(R.string.action_dismiss),
              onAction = onErrorShown,
              modifier =
                  Modifier.padding(horizontal = 20.dp)
                      .testTag(ChatDetailsScreenTestTags.ACTION_ERROR),
              actionModifier = Modifier.testTag(ChatDetailsScreenTestTags.ACTION_ERROR_DISMISS),
          )
        }
      },
  ) { padding ->
    when {
      chat != null -> Members(uiState.members, Modifier.fillMaxSize().padding(padding))
      uiState.errorMsg != null && !uiState.isLoading ->
          Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(horizontal = 32.dp),
            ) {
              Text(
                  text = stringResource(uiState.errorMsg),
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.error,
                  textAlign = TextAlign.Center,
                  modifier = Modifier.testTag(ChatDetailsScreenTestTags.ERROR_MESSAGE),
              )
              RetryButton(onClick = onRetry)
            }
          }
      else ->
          Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.testTag(ChatDetailsScreenTestTags.LOADING),
            )
          }
    }
  }

  if (showDeleteConfirmation && chat != null) {
    FestivarConfirmDialog(
        title = stringResource(R.string.chat_details_delete_confirmation_title, chat.name),
        message = stringResource(R.string.chat_details_delete_confirmation_message),
        confirmText = stringResource(R.string.chat_details_delete_confirm),
        dismissText = stringResource(R.string.chat_details_keep_chat),
        onConfirm = {
          showDeleteConfirmation = false
          onDeleteChat()
        },
        onDismiss = { showDeleteConfirmation = false },
        modifier = Modifier.testTag(ChatDetailsScreenTestTags.DELETE_DIALOG),
        confirmModifier = Modifier.testTag(ChatDetailsScreenTestTags.DELETE_CONFIRM_BUTTON),
        dismissModifier = Modifier.testTag(ChatDetailsScreenTestTags.DELETE_DISMISS_BUTTON),
    )
  }
}

/** The number of [members], then their list, each with their role under their name. */
@Composable
private fun Members(members: List<ChatDetailsMember>, modifier: Modifier = Modifier) {
  // Not a composable lambda in UserList, so the lines are computed here
  val supporting = members.associate { member ->
    val roleLabel = member.role?.let { stringResource(it.labelRes()) }
    member.user.uid to
        when {
          roleLabel == null -> null
          member.isCurrentUser -> stringResource(R.string.chat_details_member_role_you, roleLabel)
          else -> roleLabel
        }
  }
  Column(modifier) {
    Text(
        text = pluralStringResource(R.plurals.join_event_members, members.size, members.size),
        style = MaterialTheme.typography.titleMedium,
        modifier =
            Modifier.padding(start = 24.dp, end = 24.dp, top = 8.dp)
                .testTag(ChatDetailsScreenTestTags.MEMBER_COUNT),
    )
    UserList(
        users = members.map { it.user },
        modifier = Modifier.weight(1f),
        supportingText = { supporting[it.uid] },
    )
  }
}

private val previewMembers =
    listOf(
        ChatDetailsMember(User("lea", "Léa", "Martin"), Role.ADMIN, isCurrentUser = true),
        ChatDetailsMember(User("marie", "Marie", "Daron"), Role.ADMIN),
        ChatDetailsMember(User("noah", "Noah", "Favre"), Role.TEAM_LEAD),
        ChatDetailsMember(User("camille", "Camille", "Roy"), Role.STAFF),
    )

private fun previewState(permissions: ChatDetailsPermissions) =
    ChatDetailsUIState(
        chat = Chat("bar", "event-1", name = "Bar crew"),
        members = previewMembers,
        permissions = permissions,
        isLoading = false,
    )

@Preview(showBackground = true, widthDp = 412, heightDp = 915)
@Composable
internal fun ChatDetailsOrganizerPreview() {
  AppTheme {
    ChatDetailsContent(
        previewState(ChatDetailsPermissions(canEditChat = true, canDeleteChat = true))
    )
  }
}

@Preview(showBackground = true, widthDp = 412, heightDp = 915)
@Composable
internal fun ChatDetailsVolunteerPreview() {
  AppTheme { ChatDetailsContent(previewState(ChatDetailsPermissions())) }
}

@Preview(showBackground = true, widthDp = 412, heightDp = 915)
@Composable
internal fun ChatDetailsLoadErrorPreview() {
  AppTheme {
    ChatDetailsContent(
        ChatDetailsUIState(isLoading = false, errorMsg = R.string.chat_details_load_failed)
    )
  }
}
