// Co-authored-by: Gemini
package com.android.festivar.ui.chat

import android.content.ContentResolver
import android.net.Uri
import android.util.Log
import android.webkit.MimeTypeMap
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.android.festivar.R
import com.android.festivar.model.audio.Audio
import com.android.festivar.model.audio.AudioRepository
import com.android.festivar.model.audio.PendingRecording
import com.android.festivar.model.audio.PlayerState
import com.android.festivar.model.audio.RecorderState
import com.android.festivar.model.chat.Chat
import com.android.festivar.model.chat.ChatMessage
import com.android.festivar.model.chat.ChatRepository
import com.android.festivar.model.chat.MessageContent
import com.android.festivar.model.datarepository.DataRepository
import com.android.festivar.model.images.StoredImage
import com.android.festivar.model.user.User
import com.android.festivar.model.user.UsersRepository
import com.android.festivar.model.voicenote.VoiceNote
import com.android.festivar.ui.task.details.VoiceNotePlayback
import com.android.festivar.ui.task.details.VoiceNoteServices
import com.android.festivar.ui.voicenote.VoiceNoteUiState
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.time.Clock
import java.time.Duration
import java.time.ZonedDateTime
import java.util.Locale
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val LOG_TAG = "ChatViewModel"
private const val MAX_CHAT_IMAGE_SIZE_BYTES = 10L * 1024L * 1024L

private class ChatImageTooLargeException : IOException()

/**
 * UI state of the chat screen.
 *
 * @property chat The loaded chat, or null until loaded.
 * @property authors Map of author user IDs to their [User] objects.
 * @property isLoading Whether the chat is currently being loaded.
 * @property isSending Whether a message is currently being sent.
 * @property errorMsg The string resource of the latest load or send failure, or null.
 * @property isMember Whether the current user is a member of the chat.
 */
data class ChatUiState(
    val chat: Chat? = null,
    val authors: Map<String, User> = emptyMap(),
    val isLoading: Boolean = true,
    val isSending: Boolean = false,
    @param:StringRes val errorMsg: Int? = null,
    val isMember: Boolean = false,
) {
  /** Whether messages can be sent. */
  val canSend: Boolean
    get() = chat != null && !isLoading && !isSending && (chat.members.isEmpty() || isMember)
}

/**
 * ViewModel for the chat screen.
 *
 * Manages loading chat messages and members, and sending new messages through [ChatRepository].
 *
 * @property chatId Unique identifier of the chat.
 * @property dataRepository Gives access to [ChatRepository] and [UsersRepository].
 * @property currentUserId Unique identifier of the signed-in user sending messages.
 * @property clock Clock used for timestamping new messages.
 */
class ChatViewModel(
    private val chatId: String,
    private val dataRepository: DataRepository,
    val currentUserId: String,
    private val clock: Clock = Clock.systemDefaultZone(),
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val voiceNoteServices: VoiceNoteServices? = null,
) : ViewModel() {

  private val chatRepository: ChatRepository =
      dataRepository.chatRepository
          ?: throw IllegalStateException("Chat repository is not configured.")
  private val usersRepository: UsersRepository = dataRepository.usersRepository
  private val imageStorage = dataRepository.imageStorage
  private val recorder = voiceNoteServices?.recorder
  private val player = voiceNoteServices?.player

  private val _recorderState = recorder?.state ?: MutableStateFlow(RecorderState.Idle)
  private val _playerState = player?.state ?: MutableStateFlow(PlayerState.Idle)
  private val _pendingRecording = MutableStateFlow<PendingRecording?>(null)
  private val _micDenied = MutableStateFlow(false)
  private val _recordingFailed = MutableStateFlow(false)
  private val _sendFailed = MutableStateFlow(false)

  private var heldAudio: Audio? = null
  private var activeAudioUrl: String? = null
  private val voicePlayback = voiceNoteServices?.let {
    VoiceNotePlayback(it.player) { activeAudioUrl }
  }

  val voiceNoteUiState: StateFlow<VoiceNoteUiState> =
      combine(
              combine(_recorderState, _pendingRecording, _playerState) { r, p, pl ->
                Triple(r, p, pl)
              },
              combine(_micDenied, _recordingFailed, _sendFailed) { m, rf, sf -> Triple(m, rf, sf) },
          ) { t1, t2 ->
            VoiceNoteUiState(
                note = null,
                canManage = true,
                recorder = if (t2.second) RecorderState.Failed else t1.first,
                pending = t1.second,
                player = t1.third,
                sendFailed = t2.third,
                micDenied = t2.first,
                showDeleteConfirm = false,
            )
          }
          // How far the player is, so that the voice message that plays shows its progress.
          .combine(voicePlayback?.position ?: flowOf(Duration.ZERO)) { uiState, position ->
            uiState.copy(position = position)
          }
          .stateIn(viewModelScope, SharingStarted.Eagerly, VoiceNoteUiState())

  fun startRecording() {
    if (_pendingRecording.value != null || _recorderState.value is RecorderState.Recording) return
    val rec = recorder ?: return
    try {
      rec.start()
      _recordingFailed.value = false
      _sendFailed.value = false
      dropHeldAudio()
    } catch (e: Exception) {
      Log.e(LOG_TAG, "Error starting voice recording", e)
      _recordingFailed.value = true
    }
  }

  fun finishRecording() {
    if (_recorderState.value !is RecorderState.Recording) return
    val rec = recorder ?: return
    try {
      val audio = rec.stop()
      heldAudio = audio
      _pendingRecording.value = PendingRecording.Waiting(audio.duration)
    } catch (e: Exception) {
      Log.e(LOG_TAG, "Error finishing voice recording", e)
      _recordingFailed.value = true
    }
  }

  fun confirmSendVoice() {
    val audio = heldAudio ?: return
    val services = voiceNoteServices ?: return
    val storage = services.storage
    val newId = services.newId()
    val now = services.now()

    _pendingRecording.value = PendingRecording.Sending(audio.duration)
    _sendFailed.value = false

    viewModelScope.launch {
      var url: String? = null
      try {
        url = storage.upload(audio, chatId, subFolder = "chat")
        val voiceNote =
            VoiceNote(
                id = newId,
                audioUrl = url,
                duration = audio.duration,
                createdAt = now,
                waveform = audio.waveform,
            )
        val messageContent = MessageContent.Voice(voiceNote)
        val messageId = chatRepository.getNewUid()
        val message =
            ChatMessage(
                messageId = messageId,
                authorId = currentUserId,
                sentAt = now,
                content = messageContent,
            )
        chatRepository.addMessage(chatId, message)
        val currentChat = _uiState.value.chat
        if (currentChat != null) {
          val updatedChat = currentChat.addMessage(message)
          _uiState.update { it.copy(chat = updatedChat) }
        }
        dropHeldAudio()
        _pendingRecording.value = null
      } catch (e: CancellationException) {
        cancelCleanupUploadedVoice(url, storage)
        throw e
      } catch (e: Exception) {
        Log.e(LOG_TAG, "Error sending voice message", e)
        url?.let { uploadedUrl ->
          withContext(NonCancellable) {
            try {
              storage.delete(uploadedUrl)
            } catch (e: Exception) {
              Log.w(LOG_TAG, "Failed to delete uploaded audio during send failure: $uploadedUrl", e)
            }
          }
        }
        _pendingRecording.value = null
        _sendFailed.value = true
      }
    }
  }

  private suspend fun cancelCleanupUploadedVoice(url: String?, storage: AudioRepository) {
    url?.let { uploadedUrl ->
      withContext(NonCancellable) {
        try {
          storage.delete(uploadedUrl)
        } catch (e: Exception) {
          Log.w(LOG_TAG, "Failed to delete uploaded audio during cancellation: $uploadedUrl", e)
        }
      }
    }
    _pendingRecording.value = null
    dropHeldAudio()
  }

  fun cancelSendVoice() {
    if (_pendingRecording.value is PendingRecording.Waiting) {
      dropHeldAudio()
      _pendingRecording.value = null
    }
  }

  fun retryVoice() {
    if (_sendFailed.value) {
      _sendFailed.value = false
      confirmSendVoice()
    } else if (_recordingFailed.value) {
      _recordingFailed.value = false
      startRecording()
    }
  }

  fun dismissRecordingFailed() {
    _recordingFailed.value = false
    recorder?.cancel()
  }

  fun onMicPermissionResult(granted: Boolean) {
    _micDenied.value = !granted
  }

  fun togglePlay(audioUrl: String) {
    activeAudioUrl = audioUrl
    voicePlayback?.toggle()
  }

  private fun dropHeldAudio() {
    val file =
        heldAudio?.file
            ?: run {
              heldAudio = null
              return
            }
    if (file.exists() && !file.delete()) {
      Log.w(LOG_TAG, "Could not delete temporary recording file")
    }
    heldAudio = null
  }

  init {
    require(chatId.isNotBlank()) { "chatId must not be blank" }
    require(currentUserId.isNotBlank()) { "currentUserId must not be blank" }
  }

  private val _uiState = MutableStateFlow(ChatUiState())
  val uiState: StateFlow<ChatUiState> = _uiState.asStateFlow()

  private var loadJob: Job? = null
  private var pollJob: Job? = null
  private var lastFailedMessage: MessageContent? = null

  /** Loads the chat and the user profiles of its members and message authors. */
  fun loadChat() {
    if (_uiState.value.isSending || loadJob?.isActive == true) return
    loadJob = viewModelScope.launch {
      _uiState.update { it.copy(isLoading = (_uiState.value.chat == null)) }
      try {
        val chat = chatRepository.getChat(chatId)
        val userIds = (chat.members + chat.messages.map { it.authorId }).distinct()
        val users = usersRepository.getListUsers(userIds)
        val authorsMap = users.associateBy { it.uid }
        val isMember = chat.members.contains(currentUserId)

        lastFailedMessage = null
        _uiState.update {
          it.copy(
              chat = chat,
              authors = authorsMap,
              isLoading = false,
              errorMsg = null,
              isMember = isMember,
          )
        }
        startPolling()
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Log.e(LOG_TAG, "Error loading chat $chatId", e)
        _uiState.update { it.copy(isLoading = false, errorMsg = R.string.chat_load_failed) }
      }
    }
  }

  /** Starts periodic polling for new messages in the background while viewing the chat. */
  fun startPolling() {
    if (pollJob?.isActive == true) return
    pollJob = viewModelScope.launch {
      while (true) {
        delay(3.seconds)
        pollChatUpdate()
      }
    }
  }

  private suspend fun pollChatUpdate() {
    if (_uiState.value.isSending) return
    try {
      val chat = chatRepository.getChat(chatId)
      val userIds = (chat.members + chat.messages.map { it.authorId }).distinct()
      val users = usersRepository.getListUsers(userIds)
      val authorsMap = users.associateBy { it.uid }
      val isMember = chat.members.contains(currentUserId)

      _uiState.update { state ->
        if (state.chat != chat) {
          state.copy(
              chat = chat,
              authors = authorsMap,
              isMember = isMember,
          )
        } else {
          state
        }
      }
    } catch (e: CancellationException) {
      throw e
    } catch (_: Exception) {
      // Ignore network errors during background polling
    }
  }

  /** Stops periodic polling. */
  fun stopPolling() {
    pollJob?.cancel()
    pollJob = null
  }

  override fun onCleared() {
    stopPolling()
    recorder?.cancel()
    dropHeldAudio()
    voicePlayback?.release()
  }

  /** Retries the last failed message send, or reloads the chat if loading failed. */
  fun retry() {
    val failed = lastFailedMessage
    if (failed != null) {
      sendMessage(failed)
    } else {
      loadChat()
    }
  }

  /**
   * Sends a message with the given [content] to the chat.
   *
   * Generates a unique message ID and uses [currentUserId] as the author.
   */
  fun sendMessage(content: MessageContent) {
    if (!_uiState.value.canSend) return

    lastFailedMessage = null
    _uiState.update { it.copy(isSending = true, errorMsg = null) }
    viewModelScope.launch {
      val messageId = chatRepository.getNewUid()
      val message =
          ChatMessage(
              messageId = messageId,
              authorId = currentUserId,
              sentAt = ZonedDateTime.now(clock),
              content = content,
          )
      try {
        chatRepository.addMessage(chatId, message)
      } catch (e: CancellationException) {
        _uiState.update { it.copy(isSending = false) }
        throw e
      } catch (e: Exception) {
        Log.e(LOG_TAG, "Error sending message to chat $chatId", e)
        lastFailedMessage = content
        _uiState.update { it.copy(isSending = false, errorMsg = R.string.chat_send_failed) }
        return@launch
      }

      val currentChat = checkNotNull(_uiState.value.chat)
      val updatedChat = currentChat.addMessage(message)
      val userIds = (updatedChat.members + updatedChat.messages.map { it.authorId }).distinct()
      val users =
          try {
            usersRepository.getListUsers(userIds)
          } catch (e: CancellationException) {
            _uiState.update { it.copy(isSending = false) }
            throw e
          } catch (e: Exception) {
            Log.w(LOG_TAG, "Error fetching users after adding message", e)
            emptyList()
          }
      val authorsMap = _uiState.value.authors + users.associateBy { it.uid }

      _uiState.update {
        it.copy(
            chat = updatedChat,
            authors = authorsMap,
            isSending = false,
            isMember = updatedChat.members.contains(currentUserId),
        )
      }

      try {
        val refreshedChat = chatRepository.getChat(chatId)
        val refreshedUserIds =
            (refreshedChat.members + refreshedChat.messages.map { it.authorId }).distinct()
        val refreshedUsers = usersRepository.getListUsers(refreshedUserIds)
        val refreshedAuthorsMap = refreshedUsers.associateBy { it.uid }

        _uiState.update {
          it.copy(
              chat = refreshedChat,
              authors = refreshedAuthorsMap,
              isMember = refreshedChat.members.contains(currentUserId),
          )
        }
      } catch (e: CancellationException) {
        _uiState.update { it.copy(isSending = false) }
        throw e
      } catch (e: Exception) {
        Log.w(LOG_TAG, "Error refreshing chat $chatId after sending message", e)
      }
    }
  }

  /** Uploads an image from [uri] via [contentResolver] and sends an image message to the chat. */
  fun sendImageMessage(
      uri: Uri,
      contentResolver: ContentResolver,
      cacheDir: File,
      text: String = "",
  ) {
    if (!_uiState.value.canSend) return
    _uiState.update { it.copy(isSending = true, errorMsg = null) }
    viewModelScope.launch {
      var tempFile: File? = null
      var uploadedImageUrl: String? = null
      try {
        val mimeType =
            withContext(ioDispatcher) { contentResolver.getType(uri)?.lowercase(Locale.ROOT) }
                ?: throw IOException("Unable to determine selected image type.")
        if (!mimeType.startsWith("image/")) {
          throw IOException("Selected file is not an image.")
        }
        val extension =
            MimeTypeMap.getSingleton().getExtensionFromMimeType(mimeType)
                ?: throw IOException("Unsupported selected image type.")

        val storedImage =
            withContext(ioDispatcher) {
              val file = File.createTempFile("chat_image_", ".$extension", cacheDir)
              tempFile = file
              val inputStream =
                  contentResolver.openInputStream(uri)
                      ?: throw IOException("Unable to read selected image.")
              inputStream.use { input ->
                file.outputStream().use { output -> copyImageWithSizeLimit(input, output) }
              }
              StoredImage(file, mimeType)
            }
        uploadedImageUrl = imageStorage.upload(storedImage, "chat")

        val messageId = chatRepository.getNewUid()
        val messageContent = MessageContent.Text(text = text, imageUrl = uploadedImageUrl)
        val message =
            ChatMessage(
                messageId = messageId,
                authorId = currentUserId,
                sentAt = ZonedDateTime.now(clock),
                content = messageContent,
            )
        chatRepository.addMessage(chatId, message)
        uploadedImageUrl = null

        val currentChat = checkNotNull(_uiState.value.chat)
        val updatedChat = currentChat.addMessage(message)
        _uiState.update {
          it.copy(
              chat = updatedChat,
              isSending = false,
          )
        }
      } catch (e: ChatImageTooLargeException) {
        _uiState.update { it.copy(isSending = false, errorMsg = R.string.chat_image_too_large) }
      } catch (e: CancellationException) {
        uploadedImageUrl?.let { deleteUploadedImage(it) }
        _uiState.update { it.copy(isSending = false) }
        throw e
      } catch (e: Exception) {
        uploadedImageUrl?.let { deleteUploadedImage(it) }
        Log.e(LOG_TAG, "Error sending image message to chat $chatId", e)
        _uiState.update { it.copy(isSending = false, errorMsg = R.string.chat_send_failed) }
      } finally {
        tempFile?.let { file ->
          withContext(NonCancellable + ioDispatcher) {
            if (file.exists() && !file.delete()) {
              Log.w(LOG_TAG, "Could not delete temporary chat image file")
            }
          }
        }
      }
    }
  }

  private suspend fun deleteUploadedImage(imageUrl: String) {
    try {
      withContext(NonCancellable) { imageStorage.delete(imageUrl) }
    } catch (e: Exception) {
      Log.e(LOG_TAG, "Could not delete orphaned chat image", e)
    }
  }

  private fun copyImageWithSizeLimit(input: InputStream, output: OutputStream) {
    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
    var copiedBytes = 0L
    while (true) {
      val bytesRead = input.read(buffer)
      if (bytesRead < 0) return
      if (copiedBytes + bytesRead > MAX_CHAT_IMAGE_SIZE_BYTES) {
        throw ChatImageTooLargeException()
      }
      output.write(buffer, 0, bytesRead)
      copiedBytes += bytesRead
    }
  }

  /** Clears [ChatUiState.errorMsg]. */
  fun clearError() {
    lastFailedMessage = null
    _uiState.update { it.copy(errorMsg = null) }
  }
}
