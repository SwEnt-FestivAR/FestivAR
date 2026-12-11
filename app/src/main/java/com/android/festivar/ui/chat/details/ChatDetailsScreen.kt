// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.chat.details

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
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
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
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
import com.android.festivar.ui.components.dialogs.FestivarConfirmDialog
import com.android.festivar.ui.components.layout.DeleteMenuItem
import com.android.festivar.ui.components.layout.EditDeleteMenu
import com.android.festivar.ui.components.offline.LocalIsOnline
import com.android.festivar.ui.components.people.UserList
import com.android.festivar.ui.components.people.defaultUserListName
import com.android.festivar.ui.components.states.EmptyState
import com.android.festivar.ui.components.states.NoticeSnackbar
import com.android.festivar.ui.components.states.RefreshableStateList
import com.android.festivar.ui.event.details.labelRes
import com.android.festivar.ui.theme.AppTheme
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach

/** Most lines the chat name takes in the header. */
private const val CHAT_NAME_MAX_LINES = 2

/** Horizontal padding of the action error snackbar. */
private val SnackbarHorizontalPadding = 20.dp

/** Horizontal padding of the header and the member count. */
private val ContentHorizontalPadding = 24.dp

/** Space above the header. */
private val HeaderTopPadding = 24.dp

/** Size of the round background behind the chat icon. */
private val ChatIconContainerSize = 72.dp

/** Size of the chat icon. */
private val ChatIconSize = 32.dp

/** Space between the chat icon and the chat name. */
private val IconToNameSpacing = 16.dp

/** Space between the chat name and the event title. */
private val NameToEventSpacing = 4.dp

/** Space below the header, before the member count. */
private val HeaderBottomSpacing = 12.dp

/** Space above the member count. */
private val MemberCountTopPadding = 8.dp

object ChatDetailsScreenTestTags {
  const val BACK_BUTTON = "chatDetailsBackButton"
  const val TITLE = "chatDetailsTitle"
  const val CHAT_NAME = "chatDetailsChatName"
  const val EVENT_NAME = "chatDetailsEventName"
  const val MORE_BUTTON = "chatDetailsMoreButton"
  const val EDIT_CHAT = "chatDetailsEditChat"
  const val DELETE_CHAT = "chatDetailsDeleteChat"
  const val MEMBER_COUNT = "chatDetailsMemberCount"
  const val DELETE_DIALOG = "chatDetailsDeleteDialog"
  const val DELETE_CONFIRM_BUTTON = "chatDetailsDeleteConfirmButton"
  const val DELETE_DISMISS_BUTTON = "chatDetailsDeleteDismissButton"
  const val ACTION_ERROR = "chatDetailsActionError"
  const val ACTION_ERROR_DISMISS = "chatDetailsActionErrorDismiss"
  const val GONE = "chatDetailsGone"
}

/**
 * Screen showing a chat: "Chat details" in the top bar, a header with the chat icon, its name and
 * its event title, the number of its members and the members with their role. A user whose role may
 * edit the chat gets a menu to edit or delete it. The chat is fetched again every time the screen
 * comes back to the front, e.g. after editing it, when the user swipes the screen down, and again
 * when the connection comes back.
 *
 * A user who may not see the chat leaves the screen, and so does everyone once the chat is deleted.
 * A chat or event that no longer exists shows a "Chat not found" state instead, with no menu.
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
  // Back online, the chat is read again, as it may have changed meanwhile. drop(1) skips the value
  // at the first composition, where ON_RESUME already loads. A chat edit still waiting to be sent
  // is shown online too (ChatRepositoryFirebase overlays it until the sync has sent it).
  // Keyed on Unit, the ViewModel read through rememberUpdatedState: the current one is always
  // called. launchIn makes the effect body return at once.
  val isOnline by rememberUpdatedState(LocalIsOnline.current)
  val currentViewModel by rememberUpdatedState(viewModel)
  LaunchedEffect(Unit) {
    snapshotFlow { isOnline }
        .drop(1)
        .filter { it }
        .onEach { currentViewModel.load() }
        .launchIn(this)
  }
  LaunchedEffect(uiState.isDeleted) { if (uiState.isDeleted) currentOnChatDeleted() }
  val canSeeChat = uiState.permissions.canSeeChat
  LaunchedEffect(canSeeChat) { if (!canSeeChat) onBack() }

  ChatDetailsContent(
      uiState = uiState,
      modifier = modifier,
      onBack = onBack,
      onEditChat = onEditChat,
      onDeleteChat = viewModel::deleteChat,
      onRefresh = viewModel::load,
      onErrorShown = viewModel::clearError,
  )
}

/**
 * Stateless content of the [ChatDetailsScreen], displaying the given [uiState]. The menu is shown
 * only if [ChatDetailsPermissions.canEditChat] of [uiState] is `true` and the chat is not being
 * deleted, and its delete item only if [ChatDetailsUIState.canDelete] is `true`. When
 * [ChatDetailsUIState.isGone] is `true`, the body is the "Chat not found" state.
 *
 * @param uiState The state to display.
 * @param modifier The [Modifier] applied to the screen.
 * @param onBack Called when the user clicks on the back arrow.
 * @param onEditChat Called with the identifier of the chat when the user picks "Edit chat".
 * @param onDeleteChat Called when the user confirms the deletion of the chat.
 * @param onRefresh Called when the user swipes the screen down or clicks on "Retry".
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
    onRefresh: () -> Unit = {},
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
                  text = stringResource(R.string.chat_details_title),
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
                  Modifier.padding(horizontal = SnackbarHorizontalPadding)
                      .testTag(ChatDetailsScreenTestTags.ACTION_ERROR),
              actionModifier = Modifier.testTag(ChatDetailsScreenTestTags.ACTION_ERROR_DISMISS),
          )
        }
      },
  ) { padding ->
    RefreshableStateList(
        isLoading = uiState.isLoading,
        hasNoItems = chat == null,
        errorMessage =
            if (uiState.hasLoadError) stringResource(R.string.chat_details_load_failed) else null,
        onRefresh = onRefresh,
        modifier = Modifier.fillMaxSize().padding(padding),
        // The header and the member list bring their own padding
        contentPadding = PaddingValues(),
        emptyState = {
          if (uiState.isGone) {
            EmptyState(
                icon = R.drawable.ic_groups,
                title = stringResource(R.string.chat_details_gone_title),
                subtitle = stringResource(R.string.chat_details_gone_subtitle),
                modifier = Modifier.testTag(ChatDetailsScreenTestTags.GONE),
            )
          }
        },
    ) {
      // The list calls this only with a chat shown: the check is for the smart cast
      if (chat != null) {
        // UserList scrolls its rows itself, so the page is as high as the list instead of page()
        item {
          Column(Modifier.fillParentMaxSize()) {
            ChatHeader(name = chat.name, eventTitle = uiState.eventTitle)
            Members(uiState.members, Modifier.weight(1f))
          }
        }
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

/**
 * The round chat icon, the [name] of the chat (two lines at most) and the [eventTitle] of its event
 * (one line), centred, so that a very long name leaves room for the members.
 */
@Composable
private fun ChatHeader(name: String, eventTitle: String) {
  Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      modifier =
          Modifier.fillMaxWidth()
              .padding(
                  start = ContentHorizontalPadding,
                  end = ContentHorizontalPadding,
                  top = HeaderTopPadding,
              ),
  ) {
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            Modifier.size(ChatIconContainerSize)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh, CircleShape),
    ) {
      Icon(
          painter = painterResource(R.drawable.ic_groups),
          contentDescription = null,
          tint = MaterialTheme.colorScheme.onSurface,
          modifier = Modifier.size(ChatIconSize),
      )
    }
    Spacer(Modifier.height(IconToNameSpacing))
    Text(
        text = name,
        style = MaterialTheme.typography.titleLarge,
        color = MaterialTheme.colorScheme.onSurface,
        textAlign = TextAlign.Center,
        maxLines = CHAT_NAME_MAX_LINES,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.testTag(ChatDetailsScreenTestTags.CHAT_NAME),
    )
    Spacer(Modifier.height(NameToEventSpacing))
    Text(
        text = eventTitle,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.testTag(ChatDetailsScreenTestTags.EVENT_NAME),
    )
    // The member count adds 8dp of padding above itself
    Spacer(Modifier.height(HeaderBottomSpacing))
  }
}

/**
 * The number of [members], then their list, each with their role under their name. The signed-in
 * member is followed by "(you)".
 */
@Composable
private fun Members(members: List<ChatDetailsMember>, modifier: Modifier = Modifier) {
  // Not composable lambdas in UserList, so the lines are computed here
  val roles = members.associate { member ->
    member.user.uid to member.role?.let { stringResource(it.labelRes()) }
  }
  val me = members.firstOrNull { it.isCurrentUser }?.user
  val myName = me?.let { stringResource(R.string.chat_details_member_you, defaultUserListName(it)) }
  Column(modifier) {
    Text(
        text = pluralStringResource(R.plurals.join_event_members, members.size, members.size),
        style = MaterialTheme.typography.titleSmall,
        modifier =
            Modifier.padding(
                    start = ContentHorizontalPadding,
                    end = ContentHorizontalPadding,
                    top = MemberCountTopPadding,
                )
                .testTag(ChatDetailsScreenTestTags.MEMBER_COUNT),
    )
    UserList(
        users = members.map { it.user },
        modifier = Modifier.weight(1f),
        displayName = {
          if (myName != null && it.uid == me.uid) myName else defaultUserListName(it)
        },
        supportingText = { roles[it.uid] },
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
        eventTitle = "Fête de l'Asso 2026",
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
  AppTheme { ChatDetailsContent(ChatDetailsUIState(isLoading = false, hasLoadError = true)) }
}
