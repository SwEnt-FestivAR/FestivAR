// Co-authored-by: Gemini
package com.android.festivar.ui.chat

import android.content.ContentResolver
import android.net.Uri
import android.util.Log
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.android.festivar.R
import com.android.festivar.model.chat.Chat
import com.android.festivar.model.chat.ChatMessage
import com.android.festivar.model.chat.ChatRepository
import com.android.festivar.model.chat.MessageContent
import com.android.festivar.model.datarepository.DataRepository
import com.android.festivar.model.images.StoredImage
import com.android.festivar.model.user.User
import com.android.festivar.model.user.UsersRepository
import java.io.File
import java.time.Clock
import java.time.ZonedDateTime
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val LOG_TAG = "ChatViewModel"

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
) : ViewModel() {

  private val chatRepository: ChatRepository =
      dataRepository.chatRepository
          ?: throw IllegalStateException("Chat repository is not configured.")
  private val usersRepository: UsersRepository = dataRepository.usersRepository
  private val imageStorage = dataRepository.imageStorage

  init {
    require(chatId.isNotBlank()) { "chatId must not be blank" }
    require(currentUserId.isNotBlank()) { "currentUserId must not be blank" }
  }

  private val _uiState = MutableStateFlow(ChatUiState())
  val uiState: StateFlow<ChatUiState> = _uiState.asStateFlow()

  private var loadJob: Job? = null
  private var pollJob: Job? = null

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
  }

  /**
   * Sends a message with the given [content] to the chat.
   *
   * Generates a unique message ID and uses [currentUserId] as the author.
   */
  fun sendMessage(content: MessageContent) {
    if (!_uiState.value.canSend) return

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
  fun sendImageMessage(uri: Uri, contentResolver: ContentResolver, text: String = "") {
    if (!_uiState.value.canSend) return
    _uiState.update { it.copy(isSending = true, errorMsg = null) }
    viewModelScope.launch {
      try {
        val inputStream = contentResolver.openInputStream(uri)
        requireNotNull(inputStream) { "Unable to read selected image." }
        val tempFile = File.createTempFile("chat_image_", ".png")
        tempFile.deleteOnExit()
        tempFile.outputStream().use { output -> inputStream.copyTo(output) }
        val storedImage = StoredImage(tempFile)
        val imageUrl = imageStorage.upload(storedImage, "chat")
        if (!tempFile.delete()) {
          Log.w(LOG_TAG, "Could not delete temporary chat image file")
        }

        val messageId = chatRepository.getNewUid()
        val messageContent = MessageContent.Text(text = text, imageUrls = listOf(imageUrl))
        val message =
            ChatMessage(
                messageId = messageId,
                authorId = currentUserId,
                sentAt = ZonedDateTime.now(clock),
                content = messageContent,
            )
        chatRepository.addMessage(chatId, message)

        val currentChat = checkNotNull(_uiState.value.chat)
        val updatedChat = currentChat.addMessage(message)
        _uiState.update {
          it.copy(
              chat = updatedChat,
              isSending = false,
          )
        }
      } catch (e: CancellationException) {
        _uiState.update { it.copy(isSending = false) }
        throw e
      } catch (e: Exception) {
        Log.e(LOG_TAG, "Error sending image message to chat $chatId", e)
        _uiState.update { it.copy(isSending = false, errorMsg = R.string.chat_send_failed) }
      }
    }
  }

  /** Clears [ChatUiState.errorMsg]. */
  fun clearError() {
    _uiState.update { it.copy(errorMsg = null) }
  }
}
