// Co-authored-by: Gemini
// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.chat

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.android.festivar.R
import com.android.festivar.model.audio.PlayerState
import com.android.festivar.model.chat.CHAT_MESSAGE_MAX_LENGTH
import com.android.festivar.model.chat.Chat
import com.android.festivar.model.chat.ChatMessage
import com.android.festivar.model.chat.MessageContent
import com.android.festivar.model.user.User
import com.android.festivar.ui.components.RetryButton
import com.android.festivar.ui.components.actions.rememberActionGuard
import com.android.festivar.ui.components.datetime.formatDate
import com.android.festivar.ui.components.datetime.formatTime
import com.android.festivar.ui.components.dialogs.FestivarConfirmDialog
import com.android.festivar.ui.components.layout.FestivarBackButton
import com.android.festivar.ui.components.layout.FixedBottomBar
import com.android.festivar.ui.components.offline.LocalIsOnline
import com.android.festivar.ui.theme.AppTheme
import com.android.festivar.ui.voicenote.VoiceNoteCallbacks
import com.android.festivar.ui.voicenote.VoiceNotePlaybackNotice
import com.android.festivar.ui.voicenote.VoiceNoteRecordBar
import com.android.festivar.ui.voicenote.VoiceNoteUiState
import com.bumptech.glide.integration.compose.ExperimentalGlideComposeApi
import com.bumptech.glide.integration.compose.GlideImage
import java.time.Duration
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.ZonedDateTime
import kotlinx.coroutines.delay

/** How visible the other messages stay while one is held to be deleted. */
private const val FADED_ALPHA = 0.35f
private val HELD_HIGHLIGHT_CORNER = 12.dp
private val THUMBNAIL_SIZE = 80.dp
private val THUMBNAIL_CORNER = 12.dp
private val REMOVE_BADGE_SIZE = 24.dp
private val REMOVE_BADGE_OVERHANG = 8.dp
private val REMOVE_BADGE_ICON_SIZE = 14.dp
private const val DISABLED_CONTENT_ALPHA = 0.38f

/** How long the screen stays open once the chat is unavailable, in milliseconds. */
private const val UNAVAILABLE_CHAT_EXIT_DELAY_MS = 1_500L

/** Horizontal padding of the error row, message list and composer. */
private val EdgeHorizontalPadding = 16.dp

/** Vertical padding of the error row, message list and composer. */
private val EdgeVerticalPadding = 8.dp

/** Space between the error text and the retry button. */
private val ErrorRowSpacing = 12.dp

/** Size of the loading indicator shown before the chat loads. */
private val LoadingIndicatorSize = 32.dp

/** Padding around the empty chat message. */
private val EmptyStatePadding = 32.dp

/** Space between two items of the message list. */
private val MessageSpacing = 4.dp

/** Vertical padding around a date header. */
private val DateHeaderVerticalPadding = 12.dp

/** Space between the composer's buttons and the input field. */
private val ComposerButtonSpacing = 4.dp

/** Corner radius of the message input field. */
private val InputFieldCorner = 24.dp

object ChatScreenTestTags {
  const val SCREEN = "chatScreen"
  const val BACK_BUTTON = "chatScreenBackButton"
  const val TITLE = "chatScreenTitle"
  const val LOADING = "chatScreenLoading"
  const val ERROR = "chatScreenError"
  const val MESSAGE_LIST = "chatScreenMessageList"
  const val INPUT_FIELD = "chatScreenInputField"
  const val SEND_BUTTON = "chatScreenSendButton"
  const val ATTACH_IMAGE_BUTTON = "chatScreenAttachImageButton"
  const val EMPTY_CHAT = "chatScreenEmpty"
  const val DETAILS_BUTTON = "chatScreenDetailsButton"

  fun dateHeader(dateString: String) = "chatScreenDateHeader:$dateString"
}

/**
 * Screen displaying the conversation for a chat, driven by [ChatViewModel].
 *
 * @property viewModel The [ChatViewModel] managing chat loading and sending messages.
 * @property modifier The [Modifier] to apply to the screen layout.
 * @property onBack Callback invoked when the user taps the back button.
 * @property chatTitle The title displayed in the top bar (defaults to "General").
 * @property launchPhotoPicker Optional lambda for launching photo picker in tests.
 */
@Composable
fun ChatScreen(
    viewModel: ChatViewModel,
    modifier: Modifier = Modifier,
    onBack: () -> Unit = {},
    onOpenChatDetails: () -> Unit = {},
    chatTitle: String = stringResource(R.string.chat_default_title),
    launchPhotoPicker: ((String) -> Unit)? = null,
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val voiceNoteState by viewModel.voiceNoteUiState.collectAsStateWithLifecycle()
  LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.loadChat() }
  LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { viewModel.stopPolling() }
  LaunchedEffect(uiState.isChatUnavailable) {
    if (uiState.isChatUnavailable) {
      delay(UNAVAILABLE_CHAT_EXIT_DELAY_MS)
      onBack()
    }
  }

  val context = LocalContext.current
  val computedTitle = uiState.chat?.name?.ifBlank { chatTitle } ?: chatTitle

  val voiceNoteCallbacks =
      rememberChatVoiceCallbacks(
          onStartRecording = viewModel::startRecording,
          onFinishRecording = viewModel::finishRecording,
          onConfirmSend = viewModel::confirmSendVoice,
          onCancelSend = viewModel::cancelSendVoice,
          onRetry = viewModel::retryVoice,
          onDismissRecordingFailed = viewModel::dismissRecordingFailed,
          onMicPermissionResult = viewModel::onMicPermissionResult,
          micDenied = voiceNoteState.micDenied,
      )

  ChatContent(
      state = uiState,
      voiceNoteState = voiceNoteState,
      voiceNoteCallbacks = voiceNoteCallbacks,
      currentUserId = viewModel.currentUserId,
      modifier = modifier,
      chatTitle = computedTitle,
      onBack = onBack,
      onOpenChatDetails = onOpenChatDetails,
      onSendMessage = { text -> viewModel.sendMessage(MessageContent.Text(text)) },
      onSendImageMessage = { uri, text ->
        viewModel.sendImageMessage(uri, context.contentResolver, context.cacheDir, text)
      },
      onTogglePlay = viewModel::togglePlay,
      onSeek = viewModel::seekTo,
      onRetry = viewModel::retry,
      launchPhotoPicker = launchPhotoPicker,
      messageDraft = uiState.messageDraft,
      onMessageDraftChange = viewModel::updateMessageDraft,
      onDeleteMessage = viewModel::deleteMessage,
  )
}

@Composable
internal fun rememberChatVoiceCallbacks(
    onStartRecording: () -> Unit,
    onFinishRecording: () -> Unit,
    onConfirmSend: () -> Unit,
    onCancelSend: () -> Unit,
    onRetry: () -> Unit,
    onDismissRecordingFailed: () -> Unit,
    onMicPermissionResult: (Boolean) -> Unit,
    micDenied: Boolean,
): VoiceNoteCallbacks {
  val context = LocalContext.current
  val request =
      rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        onMicPermissionResult(granted)
      }
  LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
    if (micDenied) onMicPermissionResult(context.hasMicrophone())
  }
  return remember(context, request) {
    VoiceNoteCallbacks(
        onTogglePlay = {},
        onSeek = {},
        onDelete = {},
        onConfirmDelete = {},
        onDismissDelete = {},
        onRecordStart = {
          if (context.hasMicrophone()) onStartRecording()
          else request.launch(Manifest.permission.RECORD_AUDIO)
        },
        onRecordRelease = onFinishRecording,
        onConfirmSend = onConfirmSend,
        onCancelSend = onCancelSend,
        onDismissRecordingFailed = onDismissRecordingFailed,
        onRetry = onRetry,
        onOpenSettings = { context.openAppSettings() },
    )
  }
}

private fun Context.hasMicrophone() =
    ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) ==
        PackageManager.PERMISSION_GRANTED

private fun Context.openAppSettings() =
    startActivity(
        Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", packageName, null),
        )
    )

/**
 * Stateless content composable for [ChatScreen].
 *
 * @param state Current [ChatUiState] to render.
 * @param currentUserId Unique identifier of the logged-in user.
 * @param modifier The [Modifier] applied to the container.
 * @param chatTitle Title shown in the top navigation bar.
 * @param onBack Callback invoked on back button tap.
 * @param onSendMessage Callback invoked when the user sends a message.
 * @param onSendImageMessage Callback invoked when the user sends an image message with caption.
 * @param onSeek Callback invoked to move the voice message at the given URL to a position.
 * @param onRetry Callback invoked to retry loading the chat.
 * @param clockToday Current date used for relative "TODAY" date headers.
 * @param launchPhotoPicker Optional lambda for launching photo picker in tests.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatContent(
    state: ChatUiState,
    currentUserId: String,
    modifier: Modifier = Modifier,
    chatTitle: String = stringResource(R.string.chat_default_title),
    onBack: () -> Unit = {},
    onOpenChatDetails: () -> Unit = {},
    onSendMessage: (String) -> Unit = {},
    onSendImageMessage: (Uri, String) -> Unit = { _, _ -> },
    onTogglePlay: (String) -> Unit = {},
    onSeek: (String, Duration) -> Unit = { _, _ -> },
    onRetry: () -> Unit = {},
    clockToday: LocalDate = LocalDate.now(),
    launchPhotoPicker: ((String) -> Unit)? = null,
    messageDraft: String? = null,
    onMessageDraftChange: ((String) -> Unit)? = null,
    onDeleteMessage: (String) -> Unit = {},
    voiceNoteState: VoiceNoteUiState = VoiceNoteUiState(),
    voiceNoteCallbacks: VoiceNoteCallbacks = VoiceNoteCallbacks.NoOp,
) {
  var selectedImageUri by rememberSaveable { mutableStateOf<Uri?>(null) }
  var localMessageDraft by remember { mutableStateOf("") }
  val textInput = messageDraft ?: localMessageDraft
  var showLeaveConfirmation by remember { mutableStateOf(false) }
  fun updateMessageDraft(value: String) {
    val limitedValue = value.take(CHAT_MESSAGE_MAX_LENGTH)
    if (onMessageDraftChange != null) {
      onMessageDraftChange(limitedValue)
    } else {
      localMessageDraft = limitedValue
    }
  }
  fun requestBack() {
    if (textInput.isNotBlank() || selectedImageUri != null) {
      showLeaveConfirmation = true
    } else {
      onBack()
    }
  }
  BackHandler(enabled = !state.isChatUnavailable) { requestBack() }
  if (showLeaveConfirmation) {
    AlertDialog(
        onDismissRequest = { showLeaveConfirmation = false },
        title = { Text(stringResource(R.string.chat_unsent_exit_title)) },
        text = { Text(stringResource(R.string.chat_unsent_exit_message)) },
        confirmButton = {
          TextButton(
              onClick = {
                showLeaveConfirmation = false
                onBack()
              },
          ) {
            Text(stringResource(R.string.chat_unsent_discard))
          }
        },
        dismissButton = {
          TextButton(onClick = { showLeaveConfirmation = false }) {
            Text(stringResource(R.string.chat_unsent_stay))
          }
        },
    )
  }
  var pendingImageSend by remember { mutableStateOf(false) }
  var isVoiceRecordingMode by remember { mutableStateOf(false) }

  val showVoiceBar =
      isVoiceRecordingMode ||
          voiceNoteState.isRecording ||
          voiceNoteState.pending != null ||
          voiceNoteState.sendFailed

  BackHandler(enabled = showVoiceBar) {
    isVoiceRecordingMode = false
    voiceNoteCallbacks.onCancelSend()
    voiceNoteCallbacks.onDismissRecordingFailed()
  }

  LaunchedEffect(state.isSending, state.errorMsg) {
    if (pendingImageSend && !state.isSending) {
      pendingImageSend = false
      if (state.errorMsg == null) {
        selectedImageUri = null
        updateMessageDraft("")
      }
    }
  }
  LaunchedEffect(voiceNoteState.pending) {
    if (voiceNoteState.pending == null && !voiceNoteState.isRecording) {
      isVoiceRecordingMode = false
    }
  }
  var heldMessageId by rememberSaveable { mutableStateOf<String?>(null) }
  // Only one of the user's messages that is still there can be held. The rows already offer it on
  // those alone: checking the author here is only a safety net.
  val held =
      state.chat?.messages?.firstOrNull {
        it.messageId == heldMessageId && it.authorId == currentUserId
      }
  BackHandler(enabled = held != null) { heldMessageId = null }

  val photoPicker =
      rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
          selectedImageUri = uri
        }
      }
  val launchPicker = launchPhotoPicker ?: { mimeType -> photoPicker.launch(mimeType) }

  Scaffold(
      modifier = modifier.testTag(ChatScreenTestTags.SCREEN),
      containerColor = MaterialTheme.colorScheme.background,
      topBar = {
        TopAppBar(
            title = {
              Text(
                  text = chatTitle,
                  style = MaterialTheme.typography.titleLarge,
                  fontWeight = FontWeight.Bold,
                  modifier = Modifier.testTag(ChatScreenTestTags.TITLE),
              )
            },
            navigationIcon = {
              FestivarBackButton(
                  onBack = ::requestBack,
                  contentDescription = stringResource(R.string.chat_back),
                  modifier = Modifier.testTag(ChatScreenTestTags.BACK_BUTTON),
              )
            },
            actions = {
              IconButton(
                  onClick = onOpenChatDetails,
                  modifier = Modifier.testTag(ChatScreenTestTags.DETAILS_BUTTON),
              ) {
                Icon(
                    imageVector = Icons.Outlined.Info,
                    contentDescription = stringResource(R.string.chat_details_title),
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
        if (held != null) {
          ChatDeleteSheet(
              onConfirm = {
                heldMessageId = null
                onDeleteMessage(held.messageId)
              },
              onKeep = { heldMessageId = null },
          )
        } else if (showVoiceBar) {
          FixedBottomBar {
            VoiceNotePlaybackNotice(voiceNoteState, voiceNoteCallbacks)
            VoiceNoteRecordBar(voiceNoteState, voiceNoteCallbacks)
          }
        } else {
          ChatInputBar(
              canSend = state.canSend,
              isSending = state.isSending,
              selectedImageUri = selectedImageUri,
              textInput = textInput,
              onTextInputChange = ::updateMessageDraft,
              onSendMessage = { text ->
                val imageUri = selectedImageUri
                if (imageUri != null) {
                  pendingImageSend = true
                  onSendImageMessage(imageUri, text.trim())
                } else {
                  onSendMessage(text.trim())
                }
              },
              onAttachImageClick = { launchPicker("image/*") },
              onRemoveSelectedImage = { selectedImageUri = null },
              onMicClick = { isVoiceRecordingMode = true },
          )
        }
      },
  ) { innerPadding ->
    Column(
        modifier = Modifier.fillMaxSize().padding(innerPadding).imePadding(),
    ) {
      ChatErrorMessage(
          errorMsg = state.errorMsg,
          selectedImageUri = selectedImageUri,
          textInput = textInput,
          onSendImageMessage = onSendImageMessage,
          onRetry = onRetry,
          setPendingImageSend = { pendingImageSend = it },
      )
      ChatBodyContent(
          state = state,
          voiceNoteState = voiceNoteState,
          currentUserId = currentUserId,
          clockToday = clockToday,
          heldMessageId = held?.messageId,
          onHoldMessage = { heldMessageId = it },
          onTogglePlay = onTogglePlay,
          onSeek = onSeek,
      )
    }
  }

  if (voiceNoteState.showSendDialog) {
    FestivarConfirmDialog(
        title = stringResource(R.string.chat_voice_send_title),
        message = stringResource(R.string.chat_voice_send_body),
        confirmText = stringResource(R.string.voice_note_send_confirm),
        dismissText = stringResource(R.string.action_cancel),
        onConfirm = voiceNoteCallbacks.onConfirmSend,
        onDismiss = voiceNoteCallbacks.onCancelSend,
        destructive = false,
        // Offline, the recording is kept but cannot be uploaded until back online.
        confirmEnabled = LocalIsOnline.current,
    )
  }
}

@Composable
private fun ChatErrorMessage(
    errorMsg: Int?,
    selectedImageUri: Uri?,
    textInput: String,
    onSendImageMessage: (Uri, String) -> Unit,
    onRetry: () -> Unit,
    setPendingImageSend: (Boolean) -> Unit,
) {
  errorMsg?.let { errorRes ->
    Row(
        modifier =
            Modifier.fillMaxWidth()
                .padding(horizontal = EdgeHorizontalPadding, vertical = EdgeVerticalPadding),
        horizontalArrangement = Arrangement.spacedBy(ErrorRowSpacing),
        verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
          text = stringResource(errorRes),
          color = MaterialTheme.colorScheme.error,
          style = MaterialTheme.typography.bodyMedium,
          modifier = Modifier.weight(1f).testTag(ChatScreenTestTags.ERROR),
      )
      RetryButton(
          // Offline, an image cannot be uploaded: its send waits until back online.
          enabled = selectedImageUri == null || LocalIsOnline.current,
          onClick = {
            if (selectedImageUri != null) {
              setPendingImageSend(true)
              onSendImageMessage(selectedImageUri, textInput)
            } else {
              onRetry()
            }
          },
          compact = true,
      )
    }
  }
}

@Composable
private fun ChatBodyContent(
    state: ChatUiState,
    voiceNoteState: VoiceNoteUiState,
    currentUserId: String,
    clockToday: LocalDate,
    heldMessageId: String?,
    onHoldMessage: (String?) -> Unit,
    onTogglePlay: (String) -> Unit,
    onSeek: (String, Duration) -> Unit,
) {
  if (state.isLoading && (state.chat == null)) {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
      CircularProgressIndicator(
          modifier = Modifier.size(LoadingIndicatorSize).testTag(ChatScreenTestTags.LOADING),
      )
    }
  } else {
    state.chat?.let { chat ->
      if (chat.messages.isEmpty()) {
        Box(
            modifier = Modifier.fillMaxSize().padding(EmptyStatePadding),
            contentAlignment = Alignment.Center,
        ) {
          Text(
              text = stringResource(R.string.chat_empty),
              style = MaterialTheme.typography.bodyLarge,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              textAlign = TextAlign.Center,
              modifier = Modifier.testTag(ChatScreenTestTags.EMPTY_CHAT),
          )
        }
      } else {
        ChatMessagesList(
            chat = chat,
            voiceNoteState = voiceNoteState,
            currentUserId = currentUserId,
            authors = state.authors,
            clockToday = clockToday,
            heldMessageId = heldMessageId,
            onHoldMessage = onHoldMessage,
            onTogglePlay = onTogglePlay,
            onSeek = onSeek,
        )
      }
    }
  }
}

@Composable
private fun ChatMessagesList(
    chat: Chat,
    voiceNoteState: VoiceNoteUiState,
    currentUserId: String,
    authors: Map<String, User>,
    clockToday: LocalDate,
    heldMessageId: String?,
    onHoldMessage: (String?) -> Unit,
    onTogglePlay: (String) -> Unit,
    onSeek: (String, Duration) -> Unit,
) {
  val listState = rememberLazyListState()
  val groupedMessages =
      remember(chat.messages) { chat.messages.groupBy { it.sentAt.toLocalDate() } }
  LaunchedEffect(chat.messages) {
    // A message that arrives must not scroll the held one away.
    if (heldMessageId != null) return@LaunchedEffect
    val lastIndex = groupedMessages.entries.sumOf { 1 + it.value.size } - 1
    listState.animateScrollToItem(lastIndex)
  }
  LaunchedEffect(heldMessageId) {
    if (heldMessageId != null) listState.keepVisible(heldMessageId, groupedMessages.values)
  }
  val fadedIfHolding = if (heldMessageId != null) Modifier.alpha(FADED_ALPHA) else Modifier
  val heldHighlight =
      Modifier.background(
              MaterialTheme.colorScheme.surfaceContainer,
              RoundedCornerShape(HELD_HIGHLIGHT_CORNER),
          )
          .semantics { selected = true }

  LazyColumn(
      state = listState,
      modifier =
          Modifier.fillMaxSize()
              .pointerInput(heldMessageId) {
                // A tap outside the sheet keeps the message.
                if (heldMessageId != null) detectTapGestures { onHoldMessage(null) }
              }
              .testTag(ChatScreenTestTags.MESSAGE_LIST),
      contentPadding =
          PaddingValues(horizontal = EdgeHorizontalPadding, vertical = EdgeVerticalPadding),
      verticalArrangement = Arrangement.spacedBy(MessageSpacing),
  ) {
    groupedMessages.forEach { (date, messagesInDay) ->
      item(key = "date_$date") {
        val headerText =
            if (date == clockToday) {
              stringResource(R.string.chat_today)
            } else {
              formatDate(date).uppercase()
            }
        Box(
            modifier =
                fadedIfHolding
                    .fillMaxWidth()
                    .padding(vertical = DateHeaderVerticalPadding)
                    .testTag(ChatScreenTestTags.dateHeader(date.toString())),
            contentAlignment = Alignment.Center,
        ) {
          Text(
              text = headerText,
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              fontWeight = FontWeight.SemiBold,
          )
        }
      }

      items(
          items = messagesInDay,
          key = { it.messageId },
      ) { message ->
        val isCurrentUser = message.authorId == currentUserId
        val authorUser = authors[message.authorId]
        val authorName =
            if (isCurrentUser) {
              stringResource(R.string.chat_author_you)
            } else {
              authorUser?.name ?: message.authorId
            }
        val formattedTime = formatTime(message.sentAt.toLocalTime())
        val voiceContent = message.content as? MessageContent.Voice
        val audioUrl = voiceContent?.voiceNote?.audioUrl
        val isPlaying = (voiceNoteState.player as? PlayerState.Playing)?.audioUrl == audioUrl
        // Only the voice message that plays or is paused shows how far it was played.
        val isPaused = (voiceNoteState.player as? PlayerState.Paused)?.audioUrl == audioUrl
        val position =
            voiceNoteState.position.takeIf { voiceContent != null && (isPlaying || isPaused) }

        ChatMessageRow(
            message = message,
            authorName = authorName,
            authorUser = authorUser,
            isCurrentUser = isCurrentUser,
            formattedTime = formattedTime,
            modifier = if (message.messageId == heldMessageId) heldHighlight else fadedIfHolding,
            // While a message is held, a tap on any bubble reaches the list and keeps it.
            onHold =
                if (isCurrentUser && heldMessageId == null) {
                  { onHoldMessage(message.messageId) }
                } else {
                  null
                },
            isPlaying = isPlaying,
            onTogglePlay = {
              // While a message is held, a tap only closes the sheet.
              if (heldMessageId != null) {
                onHoldMessage(null)
              } else {
                audioUrl?.let { url -> onTogglePlay(url) }
              }
            },
            onSeek = { to ->
              // While a message is held, a tap on a waveform only closes the sheet, as on play.
              if (heldMessageId != null) {
                onHoldMessage(null)
              } else {
                audioUrl?.let { url -> onSeek(url, to) }
              }
            },
            position = position,
        )
      }
    }
  }
}

/**
 * Scrolls so that the message [messageId] is fully visible above the delete sheet, which makes the
 * list shorter. A message taller than the list shows from its first line.
 */
private suspend fun LazyListState.keepVisible(
    messageId: String,
    days: Collection<List<ChatMessage>>,
) {
  // The sheet has to be laid out before the list knows its new height.
  withFrameNanos {}
  val item = layoutInfo.visibleItemsInfo.firstOrNull { it.key == messageId }
  if (item == null) {
    // The list holds, for each day, its date header and then its messages.
    val keys = days.flatMap { day -> listOf(null) + day.map { it.messageId } }
    val index = keys.indexOf(messageId)
    if (index >= 0) animateScrollToItem(index)
    return
  }
  val hidden = item.offset + item.size - layoutInfo.viewportEndOffset
  val room = item.offset - layoutInfo.viewportStartOffset
  if (hidden > 0) animateScrollBy(minOf(hidden, room).toFloat())
}

/**
 * Bottom bar component for entering and sending text messages or attaching/previewing images.
 *
 * @param canSend Whether sending messages is enabled in current state.
 * @param isSending Whether a message is sending; the selected image cannot be removed then.
 * @param selectedImageUri Currently selected pending image URI, if any.
 * @param textInput Current message draft.
 * @param onTextInputChange Callback invoked when the draft text changes.
 * @param onSendMessage Callback invoked when sending text or image with caption.
 * @param onAttachImageClick Callback invoked when tapping the attach image button.
 * @param onRemoveSelectedImage Callback invoked when removing the selected image preview.
 */
@Composable
@OptIn(ExperimentalGlideComposeApi::class)
private fun ChatInputBar(
    canSend: Boolean,
    isSending: Boolean,
    selectedImageUri: Uri?,
    textInput: String,
    onTextInputChange: (String) -> Unit,
    onSendMessage: (String) -> Unit,
    onAttachImageClick: () -> Unit,
    onRemoveSelectedImage: () -> Unit,
    onMicClick: () -> Unit,
) {
  val isOnline = LocalIsOnline.current
  // A text message is kept offline, but an image or a voice note needs a connection to be uploaded:
  // offline, an image already chosen stays but cannot be sent, and none can be attached.
  val sendEnabled =
      canSend &&
          (textInput.isNotBlank() || selectedImageUri != null) &&
          (selectedImageUri == null || isOnline)
  val canAttach = canSend && isOnline
  // Offline, a voice note cannot be uploaded, so the voice mode does not open.
  val canRecord = canSend && isOnline
  val guardedSend = rememberActionGuard(isSending) { if (sendEnabled) onSendMessage(textInput) }

  Column(
      modifier = Modifier.fillMaxWidth(),
  ) {
    if (selectedImageUri != null) {
      // The extra room lets the remove badge sit over the corner of the thumbnail
      Box(
          modifier =
              Modifier.padding(horizontal = EdgeHorizontalPadding)
                  .size(THUMBNAIL_SIZE + REMOVE_BADGE_OVERHANG),
      ) {
        GlideImage(
            model = selectedImageUri,
            contentDescription = stringResource(R.string.chat_selected_image_description),
            contentScale = ContentScale.Crop,
            modifier =
                Modifier.align(Alignment.BottomStart)
                    .size(THUMBNAIL_SIZE)
                    .clip(RoundedCornerShape(THUMBNAIL_CORNER))
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest),
        )
        FilledIconButton(
            onClick = onRemoveSelectedImage,
            enabled = !isSending,
            colors =
                IconButtonDefaults.filledIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.inverseSurface,
                    contentColor = MaterialTheme.colorScheme.inverseOnSurface,
                    // Opaque, so the picture does not show through the greyed badge
                    disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    disabledContentColor =
                        MaterialTheme.colorScheme.onSurface.copy(alpha = DISABLED_CONTENT_ALPHA),
                ),
            modifier = Modifier.align(Alignment.TopEnd).size(REMOVE_BADGE_SIZE),
        ) {
          Icon(
              imageVector = Icons.Default.Close,
              contentDescription = stringResource(R.string.action_close),
              modifier = Modifier.size(REMOVE_BADGE_ICON_SIZE),
          )
        }
      }
    }
    Row(
        modifier =
            Modifier.fillMaxWidth()
                .padding(horizontal = EdgeHorizontalPadding, vertical = EdgeVerticalPadding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
      IconButton(
          onClick = onAttachImageClick,
          enabled = canAttach,
          modifier = Modifier.testTag(ChatScreenTestTags.ATTACH_IMAGE_BUTTON),
      ) {
        Icon(
            imageVector = Icons.Default.Image,
            contentDescription = stringResource(R.string.chat_attach_image),
            tint =
                if (canAttach) {
                  MaterialTheme.colorScheme.primary
                } else {
                  MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = DISABLED_CONTENT_ALPHA)
                },
        )
      }
      Spacer(Modifier.width(ComposerButtonSpacing))
      IconButton(
          onClick = onMicClick,
          enabled = canRecord,
          modifier = Modifier.testTag("chatScreenMicButton"),
      ) {
        Icon(
            imageVector = Icons.Default.Mic,
            contentDescription = stringResource(R.string.voice_note_record),
            tint =
                if (canRecord) {
                  MaterialTheme.colorScheme.primary
                } else {
                  MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = DISABLED_CONTENT_ALPHA)
                },
        )
      }
      Spacer(Modifier.width(ComposerButtonSpacing))
      OutlinedTextField(
          value = textInput,
          onValueChange = { onTextInputChange(it.take(CHAT_MESSAGE_MAX_LENGTH)) },
          enabled = canSend,
          placeholder = { Text(stringResource(R.string.chat_input_placeholder)) },
          singleLine = true,
          modifier = Modifier.weight(1f).testTag(ChatScreenTestTags.INPUT_FIELD),
          shape = RoundedCornerShape(InputFieldCorner),
          supportingText = {
            Text(
                stringResource(
                    R.string.chat_input_character_count,
                    textInput.length,
                    CHAT_MESSAGE_MAX_LENGTH,
                )
            )
          },
          colors =
              OutlinedTextFieldDefaults.colors(
                  unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                  focusedBorderColor = MaterialTheme.colorScheme.primary,
              ),
          trailingIcon = {
            IconButton(
                onClick = guardedSend,
                enabled = sendEnabled,
                modifier = Modifier.testTag(ChatScreenTestTags.SEND_BUTTON),
            ) {
              Icon(
                  imageVector = Icons.AutoMirrored.Filled.Send,
                  contentDescription = stringResource(R.string.chat_send),
              )
            }
          },
      )
    }
  }
}

@Preview(showBackground = true)
@Composable
internal fun ChatScreenPreview() {
  val userCamille = User("u1", name = "Camille", surname = "Durand")
  val userManon = User("u2", name = "Manon", surname = "Servoz")

  val sampleChat =
      Chat(
          chatId = "c1",
          eventId = "e1",
          messages =
              listOf(
                  ChatMessage(
                      messageId = "m1",
                      authorId = "u1",
                      sentAt = ZonedDateTime.of(2026, 10, 17, 13, 58, 0, 0, ZoneOffset.UTC),
                      content =
                          MessageContent.Text("On se retrouve à 18 h pour installer les tables ?"),
                  ),
                  ChatMessage(
                      messageId = "m2",
                      authorId = "u2",
                      sentAt = ZonedDateTime.of(2026, 10, 17, 13, 59, 0, 0, ZoneOffset.UTC),
                      content = MessageContent.Text("Oui, je m'occupe de la grande salle."),
                  ),
                  ChatMessage(
                      messageId = "m3",
                      authorId = "u1",
                      sentAt = ZonedDateTime.of(2026, 10, 17, 14, 0, 0, 0, ZoneOffset.UTC),
                      content = MessageContent.Text("Parfait ! Je prépare les chaises."),
                  ),
                  ChatMessage(
                      messageId = "m4",
                      authorId = "u2",
                      sentAt = ZonedDateTime.of(2026, 10, 17, 14, 1, 0, 0, ZoneOffset.UTC),
                      content = MessageContent.Text("Super, à todo l'heure !"),
                  ),
              ),
          members = listOf("u1", "u2"),
      )

  AppTheme {
    ChatContent(
        state =
            ChatUiState(
                chat = sampleChat,
                authors = mapOf("u1" to userCamille, "u2" to userManon),
                isLoading = false,
            ),
        voiceNoteState = VoiceNoteUiState(),
        voiceNoteCallbacks = VoiceNoteCallbacks.NoOp,
        currentUserId = "u2",
        chatTitle = "General",
        clockToday = LocalDate.of(2026, 10, 17),
        onTogglePlay = {},
    )
  }
}
