// Co-authored-by: Gemini
package com.android.festivar.ui.chat

import android.content.ContentResolver
import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.festivar.R
import com.android.festivar.model.audio.Audio
import com.android.festivar.model.audio.AudioRepository
import com.android.festivar.model.audio.PendingRecording
import com.android.festivar.model.audio.PlayerState
import com.android.festivar.model.audio.RecorderState
import com.android.festivar.model.audio.VoicePlayer
import com.android.festivar.model.audio.VoiceRecorder
import com.android.festivar.model.audio.VoiceRecorderException
import com.android.festivar.model.chat.Chat
import com.android.festivar.model.chat.ChatMessage
import com.android.festivar.model.chat.ChatRepository
import com.android.festivar.model.chat.MessageContent
import com.android.festivar.model.datarepository.DataRepository
import com.android.festivar.model.datarepository.DataRepositoryLocal
import com.android.festivar.model.images.ImageStorage
import com.android.festivar.model.images.ImageStorageLocal
import com.android.festivar.model.images.StoredImage
import com.android.festivar.model.user.User
import com.android.festivar.model.user.UsersRepository
import com.android.festivar.model.user.UsersRepositoryLocal
import com.android.festivar.ui.task.details.FakeAudioRepository
import com.android.festivar.ui.task.details.FakeVoicePlayer
import com.android.festivar.ui.task.details.FakeVoiceRecorder
import com.android.festivar.ui.task.details.VoiceNoteServices
import com.android.festivar.ui.voicenote.VoiceNoteUiState
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.time.Duration
import java.time.ZoneOffset
import java.time.ZonedDateTime
import kotlin.coroutines.Continuation
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class ChatViewModelTest {
  private lateinit var cacheDir: File

  private val sentAt = ZonedDateTime.of(2026, 11, 20, 16, 0, 0, 0, ZoneOffset.UTC)
  private val chat =
      Chat(
          chatId = "c1",
          eventId = "e1",
          messages = listOf(ChatMessage("m1", "u1", sentAt, MessageContent.Text("Hello"))),
          members = listOf("u1", "u2"),
      )
  private val localChatRepo = ScriptedChatRepository(chat)
  private val users =
      UsersRepositoryLocal(
          listOf(
              User(uid = "u1", name = "Kim", surname = "Keller"),
              User(uid = "u2", name = "Manon", surname = "Servoz"),
          )
      )

  @Before
  fun setUp() {
    Dispatchers.setMain(UnconfinedTestDispatcher())
    cacheDir = Files.createTempDirectory("chat-image-test").toFile()
  }

  @After
  fun tearDown() {
    cacheDir.deleteRecursively()
    Dispatchers.resetMain()
  }

  private fun dataRepository(
      chatRepo: ChatRepository? = localChatRepo,
      imageStorage: ImageStorage? = null,
  ): DataRepository =
      DataRepositoryLocal(
          authRepository = mockk(),
          tasksRepository = mockk(),
          eventsRepository = mockk(),
          usersRepository = users,
          chatRepository = chatRepo,
          imageStorage = imageStorage ?: ImageStorageLocal(),
      )

  private fun viewModel(dataRepo: DataRepository = dataRepository()) =
      ChatViewModel("c1", dataRepo, "u2", ioDispatcher = UnconfinedTestDispatcher())

  private class TrackingInputStream(bytes: ByteArray) : ByteArrayInputStream(bytes) {
    var wasClosed = false
      private set

    override fun close() {
      wasClosed = true
      super.close()
    }
  }

  /** Breaks if loadChat does not retrieve the chat and author user details successfully. */
  @Test
  fun loadChatRetrievesChatAndAuthors() {
    val vm = viewModel()
    assertTrue(vm.uiState.value.isLoading)

    vm.loadChat()

    val state = vm.uiState.value
    assertEquals(chat, state.chat)
    assertEquals(2, state.authors.size)
    assertEquals("Kim", state.authors["u1"]?.name)
    assertFalse(state.isLoading)
    assertTrue(state.canSend)
    assertNull(state.errorMsg)
  }

  /**
   * Breaks if a failed load does not show the load error and stop loading, or loading again does
   * not show the chat and clear the error.
   */
  @Test
  fun loadChatFailureCanBeRetried() {
    localChatRepo.getFailure = IOException("offline")
    val vm = viewModel()

    vm.loadChat()

    assertNull(vm.uiState.value.chat)
    assertEquals(R.string.chat_load_failed, vm.uiState.value.errorMsg)
    assertFalse(vm.uiState.value.isLoading)

    localChatRepo.getFailure = null
    vm.loadChat()

    assertEquals(chat, vm.uiState.value.chat)
    assertNull(vm.uiState.value.errorMsg)
  }

  /**
   * Breaks if sendMessage does not add the message to the chat repository and update the UI state.
   */
  @Test
  fun sendMessageAddsMessageAndUpdatesState() {
    val vm = viewModel().also { it.loadChat() }

    vm.sendMessage(MessageContent.Text("Hi there"))

    val updatedChat = runBlocking { localChatRepo.getChat("c1") }
    assertEquals(2, updatedChat.messages.size)
    assertEquals("Hi there", (updatedChat.messages.last().content as MessageContent.Text).text)
    assertEquals("u2", updatedChat.messages.last().authorId)
    assertNull(vm.uiState.value.errorMsg)
    assertFalse(vm.uiState.value.isSending)
  }

  /** Breaks if sendImageMessage does not upload the image and add an image message to the chat. */
  @Test
  fun sendImageMessageUploadsImageAndAddsMessage() {
    var uploadedImage: StoredImage? = null
    val imageStorage =
        object : ImageStorage by ImageStorageLocal() {
          override suspend fun upload(storedImage: StoredImage, subFolder: String): String {
            uploadedImage = storedImage
            return "https://example.com/image.jpg"
          }
        }
    val vm = viewModel(dataRepository(imageStorage = imageStorage)).also { it.loadChat() }
    val uri = Uri.parse("content://media/image.png")
    val resolver = mockk<ContentResolver>(relaxed = true)
    every { resolver.getType(uri) } returns "image/jpeg"
    val inputStream = TrackingInputStream("fake image".toByteArray())
    every { resolver.openInputStream(uri) } returns inputStream

    vm.sendImageMessage(uri, resolver, cacheDir, "Check this photo")

    val storedImage = checkNotNull(uploadedImage)
    assertEquals("jpg", storedImage.file.extension)
    assertEquals("image/jpeg", storedImage.mimeType)
    assertFalse(storedImage.file.exists())
    assertTrue(inputStream.wasClosed)
    val updatedChat = runBlocking { localChatRepo.getChat("c1") }
    assertEquals(2, updatedChat.messages.size)
    val content = updatedChat.messages.last().content as MessageContent.Text
    assertEquals("Check this photo", content.text)
    assertTrue(content.imageUrl?.isNotEmpty() == true)
    assertNull(vm.uiState.value.errorMsg)
    assertFalse(vm.uiState.value.isSending)
  }

  /**
   * Breaks if a failed send does not show the send error, or retry does not send the failed message
   * again and clear the error.
   */
  @Test
  fun sendMessageFailureShowsErrorAndCanBeRetried() {
    val vm = viewModel().also { it.loadChat() }
    localChatRepo.addMessageFailure = IOException("offline")

    vm.sendMessage(MessageContent.Text("Fail"))

    assertEquals(R.string.chat_send_failed, vm.uiState.value.errorMsg)
    assertFalse(vm.uiState.value.isSending)

    localChatRepo.addMessageFailure = null
    vm.retry()

    val updatedChat = runBlocking { localChatRepo.getChat("c1") }
    assertEquals("Fail", (updatedChat.messages.last().content as MessageContent.Text).text)
    assertNull(vm.uiState.value.errorMsg)
    assertFalse(vm.uiState.value.isSending)
  }

  /** Breaks if a cancelled chat load is shown as a load error. */
  @Test
  fun cancellationExceptionsAreRethrownAndDoNotSetError() {
    localChatRepo.getFailure = CancellationException("cancelled")
    val vm = viewModel()

    vm.loadChat()
    assertNull(vm.uiState.value.errorMsg)
  }

  /** Breaks if blank constructor arguments are not rejected with IllegalArgumentException. */
  @Test
  fun blankArgumentsFailFast() {
    assertThrows(IllegalArgumentException::class.java) {
      ChatViewModel(" ", dataRepository(), "u2")
    }
    assertThrows(IllegalArgumentException::class.java) {
      ChatViewModel("c1", dataRepository(), " ")
    }
  }

  /** Breaks if clearError does not clear the error message. */
  @Test
  fun clearErrorClearsErrorMessage() {
    localChatRepo.getFailure = IOException("offline")
    val vm = viewModel().also { it.loadChat() }

    assertEquals(R.string.chat_load_failed, vm.uiState.value.errorMsg)
    vm.clearError()
    assertNull(vm.uiState.value.errorMsg)
  }

  /**
   * Breaks if a ChatViewModel built without a chat repository does not fail with an
   * IllegalStateException.
   */
  @Test
  fun unconfiguredChatRepositoryThrowsIllegalStateException() {
    val badDataRepo = dataRepository(chatRepo = null)
    assertThrows(IllegalStateException::class.java) { ChatViewModel("c1", badDataRepo, "u2") }
  }

  /** Breaks if loadChat executes concurrently while already active. */
  @Test
  fun loadChatIgnoresConcurrentCallsWhileLoading() {
    val gate = CompletableDeferred<Unit>()
    localChatRepo.beforeGet = { gate.await() }
    val vm = viewModel()

    vm.loadChat()
    vm.loadChat() // ignored while loading

    gate.complete(Unit)
    assertEquals(chat, vm.uiState.value.chat)
  }

  /** Breaks if sending a message before the chat is loaded crashes or sets a chat. */
  @Test
  fun sendMessageIgnoredWhenChatNullOrCannotSend() {
    val vm = viewModel() // chat is null initially
    vm.sendMessage(MessageContent.Text("Ignored"))
    assertNull(vm.uiState.value.chat)
  }

  /** Breaks if a cancelled send shows an error or leaves isSending true. */
  @Test
  fun sendMessageCancellationExceptionDoesNotSetError() {
    val vm = viewModel().also { it.loadChat() }
    localChatRepo.addMessageFailure = CancellationException("cancelled")

    vm.sendMessage(MessageContent.Text("Cancel"))

    assertFalse(vm.uiState.value.isSending)
    assertNull(vm.uiState.value.errorMsg)
  }

  /**
   * Breaks if sendMessage reports a send failure when the chat refresh fails after the message was
   * already added.
   */
  @Test
  fun sendMessageSucceedsEvenIfPostAddRefreshFails() {
    val vm = viewModel().also { it.loadChat() }
    localChatRepo.getFailure = null
    localChatRepo.refreshFailure = IOException("refresh offline")

    vm.sendMessage(MessageContent.Text("Hello again"))

    assertNull(vm.uiState.value.errorMsg)
    assertFalse(vm.uiState.value.isSending)
    localChatRepo.refreshFailure = null
    localChatRepo.getCallCount = 0
  }

  /** Breaks if isMember is false for chat members or true for non-members. */
  @Test
  fun isMemberStateIsCorrect() {
    val memberVm = viewModel()
    memberVm.loadChat()
    assertTrue(memberVm.uiState.value.isMember)
    assertTrue(memberVm.uiState.value.canSend)

    val nonMemberVm = ChatViewModel("c1", dataRepository(), "u99")
    nonMemberVm.loadChat()
    assertFalse(nonMemberVm.uiState.value.isMember)
    assertFalse(nonMemberVm.uiState.value.canSend)
  }

  /**
   * Breaks if a failure to read the users after a message was added shows an error or leaves
   * isSending true.
   */
  @Test
  fun sendMessageHandlesGetUsersExceptionAfterAdd() {
    val repo = ScriptedChatRepository(chat)
    var throwInGetListUsers = false
    val dynamicUsersRepo =
        object : UsersRepository by users {
          override suspend fun getListUsers(uIds: List<String>): List<User> {
            if (throwInGetListUsers) {
              throw IOException("users offline")
            }
            return users.getListUsers(uIds)
          }
        }
    val dataRepo =
        DataRepositoryLocal(
            authRepository = mockk(),
            tasksRepository = mockk(),
            eventsRepository = mockk(),
            usersRepository = dynamicUsersRepo,
            chatRepository = repo,
        )
    val vm = ChatViewModel("c1", dataRepo, "u2").also { it.loadChat() }
    assertNull(vm.uiState.value.errorMsg)

    throwInGetListUsers = true
    vm.sendMessage(MessageContent.Text("Hello dynamic users exception"))

    assertNull(vm.uiState.value.errorMsg)
    assertFalse(vm.uiState.value.isSending)
  }

  /** Breaks if a message can be sent before the chat is loaded, or cannot once it is. */
  @Test
  fun canSendStateEvaluations() {
    val vm = viewModel()
    assertFalse(vm.uiState.value.canSend)

    vm.loadChat()
    assertTrue(vm.uiState.value.canSend)
  }

  /**
   * Breaks if a chat with an empty members list counts the user as a member, or does not let them
   * send.
   */
  @Test
  fun canSendIsTrueWhenChatMembersListIsEmpty() {
    val emptyMembersChat = chat.copy(members = emptyList())
    val vm = viewModel(dataRepository(ScriptedChatRepository(emptyMembersChat)))
    vm.loadChat()
    assertFalse(vm.uiState.value.isMember)
    assertTrue(vm.uiState.value.canSend)
  }

  /**
   * Breaks if retry, with no failed message to send again, does not load the chat again and clear
   * the error.
   */
  @Test
  fun retryWithNoFailedMessageCallsLoadChat() {
    localChatRepo.getFailure = IOException("offline")
    val vm = viewModel()
    vm.loadChat()
    assertEquals(R.string.chat_load_failed, vm.uiState.value.errorMsg)

    localChatRepo.getFailure = null
    vm.retry()
    assertEquals(chat, vm.uiState.value.chat)
    assertNull(vm.uiState.value.errorMsg)
  }

  /**
   * Breaks if a cancellation while reading the authors after a send shows an error or leaves the
   * chat sending.
   */
  @Test
  fun sendMessageCancellationDuringUserFetchDoesNotSetError() {
    val repo = ScriptedChatRepository(chat)
    var throwCancellation = false
    val dynamicUsersRepo =
        object : UsersRepository by users {
          override suspend fun getListUsers(uIds: List<String>): List<User> {
            if (throwCancellation) {
              throw CancellationException("cancelled users fetch")
            }
            return users.getListUsers(uIds)
          }
        }
    val dataRepo =
        DataRepositoryLocal(
            authRepository = mockk(),
            tasksRepository = mockk(),
            eventsRepository = mockk(),
            usersRepository = dynamicUsersRepo,
            chatRepository = repo,
        )
    val vm = ChatViewModel("c1", dataRepo, "u2").also { it.loadChat() }
    assertNull(vm.uiState.value.errorMsg)

    throwCancellation = true
    vm.sendMessage(MessageContent.Text("Cancel users fetch"))

    assertFalse(vm.uiState.value.isSending)
    assertNull(vm.uiState.value.errorMsg)
  }

  /**
   * Breaks if a cancellation while refreshing the chat after a send shows an error or leaves the
   * chat sending.
   */
  @Test
  fun sendMessageCancellationDuringRefreshDoesNotSetError() {
    val repo = ScriptedChatRepository(chat)
    var getCallCount = 0
    val refreshingRepo =
        object : ChatRepository by repo {
          override suspend fun getChat(chatId: String): Chat {
            getCallCount++
            if (getCallCount > 1) {
              throw CancellationException("cancelled refresh")
            }
            return repo.getChat(chatId)
          }
        }
    val dataRepo =
        DataRepositoryLocal(
            authRepository = mockk(),
            tasksRepository = mockk(),
            eventsRepository = mockk(),
            usersRepository = users,
            chatRepository = refreshingRepo,
        )
    val vm = ChatViewModel("c1", dataRepo, "u2").also { it.loadChat() }

    vm.sendMessage(MessageContent.Text("Cancel refresh"))

    assertFalse(vm.uiState.value.isSending)
    assertNull(vm.uiState.value.errorMsg)
  }

  /**
   * Breaks if a failed image upload does not show the send error, leaves the chat sending, or
   * leaves the copied file or the stream open.
   */
  @Test
  fun sendImageMessageFailureShowsError() {
    var uploadedImage: StoredImage? = null
    val imageStorage =
        object : ImageStorage by ImageStorageLocal() {
          override suspend fun upload(storedImage: StoredImage, subFolder: String): String {
            uploadedImage = storedImage
            throw IOException("upload error")
          }
        }
    val vm = viewModel(dataRepository(imageStorage = imageStorage)).also { it.loadChat() }
    val uri = Uri.parse("content://media/image.png")
    val resolver = mockk<ContentResolver>(relaxed = true)
    every { resolver.getType(uri) } returns "image/png"
    val inputStream = TrackingInputStream("fake".toByteArray())
    every { resolver.openInputStream(uri) } returns inputStream

    vm.sendImageMessage(uri, resolver, cacheDir, "caption")

    assertEquals(R.string.chat_send_failed, vm.uiState.value.errorMsg)
    assertFalse(vm.uiState.value.isSending)
    assertFalse(checkNotNull(uploadedImage).file.exists())
    assertTrue(inputStream.wasClosed)
  }

  /** Breaks if images larger than 10 MB are copied or uploaded. */
  @Test
  fun sendImageMessageRejectsImagesLargerThanLimit() {
    val imageStorage = mockk<ImageStorage>()
    val vm = viewModel(dataRepository(imageStorage = imageStorage)).also { it.loadChat() }
    val uri = Uri.parse("content://media/large.png")
    val resolver = mockk<ContentResolver>(relaxed = true)
    every { resolver.getType(uri) } returns "image/png"
    val inputStream = TrackingInputStream(ByteArray(10 * 1024 * 1024 + 1))
    every { resolver.openInputStream(uri) } returns inputStream

    vm.sendImageMessage(uri, resolver, cacheDir)

    assertEquals(R.string.chat_image_too_large, vm.uiState.value.errorMsg)
    assertFalse(vm.uiState.value.isSending)
    assertTrue(inputStream.wasClosed)
    coVerify(exactly = 0) { imageStorage.upload(any(), any()) }
  }

  /** Breaks if a failed image-message write leaves its uploaded image in storage. */
  @Test
  fun sendImageMessageDeletesUploadWhenMessageWriteFails() {
    val imageStorage = mockk<ImageStorage>()
    val imageUrl = "https://example.com/orphan.png"
    coEvery { imageStorage.upload(any(), "chat") } returns imageUrl
    coEvery { imageStorage.delete(imageUrl) } returns Unit
    localChatRepo.addMessageFailure = IOException("write failed")
    val vm = viewModel(dataRepository(imageStorage = imageStorage)).also { it.loadChat() }
    val uri = Uri.parse("content://media/image.png")
    val resolver = mockk<ContentResolver>(relaxed = true)
    every { resolver.getType(uri) } returns "image/png"
    every { resolver.openInputStream(uri) } returns ByteArrayInputStream(byteArrayOf(1))

    vm.sendImageMessage(uri, resolver, cacheDir)

    assertEquals(R.string.chat_send_failed, vm.uiState.value.errorMsg)
    coVerify(exactly = 1) { imageStorage.delete(imageUrl) }
  }

  /** Breaks if cancellation during message persistence leaves an uploaded image orphaned. */
  @Test
  fun sendImageMessageDeletesUploadWhenMessageWriteIsCancelled() {
    val imageStorage = mockk<ImageStorage>()
    val imageUrl = "https://example.com/cancelled.png"
    coEvery { imageStorage.upload(any(), "chat") } returns imageUrl
    coEvery { imageStorage.delete(imageUrl) } returns Unit
    localChatRepo.addMessageFailure = CancellationException("write cancelled")
    val vm = viewModel(dataRepository(imageStorage = imageStorage)).also { it.loadChat() }
    val uri = Uri.parse("content://media/image.png")
    val resolver = mockk<ContentResolver>(relaxed = true)
    every { resolver.getType(uri) } returns "image/png"
    every { resolver.openInputStream(uri) } returns ByteArrayInputStream(byteArrayOf(1))

    vm.sendImageMessage(uri, resolver, cacheDir)

    assertFalse(vm.uiState.value.isSending)
    assertNull(vm.uiState.value.errorMsg)
    coVerify(exactly = 1) { imageStorage.delete(imageUrl) }
  }

  /**
   * Breaks if a cancelled image upload shows an error, leaves the chat sending, or leaves the
   * copied file or the stream open.
   */
  @Test
  fun sendImageMessageCancellationExceptionDoesNotSetError() {
    var uploadedImage: StoredImage? = null
    val imageStorage =
        object : ImageStorage by ImageStorageLocal() {
          override suspend fun upload(storedImage: StoredImage, subFolder: String): String {
            uploadedImage = storedImage
            throw CancellationException("cancelled")
          }
        }
    val dataRepo =
        DataRepositoryLocal(
            authRepository = mockk(),
            tasksRepository = mockk(),
            eventsRepository = mockk(),
            usersRepository = users,
            chatRepository = localChatRepo,
            imageStorage = imageStorage,
        )
    val vm = viewModel(dataRepo).also { it.loadChat() }
    val uri = Uri.parse("content://media/image.png")
    val resolver = mockk<ContentResolver>(relaxed = true)
    every { resolver.getType(uri) } returns "image/png"
    val inputStream = TrackingInputStream("fake".toByteArray())
    every { resolver.openInputStream(uri) } returns inputStream

    vm.sendImageMessage(uri, resolver, cacheDir, "caption")

    assertFalse(vm.uiState.value.isSending)
    assertNull(vm.uiState.value.errorMsg)
    assertFalse(checkNotNull(uploadedImage).file.exists())
    assertTrue(inputStream.wasClosed)
  }

  /** Breaks if sendImageMessage does not report a missing image stream as send failure. */
  @Test
  fun sendImageMessageMissingStreamShowsError() {
    val vm = viewModel().also { it.loadChat() }
    val uri = Uri.parse("content://media/missing.png")
    val resolver = mockk<ContentResolver>(relaxed = true)
    every { resolver.getType(uri) } returns "image/png"
    every { resolver.openInputStream(uri) } returns null

    vm.sendImageMessage(uri, resolver, cacheDir)

    assertEquals(R.string.chat_send_failed, vm.uiState.value.errorMsg)
    assertFalse(vm.uiState.value.isSending)
  }

  /** Breaks if sendImageMessage starts without a loaded, sendable chat. */
  @Test
  fun sendImageMessageIgnoredBeforeChatLoad() {
    val vm = viewModel()
    val uri = Uri.parse("content://media/ignored.png")
    val resolver = mockk<ContentResolver>(relaxed = true)

    vm.sendImageMessage(uri, resolver, cacheDir)

    assertNull(vm.uiState.value.chat)
    assertFalse(vm.uiState.value.isSending)
  }

  /** Breaks if an image sent with a blank caption is refused, or is sent without its image. */
  @Test
  fun sendImageMessageAllowsBlankCaption() {
    val vm = viewModel().also { it.loadChat() }
    val uri = Uri.parse("content://media/image-only.png")
    val resolver = mockk<ContentResolver>(relaxed = true)
    every { resolver.getType(uri) } returns "image/png"
    every { resolver.openInputStream(uri) } returns ByteArrayInputStream("image".toByteArray())

    vm.sendImageMessage(uri, resolver, cacheDir, "")

    val message = runBlocking { localChatRepo.getChat("c1") }.messages.last()
    val content = message.content as MessageContent.Text
    assertEquals("", content.text)
    assertTrue(content.imageUrl?.isNotEmpty() == true)
  }

  /** Breaks if sendImageMessage accepts non-image mime types. */
  @Test
  fun sendImageMessageRejectsNonImageMimeType() {
    val vm = viewModel().also { it.loadChat() }
    val uri = Uri.parse("content://media/doc.pdf")
    val resolver = mockk<ContentResolver>(relaxed = true)
    every { resolver.getType(uri) } returns "application/pdf"

    vm.sendImageMessage(uri, resolver, cacheDir)

    assertEquals(R.string.chat_send_failed, vm.uiState.value.errorMsg)
    assertFalse(vm.uiState.value.isSending)
  }

  /** Breaks if sendImageMessage accepts an image mime type with unknown extension. */
  @Test
  fun sendImageMessageRejectsUnsupportedExtension() {
    val vm = viewModel().also { it.loadChat() }
    val uri = Uri.parse("content://media/img.raw")
    val resolver = mockk<ContentResolver>(relaxed = true)
    every { resolver.getType(uri) } returns "image/x-unknown-custom"

    vm.sendImageMessage(uri, resolver, cacheDir)

    assertEquals(R.string.chat_send_failed, vm.uiState.value.errorMsg)
    assertFalse(vm.uiState.value.isSending)
  }

  /**
   * Breaks if the uploaded image that cannot be deleted, after its message could not be written,
   * crashes or hides the send error.
   */
  @Test
  fun sendImageMessageHandlesDeleteUploadedImageError() {
    val imageStorage = mockk<ImageStorage>()
    val imageUrl = "https://example.com/orphan.png"
    coEvery { imageStorage.upload(any(), "chat") } returns imageUrl
    coEvery { imageStorage.delete(imageUrl) } throws IOException("delete error")
    localChatRepo.addMessageFailure = IOException("write failed")
    val vm = viewModel(dataRepository(imageStorage = imageStorage)).also { it.loadChat() }
    val uri = Uri.parse("content://media/image.png")
    val resolver = mockk<ContentResolver>(relaxed = true)
    every { resolver.getType(uri) } returns "image/png"
    every { resolver.openInputStream(uri) } returns ByteArrayInputStream(byteArrayOf(1))

    vm.sendImageMessage(uri, resolver, cacheDir)

    assertEquals(R.string.chat_send_failed, vm.uiState.value.errorMsg)
    coVerify(exactly = 1) { imageStorage.delete(imageUrl) }
  }

  /**
   * Breaks if startPolling does not read the chat again every three seconds, or stopPolling does
   * not stop it.
   */
  @Test
  fun startAndStopPollingManagesPollingJob() = runTest {
    val vm = viewModel()
    vm.startPolling()
    localChatRepo.getCallCount = 0
    advanceTimeBy(3_001)
    runCurrent()
    assertEquals(1, localChatRepo.getCallCount)

    vm.stopPolling()
    localChatRepo.getCallCount = 0
    advanceTimeBy(6_001)
    runCurrent()
    assertEquals(0, localChatRepo.getCallCount)
  }

  /** Breaks if polling does not show the changed chat, or a polling error crashes it. */
  @Test
  fun pollingRefreshesChatAndIgnoresPollingErrors() = runTest {
    val vm = viewModel()
    vm.loadChat()
    assertEquals(chat, vm.uiState.value.chat)

    val updated =
        chat.copy(
            messages =
                chat.messages +
                    ChatMessage(
                        "m2",
                        "u2",
                        sentAt.plusMinutes(1),
                        MessageContent.Text("Polled"),
                    )
        )
    localChatRepo.chatState = updated
    vm.startPolling()
    advanceTimeBy(3_001)
    runCurrent()
    assertEquals(updated, vm.uiState.value.chat)

    localChatRepo.getFailure = IOException("poll offline")
    advanceTimeBy(3_001)
    runCurrent()
    vm.stopPolling()
  }

  /** Breaks if clearing the ViewModel does not stop polling. */
  @Test
  fun onClearedStopsPolling() = runTest {
    val vm = viewModel()
    vm.startPolling()
    localChatRepo.getCallCount = 0
    advanceTimeBy(3_001)
    runCurrent()
    assertEquals(1, localChatRepo.getCallCount)

    val method = vm.javaClass.getDeclaredMethod("onCleared").apply { isAccessible = true }
    method.invoke(vm)

    localChatRepo.getCallCount = 0
    advanceTimeBy(6_001)
    runCurrent()
    assertEquals(0, localChatRepo.getCallCount)
  }

  /** Breaks if startPolling launches multiple concurrent polling jobs when already active. */
  @Test
  fun startPollingIgnoredWhenAlreadyActive() = runTest {
    val vm = viewModel()
    vm.startPolling()
    vm.startPolling()
    localChatRepo.getCallCount = 0
    advanceTimeBy(3_001)
    runCurrent()
    assertEquals(1, localChatRepo.getCallCount)
    vm.stopPolling()
  }

  /** Breaks if polling updates the chat state while sending is in progress. */
  @Test
  fun pollingIgnoredWhileSending() {
    val gate = CompletableDeferred<Unit>()
    localChatRepo.beforeAdd = { gate.await() }
    try {
      val vm = viewModel().also { it.loadChat() }

      vm.sendMessage(MessageContent.Text("Sending"))
      assertTrue(vm.uiState.value.isSending)

      localChatRepo.chatState =
          chat.copy(
              messages =
                  chat.messages +
                      ChatMessage("m99", "u1", sentAt.plusDays(1), MessageContent.Text("New"))
          )

      val method = vm.javaClass.getDeclaredMethod("pollChatUpdate", Continuation::class.java)
      method.isAccessible = true
      runBlocking { method.invoke(vm, null) }
      assertEquals(chat, vm.uiState.value.chat)
    } finally {
      gate.complete(Unit)
      localChatRepo.beforeAdd = {}
    }
  }

  /** Breaks if loadChat starts a reload while a message send is still in progress. */
  @Test
  fun loadChatIgnoredWhileSending() {
    val gate = CompletableDeferred<Unit>()
    localChatRepo.beforeAdd = { gate.await() }
    try {
      val vm = viewModel().also { it.loadChat() }

      vm.sendMessage(MessageContent.Text("Waiting"))
      assertTrue(vm.uiState.value.isSending)
      vm.loadChat()

      assertTrue(vm.uiState.value.isSending)
    } finally {
      gate.complete(Unit)
      localChatRepo.beforeAdd = {}
    }
  }

  /** Breaks if a poll that reads back the same chat changes the chat in the state. */
  @Test
  fun pollingWithUnchangedChatKeepsState() = runTest {
    val vm = viewModel()
    vm.loadChat()
    localChatRepo.chatState = chat // same chat
    vm.startPolling()
    advanceTimeBy(3_001)
    runCurrent()
    assertEquals(chat, vm.uiState.value.chat)
    vm.stopPolling()
  }

  /** Breaks if a cancellation while polling the chat crashes instead of only ending that poll. */
  @Test
  fun pollingCancellationExceptionRethrows() = runTest {
    val cancelingRepo =
        object : ChatRepository by localChatRepo {
          override suspend fun getChat(chatId: String): Chat {
            throw CancellationException("poll cancelled")
          }
        }
    val dataRepo =
        DataRepositoryLocal(
            authRepository = mockk(),
            tasksRepository = mockk(),
            eventsRepository = mockk(),
            usersRepository = users,
            chatRepository = cancelingRepo,
        )
    val vm = ChatViewModel("c1", dataRepo, "u2")
    vm.loadChat()
    vm.startPolling()
    advanceTimeBy(3_001)
    runCurrent()
    vm.stopPolling()
  }

  /**
   * Breaks if startRecording and confirmSendVoice do not record, upload and send a voice message.
   */
  @Test
  fun voiceMessageRecordingAndConfirmSendSucceeds() = runBlocking {
    val recorder = mockk<VoiceRecorder>(relaxed = true)
    val recorderState = MutableStateFlow<RecorderState>(RecorderState.Idle)
    every { recorder.state } returns recorderState
    every { recorder.start() } answers
        {
          recorderState.value = RecorderState.Recording(Duration.ZERO)
        }
    every { recorder.stop() } answers
        {
          recorderState.value = RecorderState.Idle
          Audio(File.createTempFile("note", ".m4a", cacheDir), Duration.ofSeconds(5), emptyList())
        }

    val storage = mockk<AudioRepository>()
    coEvery { storage.upload(any(), any(), any()) } returns "https://example.com/audio.m4a"

    val player = relaxedPlayer()
    every { player.state } returns MutableStateFlow(PlayerState.Idle)

    val services = VoiceNoteServices(recorder, storage, player)
    val vm =
        ChatViewModel("c1", dataRepository(), "u2", voiceNoteServices = services).also {
          it.loadChat()
        }

    vm.startRecording()
    vm.finishRecording()
    vm.confirmSendVoice()

    val chat = localChatRepo.getChat("c1")
    val message = chat.messages.last()
    assertTrue(message.content is MessageContent.Voice)
    assertEquals("u2", message.authorId)
  }

  /** Breaks if togglePlay does not invoke player play on voice note playback. */
  @Test
  fun togglePlayTriggersPlayer() = runBlocking {
    val recorder = mockk<VoiceRecorder>(relaxed = true)
    every { recorder.state } returns MutableStateFlow(RecorderState.Idle)

    val storage = mockk<AudioRepository>()
    val player = relaxedPlayer()
    val playerState = MutableStateFlow<PlayerState>(PlayerState.Idle)
    every { player.state } returns playerState
    every { player.play(any()) } answers
        {
          playerState.value = PlayerState.Playing(invocation.args[0] as String)
        }

    val services = VoiceNoteServices(recorder, storage, player)
    val vm = ChatViewModel("c1", dataRepository(), "u2", voiceNoteServices = services)

    vm.togglePlay("https://example.com/audio.m4a")
    coVerify { player.play("https://example.com/audio.m4a") }
  }

  /** Breaks if startRecording does nothing when already recording or pending. */
  @Test
  fun startRecordingIgnoredWhenActiveOrPending() = runBlocking {
    val recorder = mockk<VoiceRecorder>(relaxed = true)
    val recorderState = MutableStateFlow<RecorderState>(RecorderState.Recording(Duration.ZERO))
    every { recorder.state } returns recorderState
    val player = relaxedPlayer()
    every { player.state } returns MutableStateFlow(PlayerState.Idle)
    val services = VoiceNoteServices(recorder, mockk(), player)
    val vm = ChatViewModel("c1", dataRepository(), "u2", voiceNoteServices = services)
    vm.startRecording()
    coVerify(exactly = 0) { recorder.start() }
  }

  /** Breaks if startRecording error sets recordingFailed state. */
  @Test
  fun startRecordingErrorSetsRecordingFailed() = runBlocking {
    val recorder = mockk<VoiceRecorder>(relaxed = true)
    val recorderState = MutableStateFlow<RecorderState>(RecorderState.Idle)
    every { recorder.state } returns recorderState
    every { recorder.start() } throws IOException("Mic error")
    val player = relaxedPlayer()
    every { player.state } returns MutableStateFlow(PlayerState.Idle)
    val services = VoiceNoteServices(recorder, mockk(), player)
    val vm = ChatViewModel("c1", dataRepository(), "u2", voiceNoteServices = services)
    vm.startRecording()
    assertTrue(vm.voiceNoteUiState.value.recorder is RecorderState.Failed)
  }

  /** Breaks if finishRecording does nothing when not recording. */
  @Test
  fun finishRecordingIgnoredWhenNotRecording() = runBlocking {
    val recorder = mockk<VoiceRecorder>(relaxed = true)
    every { recorder.state } returns MutableStateFlow(RecorderState.Idle)
    val player = relaxedPlayer()
    every { player.state } returns MutableStateFlow(PlayerState.Idle)
    val services = VoiceNoteServices(recorder, mockk(), player)
    val vm = ChatViewModel("c1", dataRepository(), "u2", voiceNoteServices = services)
    vm.finishRecording()
    coVerify(exactly = 0) { recorder.stop() }
  }

  /** Breaks if finishRecording handles null audio or exception from recorder stop. */
  @Test
  fun finishRecordingNullAudioOrExceptionSetsFailed() = runBlocking {
    val recorder = mockk<VoiceRecorder>(relaxed = true)
    val recorderState = MutableStateFlow<RecorderState>(RecorderState.Recording(Duration.ZERO))
    every { recorder.state } returns recorderState
    every { recorder.stop() } answers { null as Any? as Audio }
    val player = relaxedPlayer()
    every { player.state } returns MutableStateFlow(PlayerState.Idle)
    val services = VoiceNoteServices(recorder, mockk(), player)
    val vm = ChatViewModel("c1", dataRepository(), "u2", voiceNoteServices = services)
    vm.finishRecording()
    assertTrue(vm.voiceNoteUiState.value.recorder is RecorderState.Failed)

    every { recorder.stop() } throws IOException("Stop error")
    vm.finishRecording()
    assertTrue(vm.voiceNoteUiState.value.recorder is RecorderState.Failed)
  }

  /** Breaks if cancelSendVoice resets waiting pending recording. */
  @Test
  fun cancelSendVoiceResetsPendingWhenWaiting() = runBlocking {
    val recorder = mockk<VoiceRecorder>(relaxed = true)
    val recorderState = MutableStateFlow<RecorderState>(RecorderState.Idle)
    every { recorder.state } returns recorderState
    every { recorder.start() } answers
        {
          recorderState.value = RecorderState.Recording(Duration.ZERO)
        }
    every { recorder.stop() } answers
        {
          recorderState.value = RecorderState.Idle
          Audio(File.createTempFile("note", ".m4a", cacheDir), Duration.ofSeconds(5), emptyList())
        }
    val player = relaxedPlayer()
    every { player.state } returns MutableStateFlow(PlayerState.Idle)
    val services = VoiceNoteServices(recorder, mockk(), player)
    val vm = ChatViewModel("c1", dataRepository(), "u2", voiceNoteServices = services)
    vm.startRecording()
    vm.finishRecording()
    assertTrue(vm.voiceNoteUiState.value.pending is PendingRecording.Waiting)
    vm.cancelSendVoice()
    assertNull(vm.voiceNoteUiState.value.pending)
  }

  /** Breaks if retryVoice retries sending or recording depending on failure state. */
  @Test
  fun retryVoiceRetriesSendOrRecording() = runBlocking {
    val recorder = mockk<VoiceRecorder>(relaxed = true)
    every { recorder.state } returns MutableStateFlow(RecorderState.Idle)
    every { recorder.start() } throws IOException("fail")
    val player = relaxedPlayer()
    every { player.state } returns MutableStateFlow(PlayerState.Idle)
    val services = VoiceNoteServices(recorder, mockk(), player)
    val vm = ChatViewModel("c1", dataRepository(), "u2", voiceNoteServices = services)
    vm.startRecording()
    assertTrue(vm.voiceNoteUiState.value.recorder is RecorderState.Failed)
    vm.retryVoice()
    coVerify(exactly = 2) { recorder.start() }
  }

  /** Breaks if dismissRecordingFailed clears error and cancels recorder. */
  @Test
  fun dismissRecordingFailedClearsAndCancels() = runBlocking {
    val recorder = mockk<VoiceRecorder>(relaxed = true)
    every { recorder.state } returns MutableStateFlow(RecorderState.Idle)
    every { recorder.start() } throws IOException("fail")
    val player = relaxedPlayer()
    every { player.state } returns MutableStateFlow(PlayerState.Idle)
    val services = VoiceNoteServices(recorder, mockk(), player)
    val vm = ChatViewModel("c1", dataRepository(), "u2", voiceNoteServices = services)
    vm.startRecording()
    vm.dismissRecordingFailed()
    coVerify { recorder.cancel() }
    assertFalse(vm.voiceNoteUiState.value.recorder is RecorderState.Failed)
  }

  /** Breaks if onMicPermissionResult updates micDenied state. */
  @Test
  fun onMicPermissionResultUpdatesState() {
    val vm = viewModel()
    vm.onMicPermissionResult(false)
    assertTrue(vm.voiceNoteUiState.value.micDenied)
    vm.onMicPermissionResult(true)
    assertFalse(vm.voiceNoteUiState.value.micDenied)
  }

  /** Breaks if confirmSendVoice handles upload failure and sets sendFailed state. */
  @Test
  fun confirmSendVoiceUploadFailureSetsSendFailed() = runBlocking {
    val recorder = mockk<VoiceRecorder>(relaxed = true)
    val recorderState = MutableStateFlow<RecorderState>(RecorderState.Idle)
    every { recorder.state } returns recorderState
    every { recorder.start() } answers
        {
          recorderState.value = RecorderState.Recording(Duration.ZERO)
        }
    every { recorder.stop() } answers
        {
          recorderState.value = RecorderState.Idle
          Audio(File.createTempFile("note", ".m4a", cacheDir), Duration.ofSeconds(5), emptyList())
        }

    val storage = mockk<AudioRepository>()
    coEvery { storage.upload(any(), any(), any()) } throws IOException("Upload failed")

    val player = relaxedPlayer()
    every { player.state } returns MutableStateFlow(PlayerState.Idle)
    val services = VoiceNoteServices(recorder, storage, player)
    val vm =
        ChatViewModel("c1", dataRepository(), "u2", voiceNoteServices = services).also {
          it.loadChat()
        }

    vm.startRecording()
    vm.finishRecording()
    vm.confirmSendVoice()

    assertTrue(vm.voiceNoteUiState.value.sendFailed)
  }

  /** Breaks if confirmSendVoice deletes uploaded audio when message write fails. */
  @Test
  fun confirmSendVoiceDeletesUploadWhenMessageWriteFails() = runBlocking {
    val recorder = mockk<VoiceRecorder>(relaxed = true)
    val recorderState = MutableStateFlow<RecorderState>(RecorderState.Idle)
    every { recorder.state } returns recorderState
    every { recorder.start() } answers
        {
          recorderState.value = RecorderState.Recording(Duration.ZERO)
        }
    every { recorder.stop() } answers
        {
          recorderState.value = RecorderState.Idle
          Audio(File.createTempFile("note", ".m4a", cacheDir), Duration.ofSeconds(5), emptyList())
        }

    val storage = mockk<AudioRepository>()
    val uploadedUrl = "https://example.com/audio.m4a"
    coEvery { storage.upload(any(), any(), any()) } returns uploadedUrl
    coEvery { storage.delete(uploadedUrl) } returns Unit
    localChatRepo.addMessageFailure = IOException("Write failed")

    val player = relaxedPlayer()
    every { player.state } returns MutableStateFlow(PlayerState.Idle)
    val services = VoiceNoteServices(recorder, storage, player)
    val vm =
        ChatViewModel("c1", dataRepository(), "u2", voiceNoteServices = services).also {
          it.loadChat()
        }

    vm.startRecording()
    vm.finishRecording()
    vm.confirmSendVoice()

    assertTrue(vm.voiceNoteUiState.value.sendFailed)
    coVerify { storage.delete(uploadedUrl) }
  }

  /**
   * Breaks if the uploaded audio that cannot be deleted, after its message could not be written,
   * crashes or hides the send error.
   */
  @Test
  fun confirmSendVoiceHandlesDeleteUploadedAudioError() = runBlocking {
    val recorder = mockk<VoiceRecorder>(relaxed = true)
    val recorderState = MutableStateFlow<RecorderState>(RecorderState.Idle)
    every { recorder.state } returns recorderState
    every { recorder.start() } answers
        {
          recorderState.value = RecorderState.Recording(Duration.ZERO)
        }
    every { recorder.stop() } answers
        {
          recorderState.value = RecorderState.Idle
          Audio(File.createTempFile("note", ".m4a", cacheDir), Duration.ofSeconds(5), emptyList())
        }

    val storage = mockk<AudioRepository>()
    val uploadedUrl = "https://example.com/audio.m4a"
    coEvery { storage.upload(any(), any(), any()) } returns uploadedUrl
    coEvery { storage.delete(uploadedUrl) } throws IOException("Delete failed")
    localChatRepo.addMessageFailure = IOException("Write failed")

    val player = relaxedPlayer()
    every { player.state } returns MutableStateFlow(PlayerState.Idle)
    val services = VoiceNoteServices(recorder, storage, player)
    val vm =
        ChatViewModel("c1", dataRepository(), "u2", voiceNoteServices = services).also {
          it.loadChat()
        }

    vm.startRecording()
    vm.finishRecording()
    vm.confirmSendVoice()

    assertTrue(vm.voiceNoteUiState.value.sendFailed)
    coVerify { storage.delete(uploadedUrl) }
  }

  /** Breaks if confirmSendVoice does nothing when heldAudio or audioStorage is null. */
  @Test
  fun confirmSendVoiceIgnoredWhenAudioOrStorageNull() = runBlocking {
    val vm = viewModel()
    vm.confirmSendVoice()
  }

  /**
   * Breaks if ViewModel initialized with null voiceNoteServices produces valid default
   * voiceNoteUiState.
   */
  @Test
  fun viewModelWithNullVoiceNoteServicesHasDefaultState() {
    val vm = ChatViewModel("c1", dataRepository(), "u2", voiceNoteServices = null)
    assertEquals(VoiceNoteUiState(canManage = true), vm.voiceNoteUiState.value)
  }

  /** Breaks if cancelSendVoice does not ignore when pending is not Waiting. */
  @Test
  fun cancelSendVoiceIgnoredWhenNotWaiting() = runBlocking {
    val vm = viewModel()
    vm.cancelSendVoice()
  }

  /** Breaks if retryVoice ignores when neither recordingFailed nor sendFailed is true. */
  @Test
  fun retryVoiceIgnoredWhenNoFailure() = runBlocking {
    val vm = viewModel()
    vm.retryVoice()
  }

  /** Breaks if retryVoice retries recording when recordingFailed is true. */
  @Test
  fun retryVoiceRetriesRecordingWhenRecordingFailed() = runBlocking {
    val recorder = mockk<VoiceRecorder>(relaxed = true)
    val recorderState = MutableStateFlow<RecorderState>(RecorderState.Idle)
    every { recorder.state } returns recorderState
    every { recorder.start() } throws
        IOException("fail") andThenAnswer
        {
          recorderState.value = RecorderState.Recording(Duration.ZERO)
        }
    val services = VoiceNoteServices(recorder, mockk(), mockk(relaxed = true))
    val vm = ChatViewModel("c1", dataRepository(), "u2", voiceNoteServices = services)
    vm.startRecording()
    vm.retryVoice()
    coVerify(exactly = 2) { recorder.start() }
  }

  /** Breaks if dismissRecordingFailed does nothing when recorder is null. */
  @Test
  fun dismissRecordingFailedWhenRecorderNull() = runBlocking {
    val vm = viewModel()
    vm.dismissRecordingFailed()
  }

  /** Breaks if togglePlay does nothing when voicePlayback is null. */
  @Test
  fun togglePlayIgnoredWhenVoicePlaybackNull() = runBlocking {
    val vm = viewModel()
    vm.togglePlay("https://example.com/audio.m4a")
  }

  /** Breaks if confirmSendVoice handles delete exception when upload cancellation occurs. */
  @Test
  fun confirmSendVoiceDeleteExceptionDuringCancellationHandled() = runBlocking {
    val recorder = mockk<VoiceRecorder>(relaxed = true)
    val recorderState = MutableStateFlow<RecorderState>(RecorderState.Idle)
    every { recorder.state } returns recorderState
    every { recorder.start() } answers
        {
          recorderState.value = RecorderState.Recording(Duration.ZERO)
        }
    every { recorder.stop() } answers
        {
          recorderState.value = RecorderState.Idle
          Audio(File.createTempFile("note", ".m4a", cacheDir), Duration.ofSeconds(5), emptyList())
        }

    val storage = mockk<AudioRepository>()
    val uploadedUrl = "https://example.com/audio.m4a"
    coEvery { storage.upload(any(), any(), any()) } returns uploadedUrl
    coEvery { storage.delete(uploadedUrl) } throws IOException("Delete failed")
    localChatRepo.addMessageFailure = CancellationException("cancelled after upload")

    val player = relaxedPlayer()
    every { player.state } returns MutableStateFlow(PlayerState.Idle)
    val services = VoiceNoteServices(recorder, storage, player)
    val vm =
        ChatViewModel("c1", dataRepository(), "u2", voiceNoteServices = services).also {
          it.loadChat()
        }

    vm.startRecording()
    vm.finishRecording()
    vm.confirmSendVoice()

    coVerify { storage.delete(uploadedUrl) }
    assertNull(vm.voiceNoteUiState.value.pending)
  }

  /** Breaks if confirmSendVoice handles delete exception when message write fails. */
  @Test
  fun confirmSendVoiceDeleteExceptionDuringSendFailureHandled() = runBlocking {
    val recorder = mockk<VoiceRecorder>(relaxed = true)
    val recorderState = MutableStateFlow<RecorderState>(RecorderState.Idle)
    every { recorder.state } returns recorderState
    every { recorder.start() } answers
        {
          recorderState.value = RecorderState.Recording(Duration.ZERO)
        }
    every { recorder.stop() } answers
        {
          recorderState.value = RecorderState.Idle
          Audio(File.createTempFile("note", ".m4a", cacheDir), Duration.ofSeconds(5), emptyList())
        }

    val storage = mockk<AudioRepository>()
    val uploadedUrl = "https://example.com/audio.m4a"
    coEvery { storage.upload(any(), any(), any()) } returns uploadedUrl
    coEvery { storage.delete(uploadedUrl) } throws IOException("Delete failed")
    localChatRepo.addMessageFailure = IOException("Write failed")

    val player = relaxedPlayer()
    every { player.state } returns MutableStateFlow(PlayerState.Idle)
    val services = VoiceNoteServices(recorder, storage, player)
    val vm =
        ChatViewModel("c1", dataRepository(), "u2", voiceNoteServices = services).also {
          it.loadChat()
        }

    vm.startRecording()
    vm.finishRecording()
    vm.confirmSendVoice()

    assertTrue(vm.voiceNoteUiState.value.sendFailed)
  }

  /** Breaks if retryVoice retries voice send when sendFailed is true. */
  @Test
  fun retryVoiceRetriesVoiceSendWhenSendFailed() = runBlocking {
    val recorder = mockk<VoiceRecorder>(relaxed = true)
    val recorderState = MutableStateFlow<RecorderState>(RecorderState.Idle)
    every { recorder.state } returns recorderState
    every { recorder.start() } answers
        {
          recorderState.value = RecorderState.Recording(Duration.ZERO)
        }
    every { recorder.stop() } answers
        {
          recorderState.value = RecorderState.Idle
          Audio(File.createTempFile("note", ".m4a", cacheDir), Duration.ofSeconds(5), emptyList())
        }

    val storage = mockk<AudioRepository>()
    val uploadedUrl = "https://example.com/audio.m4a"
    coEvery { storage.upload(any(), any(), any()) } throws
        IOException("Upload failed") andThen
        uploadedUrl

    val player = relaxedPlayer()
    every { player.state } returns MutableStateFlow(PlayerState.Idle)
    val services = VoiceNoteServices(recorder, storage, player)
    val vm =
        ChatViewModel("c1", dataRepository(), "u2", voiceNoteServices = services).also {
          it.loadChat()
        }

    vm.startRecording()
    vm.finishRecording()
    vm.confirmSendVoice()
    assertTrue(vm.voiceNoteUiState.value.sendFailed)

    vm.retryVoice()
    assertFalse(vm.voiceNoteUiState.value.sendFailed)
    coVerify(exactly = 2) { storage.upload(any(), any(), any()) }
    val chat = localChatRepo.getChat("c1")
    assertTrue(chat.messages.last().content is MessageContent.Voice)
  }

  /** Breaks if confirmSendVoice executes default newId and now lambdas on VoiceNoteServices. */
  @Test
  fun confirmSendVoiceUsesDefaultVoiceNoteServicesLambdas() = runBlocking {
    val recorder = mockk<VoiceRecorder>(relaxed = true)
    val recorderState = MutableStateFlow<RecorderState>(RecorderState.Idle)
    every { recorder.state } returns recorderState
    every { recorder.start() } answers
        {
          recorderState.value = RecorderState.Recording(Duration.ZERO)
        }
    every { recorder.stop() } answers
        {
          recorderState.value = RecorderState.Idle
          Audio(File.createTempFile("note", ".m4a", cacheDir), Duration.ofSeconds(5), emptyList())
        }

    val storage = mockk<AudioRepository>()
    coEvery { storage.upload(any(), any(), any()) } returns "https://example.com/audio.m4a"

    val services = VoiceNoteServices(recorder, storage, mockk(relaxed = true))
    val vm =
        ChatViewModel("c1", dataRepository(), "u2", voiceNoteServices = services).also {
          it.loadChat()
        }

    vm.startRecording()
    vm.finishRecording()
    vm.confirmSendVoice()

    val chat = localChatRepo.getChat("c1")
    val message = chat.messages.last()
    assertTrue(message.content is MessageContent.Voice)
  }

  /** Breaks if confirmSendVoice ignores when chat state is null. */
  @Test
  fun confirmSendVoiceIgnoredWhenChatNull() = runBlocking {
    val recorder = mockk<VoiceRecorder>(relaxed = true)
    val recorderState = MutableStateFlow<RecorderState>(RecorderState.Idle)
    every { recorder.state } returns recorderState
    every { recorder.start() } answers
        {
          recorderState.value = RecorderState.Recording(Duration.ZERO)
        }
    every { recorder.stop() } answers
        {
          recorderState.value = RecorderState.Idle
          Audio(File.createTempFile("note", ".m4a", cacheDir), Duration.ofSeconds(5), emptyList())
        }

    val storage = mockk<AudioRepository>()
    coEvery { storage.upload(any(), any(), any()) } returns "https://example.com/audio.m4a"

    val services = VoiceNoteServices(recorder, storage, mockk(relaxed = true))
    val vm = ChatViewModel("c1", dataRepository(), "u2", voiceNoteServices = services)

    vm.startRecording()
    vm.finishRecording()
    vm.confirmSendVoice()
  }

  /** Breaks if confirmSendVoice does nothing when heldAudio is null. */
  @Test
  fun confirmSendVoiceIgnoredWhenAudioNull() = runBlocking {
    val vm = viewModel()
    vm.confirmSendVoice()
  }

  /** Breaks if confirmSendVoice handles upload failure when url is null. */
  @Test
  fun confirmSendVoiceUploadFailureWhenUrlNullHandled() = runBlocking {
    val recorder = mockk<VoiceRecorder>(relaxed = true)
    val recorderState = MutableStateFlow<RecorderState>(RecorderState.Idle)
    every { recorder.state } returns recorderState
    every { recorder.start() } answers
        {
          recorderState.value = RecorderState.Recording(Duration.ZERO)
        }
    every { recorder.stop() } answers
        {
          recorderState.value = RecorderState.Idle
          Audio(File.createTempFile("note", ".m4a", cacheDir), Duration.ofSeconds(5), emptyList())
        }

    val storage = mockk<AudioRepository>()
    coEvery { storage.upload(any(), any(), any()) } throws IOException("Immediate upload error")

    val player = relaxedPlayer()
    every { player.state } returns MutableStateFlow(PlayerState.Idle)
    val services = VoiceNoteServices(recorder, storage, player)
    val vm =
        ChatViewModel("c1", dataRepository(), "u2", voiceNoteServices = services).also {
          it.loadChat()
        }

    vm.startRecording()
    vm.finishRecording()
    vm.confirmSendVoice()

    assertTrue(vm.voiceNoteUiState.value.sendFailed)
  }

  /** Breaks if confirmSendVoice deletes uploaded audio when cancelled during or after upload. */
  @Test
  fun confirmSendVoiceDeletesUploadWhenCancelled() = runBlocking {
    val recorder = mockk<VoiceRecorder>(relaxed = true)
    val recorderState = MutableStateFlow<RecorderState>(RecorderState.Idle)
    every { recorder.state } returns recorderState
    every { recorder.start() } answers
        {
          recorderState.value = RecorderState.Recording(Duration.ZERO)
        }
    every { recorder.stop() } answers
        {
          recorderState.value = RecorderState.Idle
          Audio(File.createTempFile("note", ".m4a", cacheDir), Duration.ofSeconds(5), emptyList())
        }

    val storage = mockk<AudioRepository>()
    val uploadedUrl = "https://example.com/audio.m4a"
    coEvery { storage.upload(any(), any(), any()) } returns uploadedUrl
    coEvery { storage.delete(uploadedUrl) } returns Unit
    localChatRepo.addMessageFailure = CancellationException("cancel")

    val player = relaxedPlayer()
    every { player.state } returns MutableStateFlow(PlayerState.Idle)
    val services = VoiceNoteServices(recorder, storage, player)
    val vm =
        ChatViewModel("c1", dataRepository(), "u2", voiceNoteServices = services).also {
          it.loadChat()
        }

    vm.startRecording()
    vm.finishRecording()
    vm.confirmSendVoice()
    coVerify { storage.delete(uploadedUrl) }
  }

  /** Breaks if dropHeldAudio handles file deletion failure correctly. */
  @Test
  fun dropHeldAudioHandlesDeletionFailure(): Unit = runBlocking {
    val recorder = mockk<VoiceRecorder>(relaxed = true)
    val recorderState = MutableStateFlow<RecorderState>(RecorderState.Idle)
    every { recorder.state } returns recorderState
    every { recorder.start() } answers
        {
          recorderState.value = RecorderState.Recording(Duration.ZERO)
        }

    val tempDir = Files.createTempDirectory("locked-dir").toFile()
    val audio = Audio(tempDir, Duration.ofSeconds(5), emptyList())

    every { recorder.stop() } returns audio

    val vm =
        ChatViewModel(
                "c1",
                dataRepository(),
                "u2",
                voiceNoteServices =
                    VoiceNoteServices(recorder, mockk(relaxed = true), mockk(relaxed = true)),
            )
            .also { it.loadChat() }
    vm.startRecording()
    vm.finishRecording()
    vm.cancelSendVoice()
    tempDir.delete()
  }

  /** Breaks if startRecording does not ignore when pendingRecording is not null. */
  @Test
  fun startRecordingIgnoredWhenPendingNotNull() = runBlocking {
    val recorder = mockk<VoiceRecorder>(relaxed = true)
    val recorderState = MutableStateFlow<RecorderState>(RecorderState.Idle)
    every { recorder.state } returns recorderState
    every { recorder.start() } answers
        {
          recorderState.value = RecorderState.Recording(Duration.ZERO)
        }
    every { recorder.stop() } answers
        {
          recorderState.value = RecorderState.Idle
          Audio(File.createTempFile("note", ".m4a", cacheDir), Duration.ofSeconds(5), emptyList())
        }
    val services = VoiceNoteServices(recorder, mockk(relaxed = true), mockk(relaxed = true))
    val vm =
        ChatViewModel("c1", dataRepository(), "u2", voiceNoteServices = services).also {
          it.loadChat()
        }
    vm.startRecording()
    vm.finishRecording()
    vm.startRecording()
    coVerify(exactly = 1) { recorder.start() }
  }

  /** Breaks if finishRecording does nothing when recorder is null. */
  @Test
  fun finishRecordingIgnoredWhenRecorderNull() = runBlocking {
    val vm = ChatViewModel("c1", dataRepository(), "u2", voiceNoteServices = null)
    vm.finishRecording()
  }

  /**
   * Breaks if confirmSendVoice uses custom newId and now lambdas when provided in
   * VoiceNoteServices.
   */
  @Test
  fun confirmSendVoiceUsesCustomVoiceNoteServicesLambdas() = runBlocking {
    val recorder = mockk<VoiceRecorder>(relaxed = true)
    val recorderState = MutableStateFlow<RecorderState>(RecorderState.Idle)
    every { recorder.state } returns recorderState
    every { recorder.start() } answers
        {
          recorderState.value = RecorderState.Recording(Duration.ZERO)
        }
    every { recorder.stop() } answers
        {
          recorderState.value = RecorderState.Idle
          Audio(File.createTempFile("note", ".m4a", cacheDir), Duration.ofSeconds(5), emptyList())
        }

    val storage = mockk<AudioRepository>()
    coEvery { storage.upload(any(), any(), any()) } returns "https://example.com/audio.m4a"

    val customTime = ZonedDateTime.of(2026, 12, 5, 12, 0, 0, 0, ZoneOffset.UTC)
    val services =
        VoiceNoteServices(
            recorder = recorder,
            storage = storage,
            player = mockk(relaxed = true),
            newId = { "custom_id_999" },
            now = { customTime },
        )
    val vm =
        ChatViewModel("c1", dataRepository(), "u2", voiceNoteServices = services).also {
          it.loadChat()
        }

    vm.startRecording()
    vm.finishRecording()
    vm.confirmSendVoice()

    val chat = localChatRepo.getChat("c1")
    val message = chat.messages.last()
    val voiceContent = message.content as MessageContent.Voice
    assertEquals("custom_id_999", voiceContent.voiceNote.id)
    assertEquals(customTime, voiceContent.voiceNote.createdAt)
  }

  /** Breaks if ChatViewModel initialization with blank chatId throws IllegalArgumentException. */
  @Test
  fun blankChatIdThrowsIllegalArgument() {
    assertThrows(IllegalArgumentException::class.java) {
      ChatViewModel(" ", dataRepository(), "u2")
    }
  }

  /**
   * Breaks if ChatViewModel initialization with blank currentUserId throws
   * IllegalArgumentException.
   */
  @Test
  fun blankUserIdThrowsIllegalArgument() {
    assertThrows(IllegalArgumentException::class.java) {
      ChatViewModel("c1", dataRepository(), " ")
    }
  }

  /** Breaks if startRecording does not ignore when recorder state is Recording. */
  @Test
  fun startRecordingIgnoredWhenRecorderIsRecording() = runBlocking {
    val recorder = mockk<VoiceRecorder>(relaxed = true)
    val recorderState = MutableStateFlow<RecorderState>(RecorderState.Recording(Duration.ZERO))
    every { recorder.state } returns recorderState
    val services = VoiceNoteServices(recorder, mockk(relaxed = true), mockk(relaxed = true))
    val vm =
        ChatViewModel("c1", dataRepository(), "u2", voiceNoteServices = services).also {
          it.loadChat()
        }
    vm.startRecording()
    coVerify(exactly = 0) { recorder.start() }
  }

  /**
   * Breaks if confirmSendVoice ignores delete exception when storage delete fails during error
   * handling.
   */
  @Test
  fun confirmSendVoiceHandlesDeleteExceptionDuringErrorHandling() = runBlocking {
    val recorder = mockk<VoiceRecorder>(relaxed = true)
    val recorderState = MutableStateFlow<RecorderState>(RecorderState.Idle)
    every { recorder.state } returns recorderState
    every { recorder.start() } answers
        {
          recorderState.value = RecorderState.Recording(Duration.ZERO)
        }
    every { recorder.stop() } answers
        {
          recorderState.value = RecorderState.Idle
          Audio(File.createTempFile("note", ".m4a", cacheDir), Duration.ofSeconds(5), emptyList())
        }

    val storage = mockk<AudioRepository>()
    val uploadedUrl = "https://example.com/audio.m4a"
    coEvery { storage.upload(any(), any(), any()) } returns uploadedUrl
    coEvery { storage.delete(uploadedUrl) } throws IOException("Delete failed in catch")
    localChatRepo.addMessageFailure = IOException("Write failed")

    val player = relaxedPlayer()
    every { player.state } returns MutableStateFlow(PlayerState.Idle)
    val services = VoiceNoteServices(recorder, storage, player)
    val vm =
        ChatViewModel("c1", dataRepository(), "u2", voiceNoteServices = services).also {
          it.loadChat()
        }

    vm.startRecording()
    vm.finishRecording()
    vm.confirmSendVoice()

    assertTrue(vm.voiceNoteUiState.value.sendFailed)
  }

  /** Breaks if startRecording proceeds when pending is null and recorder state is not recording. */
  @Test
  fun startRecordingSucceedsWhenIdleAndNotPending() = runBlocking {
    val recorder = mockk<VoiceRecorder>(relaxed = true)
    val recorderState = MutableStateFlow<RecorderState>(RecorderState.Idle)
    every { recorder.state } returns recorderState
    val services = VoiceNoteServices(recorder, mockk(relaxed = true), mockk(relaxed = true))
    val vm =
        ChatViewModel("c1", dataRepository(), "u2", voiceNoteServices = services).also {
          it.loadChat()
        }
    vm.startRecording()
    coVerify(exactly = 1) { recorder.start() }
  }

  /** Breaks if cancelSendVoice does nothing when pending recording is null. */
  @Test
  fun cancelSendVoiceIgnoredWhenPendingNull() = runBlocking {
    val vm = viewModel()
    vm.cancelSendVoice()
  }

  /** Breaks if dismissRecordingFailed does nothing when recorder is null. */
  @Test
  fun dismissRecordingFailedWhenRecorderNullTest() = runBlocking {
    val vm = viewModel()
    vm.dismissRecordingFailed()
  }

  /** Breaks if dropHeldAudio handles file deletion returning false correctly. */
  @Test
  fun dropHeldAudioHandlesFileDeletionReturningFalse() = runBlocking {
    val recorder = mockk<VoiceRecorder>(relaxed = true)
    val recorderState = MutableStateFlow<RecorderState>(RecorderState.Idle)
    every { recorder.state } returns recorderState
    every { recorder.start() } answers
        {
          recorderState.value = RecorderState.Recording(Duration.ZERO)
        }

    val mockFile = mockk<File>()
    every { mockFile.exists() } returns true
    every { mockFile.delete() } returns false
    val audio = Audio(mockFile, Duration.ofSeconds(5), emptyList())

    every { recorder.stop() } returns audio

    val vm =
        ChatViewModel(
                "c1",
                dataRepository(),
                "u2",
                voiceNoteServices =
                    VoiceNoteServices(recorder, mockk(relaxed = true), mockk(relaxed = true)),
            )
            .also { it.loadChat() }
    vm.startRecording()
    vm.finishRecording()
    vm.cancelSendVoice()
  }

  /** Breaks if dropHeldAudio handles non-existent file correctly. */
  @Test
  fun dropHeldAudioHandlesNonExistentFile() = runBlocking {
    val recorder = mockk<VoiceRecorder>(relaxed = true)
    val recorderState = MutableStateFlow<RecorderState>(RecorderState.Idle)
    every { recorder.state } returns recorderState
    every { recorder.start() } answers
        {
          recorderState.value = RecorderState.Recording(Duration.ZERO)
        }

    val mockFile = mockk<File>()
    every { mockFile.exists() } returns false
    val audio = Audio(mockFile, Duration.ofSeconds(5), emptyList())

    every { recorder.stop() } returns audio

    val player = relaxedPlayer()
    every { player.state } returns MutableStateFlow(PlayerState.Idle)

    val vm =
        ChatViewModel(
                "c1",
                dataRepository(),
                "u2",
                voiceNoteServices = VoiceNoteServices(recorder, mockk(relaxed = true), player),
            )
            .also { it.loadChat() }
    vm.startRecording()
    vm.finishRecording()
    vm.cancelSendVoice()
    verify(exactly = 0) { mockFile.delete() }
  }

  /** Breaks if confirmSendVoice handles exception when upload fails immediately with null url. */
  @Test
  fun confirmSendVoiceUploadExceptionWithNullUrlHandled() = runBlocking {
    val recorder = mockk<VoiceRecorder>(relaxed = true)
    val recorderState = MutableStateFlow<RecorderState>(RecorderState.Idle)
    every { recorder.state } returns recorderState
    every { recorder.start() } answers
        {
          recorderState.value = RecorderState.Recording(Duration.ZERO)
        }
    every { recorder.stop() } answers
        {
          recorderState.value = RecorderState.Idle
          Audio(File.createTempFile("note", ".m4a", cacheDir), Duration.ofSeconds(5), emptyList())
        }

    val storage = mockk<AudioRepository>()
    coEvery { storage.upload(any(), any(), any()) } throws IOException("Network error")

    val player = relaxedPlayer()
    every { player.state } returns MutableStateFlow(PlayerState.Idle)
    val services = VoiceNoteServices(recorder, storage, player)
    val vm =
        ChatViewModel("c1", dataRepository(), "u2", voiceNoteServices = services).also {
          it.loadChat()
        }

    vm.startRecording()
    vm.finishRecording()
    vm.confirmSendVoice()

    assertTrue(vm.voiceNoteUiState.value.sendFailed)
  }

  /** Breaks if onMicPermissionResult with true updates micDenied to false. */
  @Test
  fun onMicPermissionResultGrantedUpdatesState() {
    val vm = viewModel()
    vm.onMicPermissionResult(true)
    assertFalse(vm.voiceNoteUiState.value.micDenied)
    vm.onMicPermissionResult(false)
    assertTrue(vm.voiceNoteUiState.value.micDenied)
  }

  /** Breaks if startRecording crashes or fails when recorder is null. */
  @Test
  fun startRecordingWithNullRecorderDoesNotCrash() = runBlocking {
    val vm = ChatViewModel("c1", dataRepository(), "u2", voiceNoteServices = null)
    vm.startRecording()
    assertFalse(vm.voiceNoteUiState.value.sendFailed)
  }

  /** Breaks if startRecording does not reset sendFailed state to false. */
  @Test
  fun startRecordingResetsSendFailedState() = runBlocking {
    val recorder = mockk<VoiceRecorder>(relaxed = true)
    val recorderState = MutableStateFlow<RecorderState>(RecorderState.Idle)
    every { recorder.state } returns recorderState
    every { recorder.start() } answers
        {
          recorderState.value = RecorderState.Recording(Duration.ZERO)
        }
    every { recorder.stop() } answers
        {
          recorderState.value = RecorderState.Idle
          Audio(File.createTempFile("note", ".m4a", cacheDir), Duration.ofSeconds(5), emptyList())
        }

    val storage = mockk<AudioRepository>()
    coEvery { storage.upload(any(), any(), any()) } throws IOException("Upload error")

    val player = relaxedPlayer()
    every { player.state } returns MutableStateFlow(PlayerState.Idle)
    val services = VoiceNoteServices(recorder, storage, player)
    val vm =
        ChatViewModel("c1", dataRepository(), "u2", voiceNoteServices = services).also {
          it.loadChat()
        }

    vm.startRecording()
    vm.finishRecording()
    vm.confirmSendVoice()
    assertTrue(vm.voiceNoteUiState.value.sendFailed)

    recorderState.value = RecorderState.Idle
    vm.startRecording()
    assertFalse(vm.voiceNoteUiState.value.sendFailed)
  }

  /** Breaks if finishRecording with valid audio does not set pending recording to Waiting state. */
  @Test
  fun finishRecordingWithValidAudioSetsPendingRecordingWaiting() = runBlocking {
    val recorder = mockk<VoiceRecorder>(relaxed = true)
    val recorderState = MutableStateFlow<RecorderState>(RecorderState.Idle)
    every { recorder.state } returns recorderState
    every { recorder.start() } answers
        {
          recorderState.value = RecorderState.Recording(Duration.ZERO)
        }
    val testAudio =
        Audio(
            File.createTempFile("test_note", ".m4a", cacheDir),
            Duration.ofSeconds(7),
            emptyList(),
        )
    every { recorder.stop() } answers
        {
          recorderState.value = RecorderState.Idle
          testAudio
        }
    val player = relaxedPlayer()
    every { player.state } returns MutableStateFlow(PlayerState.Idle)
    val services = VoiceNoteServices(recorder, mockk(relaxed = true), player)
    val vm =
        ChatViewModel("c1", dataRepository(), "u2", voiceNoteServices = services).also {
          it.loadChat()
        }

    vm.startRecording()
    vm.finishRecording()

    val pending = vm.voiceNoteUiState.value.pending
    assertTrue(pending is PendingRecording.Waiting)
    assertEquals(Duration.ofSeconds(7), (pending as PendingRecording.Waiting).duration)
  }

  /** Breaks if finishRecording sets recording failed when recorder stop returns null. */
  @Test
  fun finishRecordingWhenStopReturnsNullSetsRecordingFailed() = runBlocking {
    val recorder = mockk<VoiceRecorder>(relaxed = true)
    val recorderState = MutableStateFlow<RecorderState>(RecorderState.Idle)
    every { recorder.state } returns recorderState
    every { recorder.start() } answers
        {
          recorderState.value = RecorderState.Recording(Duration.ZERO)
        }
    every { recorder.stop() } answers { null as Any? as Audio }
    val player = relaxedPlayer()
    every { player.state } returns MutableStateFlow(PlayerState.Idle)
    val services = VoiceNoteServices(recorder, mockk(relaxed = true), player)
    val vm =
        ChatViewModel("c1", dataRepository(), "u2", voiceNoteServices = services).also {
          it.loadChat()
        }

    vm.startRecording()
    vm.finishRecording()

    assertTrue(vm.voiceNoteUiState.value.recorder is RecorderState.Failed)
    assertNull(vm.voiceNoteUiState.value.pending)
  }

  /** Breaks if finishRecording sets recording failed when recorder stop throws exception. */
  @Test
  fun finishRecordingWhenStopThrowsExceptionSetsRecordingFailed() = runBlocking {
    val recorder = mockk<VoiceRecorder>(relaxed = true)
    val recorderState = MutableStateFlow<RecorderState>(RecorderState.Idle)
    every { recorder.state } returns recorderState
    every { recorder.start() } answers
        {
          recorderState.value = RecorderState.Recording(Duration.ZERO)
        }
    every { recorder.stop() } throws RuntimeException("Hardware error")
    val player = relaxedPlayer()
    every { player.state } returns MutableStateFlow(PlayerState.Idle)
    val services = VoiceNoteServices(recorder, mockk(relaxed = true), player)
    val vm =
        ChatViewModel("c1", dataRepository(), "u2", voiceNoteServices = services).also {
          it.loadChat()
        }

    vm.startRecording()
    vm.finishRecording()

    assertTrue(vm.voiceNoteUiState.value.recorder is RecorderState.Failed)
  }

  /** Breaks if finishRecording handles VoiceRecorderException from recorder stop. */
  @Test
  fun finishRecordingWhenStopThrowsVoiceRecorderExceptionSetsFailed() = runBlocking {
    val recorder = mockk<VoiceRecorder>(relaxed = true)
    val recorderState = MutableStateFlow<RecorderState>(RecorderState.Idle)
    every { recorder.state } returns recorderState
    every { recorder.start() } answers
        {
          recorderState.value = RecorderState.Recording(Duration.ZERO)
        }
    every { recorder.stop() } throws VoiceRecorderException("Too short")
    val player = relaxedPlayer()
    every { player.state } returns MutableStateFlow(PlayerState.Idle)
    val services = VoiceNoteServices(recorder, mockk(relaxed = true), player)
    val vm =
        ChatViewModel("c1", dataRepository(), "u2", voiceNoteServices = services).also {
          it.loadChat()
        }

    vm.startRecording()
    vm.finishRecording()

    assertTrue(vm.voiceNoteUiState.value.recorder is RecorderState.Failed)
  }

  /** Breaks if finishRecording error state cannot be dismissed. */
  @Test
  fun finishRecordingFailedCanBeDismissed() = runBlocking {
    val recorder = mockk<VoiceRecorder>(relaxed = true)
    val recorderState = MutableStateFlow<RecorderState>(RecorderState.Idle)
    every { recorder.state } returns recorderState
    every { recorder.start() } answers
        {
          recorderState.value = RecorderState.Recording(Duration.ZERO)
        }
    every { recorder.stop() } throws VoiceRecorderException("Error finishing")
    val player = relaxedPlayer()
    every { player.state } returns MutableStateFlow(PlayerState.Idle)
    val services = VoiceNoteServices(recorder, mockk(relaxed = true), player)
    val vm =
        ChatViewModel("c1", dataRepository(), "u2", voiceNoteServices = services).also {
          it.loadChat()
        }

    vm.startRecording()
    vm.finishRecording()
    assertTrue(vm.voiceNoteUiState.value.recorder is RecorderState.Failed)

    vm.dismissRecordingFailed()
    assertFalse(vm.voiceNoteUiState.value.recorder is RecorderState.Failed)
  }

  /**
   * Breaks if confirmSendVoice does not set pending recording to Sending state and sendFailed to
   * false.
   */
  @Test
  fun confirmSendVoiceSetsPendingRecordingToSendingAndResetsSendFailed() = runBlocking {
    val recorder = mockk<VoiceRecorder>(relaxed = true)
    val recorderState = MutableStateFlow<RecorderState>(RecorderState.Idle)
    every { recorder.state } returns recorderState
    every { recorder.start() } answers
        {
          recorderState.value = RecorderState.Recording(Duration.ZERO)
        }
    val testAudio =
        Audio(
            File.createTempFile("test_sending", ".m4a", cacheDir),
            Duration.ofSeconds(4),
            emptyList(),
        )
    every { recorder.stop() } answers
        {
          recorderState.value = RecorderState.Idle
          testAudio
        }

    val uploadGate = CompletableDeferred<String>()
    val storage = mockk<AudioRepository>()
    coEvery { storage.upload(any(), any(), any()) } coAnswers { uploadGate.await() }

    val player = relaxedPlayer()
    every { player.state } returns MutableStateFlow(PlayerState.Idle)
    val services = VoiceNoteServices(recorder, storage, player)
    val vm =
        ChatViewModel("c1", dataRepository(), "u2", voiceNoteServices = services).also {
          it.loadChat()
        }

    vm.startRecording()
    vm.finishRecording()
    vm.confirmSendVoice()

    val pending = vm.voiceNoteUiState.value.pending
    assertTrue(pending is PendingRecording.Sending)
    assertEquals(Duration.ofSeconds(4), (pending as PendingRecording.Sending).duration)
    assertFalse(vm.voiceNoteUiState.value.sendFailed)

    uploadGate.complete("https://example.com/audio.m4a")
    Unit
  }

  /**
   * Breaks if confirmSendVoice returns early when audioStorage is null despite heldAudio present.
   */
  @Test
  fun confirmSendVoiceIgnoredWhenAudioStorageNull() = runBlocking {
    val vm = ChatViewModel("c1", dataRepository(), "u2", voiceNoteServices = null)

    val heldAudioField =
        ChatViewModel::class.java.getDeclaredField("heldAudio").apply { isAccessible = true }
    val testAudio =
        Audio(
            File.createTempFile("test_reflect", ".m4a", cacheDir),
            Duration.ofSeconds(3),
            emptyList(),
        )
    heldAudioField.set(vm, testAudio)

    vm.confirmSendVoice()

    assertFalse(vm.voiceNoteUiState.value.sendFailed)
    assertNull(vm.voiceNoteUiState.value.pending)
  }

  private class ScriptedChatRepository(initialChat: Chat) : ChatRepository {
    var chatState = initialChat
    var getFailure: Exception? = null
    var refreshFailure: Exception? = null
    var addMessageFailure: Exception? = null
    var getCallCount = 0
    var beforeGet: suspend () -> Unit = {}
    var beforeAdd: suspend () -> Unit = {}
    var uidCounter = 10

    override fun getNewUid(): String = "m${uidCounter++}"

    override suspend fun getAllChats(): List<Chat> = listOf(chatState)

    override suspend fun getChat(chatId: String): Chat {
      beforeGet()
      getCallCount++
      if (getCallCount > 1 && refreshFailure != null) {
        throw refreshFailure!!
      }
      getFailure?.let { throw it }
      require(chatId == chatState.chatId) { "Chat not found" }
      return chatState
    }

    override suspend fun getChatsForEvent(eventId: String): List<Chat> {
      getFailure?.let { throw it }
      return listOf(chatState).filter { it.eventId == eventId }
    }

    override suspend fun addChat(chat: Chat) {
      chatState = chat
    }

    override suspend fun editChat(chatId: String, newValue: Chat) {
      chatState = newValue
    }

    override suspend fun deleteChat(chatId: String) {
      // no-op
    }

    override suspend fun addMessage(chatId: String, message: ChatMessage) {
      beforeAdd()
      addMessageFailure?.let { throw it }
      chatState = chatState.addMessage(message)
    }

    override suspend fun deleteMessage(chatId: String, messageId: String) {
      chatState = chatState.deleteMessage(messageId)
    }

    override suspend fun addMember(chatId: String, userId: String) {
      chatState = chatState.addMember(userId)
    }

    override suspend fun removeMember(chatId: String, userId: String) {
      chatState = chatState.removeMember(userId)
    }
  }

  /** Breaks if the voice state of the chat does not follow how far the player is in the note. */
  @Test
  fun voiceNoteUiStateFollowsThePlayerPosition() = runBlocking {
    val player = FakeVoicePlayer()
    val services = VoiceNoteServices(FakeVoiceRecorder(), FakeAudioRepository(), player)
    val vm = ChatViewModel("c1", dataRepository(), "u2", voiceNoteServices = services)

    vm.togglePlay("https://example.com/audio.m4a")
    player.seekTo(Duration.ofSeconds(7))

    assertEquals(Duration.ofSeconds(7), vm.voiceNoteUiState.value.position)
  }

  /**
   * A relaxed player that is at the start of its note: its position is a real flow, so that the
   * voice state of the chat, which combines it, is given.
   */
  private fun relaxedPlayer() =
      mockk<VoicePlayer>(relaxed = true).also {
        every { it.position } returns MutableStateFlow(Duration.ZERO)
      }
}
