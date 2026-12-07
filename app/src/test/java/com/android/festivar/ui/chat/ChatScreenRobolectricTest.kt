// Co-authored-by: Gemini
// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
package com.android.festivar.ui.chat

import android.app.Activity
import android.content.ContentResolver
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.core.app.ActivityOptionsCompat
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.festivar.R
import com.android.festivar.model.chat.Chat
import com.android.festivar.model.chat.ChatMessage
import com.android.festivar.model.chat.ChatRepository
import com.android.festivar.model.chat.MessageContent
import com.android.festivar.model.datarepository.DataRepositoryLocal
import com.android.festivar.model.event.Event
import com.android.festivar.model.event.EventsRepositoryLocal
import com.android.festivar.model.event.role.Role
import com.android.festivar.model.images.ImageStorage
import com.android.festivar.model.user.User
import com.android.festivar.model.user.UsersRepositoryLocal
import com.android.festivar.ui.components.RetryButtonTestTags
import com.android.festivar.ui.theme.AppTheme
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import java.io.ByteArrayInputStream
import java.io.IOException
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.ZonedDateTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Unit tests for [ChatScreen] running on Robolectric to ensure UI functionality and coverage. */
@RunWith(AndroidJUnit4::class)
class ChatScreenRobolectricTest {

  @get:Rule val composeTestRule = createComposeRule()

  private class TestActivityResultRegistry : ActivityResultRegistry() {
    private var requestCode: Int? = null

    override fun <I, O> onLaunch(
        requestCode: Int,
        contract: ActivityResultContract<I, O>,
        input: I,
        options: ActivityOptionsCompat?,
    ) {
      this.requestCode = requestCode
    }

    fun dispatchResult(uri: Uri?) {
      dispatchResult(
          requireNotNull(requestCode),
          Activity.RESULT_OK,
          uri?.let { Intent().setData(it) },
      )
    }
  }

  private val userCamille = User("u1", name = "Camille", surname = "Durand")
  private val userVous = User("u2", name = "Manon", surname = "Servoz")

  private val chatDate = LocalDate.of(2026, 10, 17)
  private val sampleChat =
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
              ),
          members = listOf("u1", "u2"),
      )
  private val event =
      Event(
          eventId = "e1",
          ownerId = "u1",
          title = "Festival",
          members = listOf(userCamille, userVous),
          roles = mapOf("u1" to Role.OWNER, "u2" to Role.STAFF),
          startDate = sampleChat.messages.first().sentAt.minusDays(1),
          endDate = sampleChat.messages.first().sentAt.plusDays(1),
          chatIds = listOf("c1"),
      )

  /** Breaks if the top bar fails to display the custom title or trigger the back callback. */
  @Test
  fun topBarDisplaysTitleAndTriggersBack() {
    var backClicked = false
    composeTestRule.setContent {
      AppTheme {
        ChatContent(
            state =
                ChatUiState(
                    chat = sampleChat.copy(name = "Equipe Securite"),
                    isLoading = false,
                ),
            currentUserId = "u2",
            chatTitle = "Equipe Securite",
            onBack = { backClicked = true },
        )
      }
    }

    composeTestRule.onNodeWithText("Equipe Securite").assertIsDisplayed()
    composeTestRule.onNodeWithTag(ChatScreenTestTags.BACK_BUTTON).performClick()
    assertTrue(backClicked)
  }

  /** Breaks if delete controls appear for incoming messages or fail to target own messages. */
  @Test
  fun deleteControlAppearsOnlyForOwnMessages() {
    val deletedMessageIds = mutableListOf<String>()
    composeTestRule.setContent {
      AppTheme {
        ChatContent(
            state = ChatUiState(chat = sampleChat, isLoading = false, isMember = true),
            currentUserId = "u2",
            onDeleteMessage = deletedMessageIds::add,
        )
      }
    }

    composeTestRule.onAllNodesWithTag(ChatMessageTestTags.DELETE).assertCountEquals(1)
    composeTestRule.onNodeWithTag(ChatMessageTestTags.DELETE).performClick()
    assertEquals(listOf("m2"), deletedMessageIds)
  }

  /** Breaks if Back silently discards an unsent draft instead of confirming the loss. */
  @Test
  fun backConfirmsBeforeDiscardingUnsentDraft() {
    var backCalled = false
    composeTestRule.setContent {
      AppTheme {
        ChatContent(
            state = ChatUiState(chat = sampleChat, isLoading = false, isMember = true),
            currentUserId = "u2",
            onBack = { backCalled = true },
        )
      }
    }

    composeTestRule.onNodeWithTag(ChatScreenTestTags.INPUT_FIELD).performTextInput("Keep this")
    composeTestRule.onNodeWithTag(ChatScreenTestTags.BACK_BUTTON).performClick()
    composeTestRule
        .onNodeWithText("Leave this chat and lose your unsent message?")
        .assertIsDisplayed()
    assertEquals(false, backCalled)

    composeTestRule.onNodeWithText("Stay").performClick()
    composeTestRule
        .onNodeWithTag(ChatScreenTestTags.INPUT_FIELD)
        .assertTextEquals("Keep this", "9/1000")
    composeTestRule.onNodeWithTag(ChatScreenTestTags.BACK_BUTTON).performClick()
    composeTestRule.onNodeWithText("Leave").performClick()
    assertTrue(backCalled)
  }

  /** Breaks if the screen fails to display a loading indicator when loading without data. */
  @Test
  fun displaysLoadingIndicatorWhenLoadingWithoutChat() {
    composeTestRule.setContent {
      AppTheme {
        ChatContent(
            state = ChatUiState(chat = null, isLoading = true),
            currentUserId = "u2",
        )
      }
    }

    composeTestRule.onNodeWithTag(ChatScreenTestTags.LOADING).assertIsDisplayed()
  }

  /**
   * Breaks if a chat that is not loading and has no data still shows the loader or a message list.
   */
  @Test
  fun displaysNeitherLoadingNorChatWhenChatNullAndNotLoading() {
    composeTestRule.setContent {
      AppTheme {
        ChatContent(
            state = ChatUiState(chat = null, isLoading = false),
            currentUserId = "u2",
        )
      }
    }

    composeTestRule.onNodeWithTag(ChatScreenTestTags.LOADING).assertDoesNotExist()
    composeTestRule.onNodeWithTag(ChatScreenTestTags.MESSAGE_LIST).assertDoesNotExist()
  }

  /** Breaks if reloading a chat that is already shown hides its messages behind the loader. */
  @Test
  fun rendersChatWhenLoadingWithExistingChat() {
    composeTestRule.setContent {
      AppTheme {
        ChatContent(
            state =
                ChatUiState(
                    chat = sampleChat,
                    authors = mapOf("u1" to userCamille, "u2" to userVous),
                    isLoading = true,
                ),
            currentUserId = "u2",
            clockToday = chatDate,
        )
      }
    }

    composeTestRule.onNodeWithTag(ChatScreenTestTags.LOADING).assertDoesNotExist()
    composeTestRule.onNodeWithTag(ChatScreenTestTags.MESSAGE_LIST).assertIsDisplayed()
  }

  /** Breaks if an empty chat fails to display the empty chat placeholder message. */
  @Test
  fun displaysEmptyMessageWhenChatHasNoMessages() {
    composeTestRule.setContent {
      AppTheme {
        ChatContent(
            state = ChatUiState(chat = Chat("c1", "e1"), isLoading = false),
            currentUserId = "u2",
        )
      }
    }

    composeTestRule.onNodeWithTag(ChatScreenTestTags.EMPTY_CHAT).assertIsDisplayed()
  }

  /**
   * Breaks if the chat does not show the date header of its day, the author and time line of a
   * message from another user, or the text of each message.
   */
  @Test
  fun rendersMessagesAndDateHeadersCorrectly() {
    composeTestRule.setContent {
      AppTheme {
        ChatContent(
            state =
                ChatUiState(
                    chat = sampleChat,
                    authors = mapOf("u1" to userCamille, "u2" to userVous),
                    isLoading = false,
                ),
            currentUserId = "u2",
            clockToday = chatDate,
        )
      }
    }

    composeTestRule
        .onNodeWithTag(ChatScreenTestTags.dateHeader(chatDate.toString()))
        .assertIsDisplayed()
    composeTestRule.onNodeWithText("CAMILLE · 13:58").assertIsDisplayed()
    composeTestRule
        .onNodeWithText("On se retrouve à 18 h pour installer les tables ?")
        .assertIsDisplayed()
    composeTestRule.onNodeWithText("Oui, je m'occupe de la grande salle.").assertIsDisplayed()
  }

  /** Breaks if the user cannot type into the input field and submit a new text message. */
  @Test
  fun typingMessageEnablesSendButtonAndTriggersCallback() {
    var sentMessage: String? = null
    composeTestRule.setContent {
      AppTheme {
        ChatContent(
            state = ChatUiState(chat = sampleChat, isLoading = false, isMember = true),
            currentUserId = "u2",
            onSendMessage = { sentMessage = it },
        )
      }
    }

    composeTestRule.onNodeWithTag(ChatScreenTestTags.SEND_BUTTON).assertIsNotEnabled()

    composeTestRule
        .onNodeWithTag(ChatScreenTestTags.INPUT_FIELD)
        .performTextInput("Chaque table à sa place !!!")

    composeTestRule.onNodeWithTag(ChatScreenTestTags.SEND_BUTTON).assertIsEnabled()
    composeTestRule.onNodeWithTag(ChatScreenTestTags.SEND_BUTTON).performClick()

    assertEquals("Chaque table à sa place !!!", sentMessage)
  }

  /** Breaks if clicking the attach image button does not trigger the photo picker. */
  @Test
  fun attachImageButtonTriggersPhotoPicker() {
    val launchPhotoPicker = mockk<(String) -> Unit>(relaxed = true)

    composeTestRule.setContent {
      AppTheme {
        ChatContent(
            state = ChatUiState(chat = sampleChat, isLoading = false, isMember = true),
            currentUserId = "u2",
            launchPhotoPicker = launchPhotoPicker,
        )
      }
    }

    composeTestRule.onNodeWithTag(ChatScreenTestTags.ATTACH_IMAGE_BUTTON).performClick()
    verify(exactly = 1) { launchPhotoPicker("image/*") }
  }

  /** Breaks if clicking disabled send button invokes onSendMessage. */
  @Test
  fun sendButtonWhenDisabledDoesNotTriggerSendMessage() {
    var sentMessage: String? = null
    composeTestRule.setContent {
      AppTheme {
        ChatContent(
            state = ChatUiState(chat = sampleChat, isLoading = false, isMember = true),
            currentUserId = "u2",
            onSendMessage = { sentMessage = it },
        )
      }
    }

    composeTestRule.onNodeWithTag(ChatScreenTestTags.SEND_BUTTON).performClick()
    assertNull(sentMessage)
  }

  /** Breaks if a load error shows no error, or its Retry does not call onRetry. */
  @Test
  fun displaysErrorAndTriggersRetry() {
    var retryClicked = false
    composeTestRule.setContent {
      AppTheme {
        ChatContent(
            state =
                ChatUiState(
                    chat = null,
                    isLoading = false,
                    errorMsg = R.string.chat_load_failed,
                ),
            currentUserId = "u2",
            onRetry = { retryClicked = true },
        )
      }
    }

    composeTestRule.onNodeWithTag(ChatScreenTestTags.ERROR).assertIsDisplayed()
    composeTestRule.onNodeWithTag(RetryButtonTestTags.BUTTON).performClick()
    assertTrue(retryClicked)
  }

  /** Breaks if a failed send shows no error, or Retry does not send the failed message again. */
  @Test
  fun displaysSendErrorAndRetriesFailedSend() {
    val usersRepo = UsersRepositoryLocal(listOf(userCamille, userVous))
    val localChatRepo = ScriptedChatRepository(sampleChat)
    localChatRepo.addMessageFailure = IOException("offline")
    val dataRepo =
        DataRepositoryLocal(
            authRepository = mockk(),
            eventsRepository = EventsRepositoryLocal(listOf(event)),
            usersRepository = usersRepo,
            chatRepository = localChatRepo,
        )
    val viewModel = ChatViewModel("e1", "c1", dataRepo, "u2")

    composeTestRule.setContent { AppTheme { ChatScreen(viewModel = viewModel) } }

    composeTestRule.waitForIdle()
    composeTestRule
        .onNodeWithTag(ChatScreenTestTags.INPUT_FIELD)
        .performTextInput("Retry this message")
    composeTestRule.onNodeWithTag(ChatScreenTestTags.SEND_BUTTON).performClick()

    composeTestRule.onNodeWithTag(ChatScreenTestTags.ERROR).assertIsDisplayed()

    localChatRepo.addMessageFailure = null
    composeTestRule.onNodeWithTag(RetryButtonTestTags.BUTTON).performClick()
    composeTestRule.waitForIdle()

    val updated = runBlocking { localChatRepo.getChat("c1") }
    assertEquals(
        "Retry this message",
        (updated.messages.last().content as MessageContent.Text).text,
    )
  }

  /**
   * Breaks if ChatScreen does not show the chat its ViewModel loaded, with its name and messages,
   * or Back does not call onBack.
   */
  @Test
  fun chatScreenConnectsToViewModelCorrectly() {
    val customChat = sampleChat.copy(name = "Equipe Securite")
    val usersRepo = UsersRepositoryLocal(listOf(userCamille, userVous))
    val localChatRepo = ScriptedChatRepository(customChat)
    val dataRepo =
        DataRepositoryLocal(
            authRepository = mockk(),
            eventsRepository = EventsRepositoryLocal(listOf(event)),
            usersRepository = usersRepo,
            chatRepository = localChatRepo,
        )
    val viewModel = ChatViewModel("e1", "c1", dataRepo, "u2")
    var backClicked = false

    composeTestRule.setContent {
      AppTheme { ChatScreen(viewModel = viewModel, onBack = { backClicked = true }) }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("Equipe Securite").assertIsDisplayed()
    composeTestRule.onNodeWithText("CAMILLE · 13:58").assertIsDisplayed()
    composeTestRule.onNodeWithTag(ChatScreenTestTags.BACK_BUTTON).performClick()
    assertTrue(backClicked)
  }

  /**
   * Breaks if the default onBack of ChatScreen crashes, or sending from the screen does not store
   * the message through the ViewModel.
   */
  @Test
  fun chatScreenWithDefaultOnBackAndSendMessage() {
    val usersRepo = UsersRepositoryLocal(listOf(userCamille, userVous))
    val localChatRepo = ScriptedChatRepository(sampleChat)
    val dataRepo =
        DataRepositoryLocal(
            authRepository = mockk(),
            eventsRepository = EventsRepositoryLocal(listOf(event)),
            usersRepository = usersRepo,
            chatRepository = localChatRepo,
        )
    val viewModel = ChatViewModel("e1", "c1", dataRepo, "u2")

    composeTestRule.setContent { AppTheme { ChatScreen(viewModel = viewModel) } }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag(ChatScreenTestTags.BACK_BUTTON).performClick()

    composeTestRule
        .onNodeWithTag(ChatScreenTestTags.INPUT_FIELD)
        .performTextInput("Hello from ChatScreen")
    composeTestRule.onNodeWithTag(ChatScreenTestTags.SEND_BUTTON).performClick()
    composeTestRule.waitForIdle()

    val updated = runBlocking { localChatRepo.getChat("c1") }
    assertEquals(
        "Hello from ChatScreen",
        (updated.messages.last().content as MessageContent.Text).text,
    )
  }

  /** Breaks if a chat that cannot be loaded does not show the default title. */
  @Test
  fun chatScreenWithNullChatDisplaysDefaultTitle() {
    val usersRepo = UsersRepositoryLocal(listOf(userCamille, userVous))
    val failingRepo =
        object : ChatRepository by ScriptedChatRepository(sampleChat) {
          override suspend fun getChat(chatId: String): Chat {
            throw IOException("offline")
          }
        }
    val dataRepo =
        DataRepositoryLocal(
            authRepository = mockk(),
            eventsRepository = EventsRepositoryLocal(listOf(event)),
            usersRepository = usersRepo,
            chatRepository = failingRepo,
        )
    val viewModel = ChatViewModel("e1", "c1", dataRepo, "u2")

    composeTestRule.setContent { AppTheme { ChatScreen(viewModel = viewModel) } }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("General").assertIsDisplayed()
  }

  /**
   * Breaks if a message whose author is not loaded is hidden, or is not credited to its author id.
   */
  @Test
  fun rendersMessageWithUnknownAuthorIdFallback() {
    val unknownAuthorMessage =
        sampleChat.copy(
            messages =
                listOf(
                    ChatMessage(
                        messageId = "m99",
                        authorId = "u_unknown",
                        sentAt = ZonedDateTime.of(2026, 10, 17, 13, 58, 0, 0, ZoneOffset.UTC),
                        content = MessageContent.Text("Hello from unknown"),
                    )
                )
        )

    composeTestRule.setContent {
      AppTheme {
        ChatContent(
            state =
                ChatUiState(
                    chat = unknownAuthorMessage,
                    authors = emptyMap(),
                    isLoading = false,
                ),
            currentUserId = "u2",
            clockToday = chatDate,
        )
      }
    }

    composeTestRule.onNodeWithText("U_UNKNOWN · 13:58").assertIsDisplayed()
    composeTestRule.onNodeWithText("Hello from unknown").assertIsDisplayed()
  }

  /** Breaks if a non-member can send a message to the chat. */
  @Test
  fun typingMessageWhenCanSendIsFalseKeepsSendButtonDisabled() {
    composeTestRule.setContent {
      AppTheme {
        ChatContent(
            state = ChatUiState(chat = sampleChat, isLoading = false, isMember = false),
            currentUserId = "u99",
        )
      }
    }

    composeTestRule.onNodeWithTag(ChatScreenTestTags.SEND_BUTTON).assertIsNotEnabled()
  }

  /**
   * Breaks if a default callback of ChatContent crashes when its button is tapped or the user
   * types.
   */
  @Test
  fun chatContentDefaultCallbacksExecuteWithoutErrors() {
    composeTestRule.setContent {
      AppTheme {
        ChatContent(
            state =
                ChatUiState(
                    chat = sampleChat,
                    isLoading = false,
                    isMember = true,
                    errorMsg = R.string.chat_load_failed,
                ),
            currentUserId = "u2",
        )
      }
    }

    composeTestRule.onNodeWithTag(ChatScreenTestTags.BACK_BUTTON).performClick()
    composeTestRule.onNodeWithTag(RetryButtonTestTags.BUTTON).performClick()
    composeTestRule.onNodeWithTag(ChatScreenTestTags.INPUT_FIELD).performTextInput("Typing text")
    composeTestRule.onNodeWithTag(ChatScreenTestTags.SEND_BUTTON).performClick()
  }

  /** Breaks if attach image button remains enabled when the user cannot send. */
  @Test
  fun disabledStateRendersDisabledAttachButton() {
    composeTestRule.setContent {
      AppTheme {
        ChatContent(
            state = ChatUiState(chat = sampleChat, isLoading = false, isMember = false),
            currentUserId = "u99",
        )
      }
    }
    composeTestRule.onNodeWithTag(ChatScreenTestTags.ATTACH_IMAGE_BUTTON).assertIsDisplayed()
    composeTestRule.onNodeWithTag(ChatScreenTestTags.ATTACH_IMAGE_BUTTON).assertIsNotEnabled()
    composeTestRule.onNodeWithTag(ChatScreenTestTags.SEND_BUTTON).assertIsNotEnabled()
  }

  /** Breaks if past-date messages do not render their date header. */
  @Test
  fun pastDateHeaderRendersCorrectly() {
    val pastChat =
        sampleChat.copy(
            messages = sampleChat.messages.map { it.copy(sentAt = it.sentAt.minusDays(1)) },
        )
    composeTestRule.setContent {
      AppTheme {
        ChatContent(
            state = ChatUiState(chat = pastChat, isLoading = false),
            currentUserId = "u2",
            clockToday = chatDate,
        )
      }
    }
    composeTestRule
        .onNodeWithTag(ChatScreenTestTags.dateHeader(chatDate.minusDays(1).toString()))
        .assertIsDisplayed()
  }

  /** Breaks if a failed image send loses its draft or a successful retry keeps it. */
  @Test
  fun failedImageDraftCanRetryAndClearsAfterSuccess() {
    val registry = TestActivityResultRegistry()
    val state =
        mutableStateOf(
            ChatUiState(
                chat = sampleChat,
                isLoading = false,
                isMember = true,
                errorMsg = R.string.chat_send_failed,
                retryImageSend = true,
            )
        )
    val imageDrafts = mutableListOf<Pair<Uri, String>>()
    composeTestRule.setContent {
      CompositionLocalProvider(
          LocalActivityResultRegistryOwner provides
              object : ActivityResultRegistryOwner {
                override val activityResultRegistry = registry
              },
      ) {
        AppTheme {
          ChatContent(
              state = state.value,
              currentUserId = "u2",
              onSendImageMessage = { uri, text ->
                imageDrafts += uri to text
                state.value = state.value.copy(isSending = true, errorMsg = null)
              },
          )
        }
      }
    }

    val imageUri = Uri.parse("content://media/retry.png")
    composeTestRule.onNodeWithTag(ChatScreenTestTags.ATTACH_IMAGE_BUTTON).performClick()
    registry.dispatchResult(imageUri)
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag(ChatScreenTestTags.INPUT_FIELD).performTextInput("Keep caption")
    composeTestRule.onNodeWithTag(ChatScreenTestTags.SEND_BUTTON).performClick()
    composeTestRule.waitForIdle()
    composeTestRule
        .onNodeWithTag(ChatScreenTestTags.INPUT_FIELD)
        .assertTextEquals("Keep caption", "12/1000")

    composeTestRule.runOnIdle {
      state.value =
          state.value.copy(
              isSending = false,
              errorMsg = R.string.chat_send_failed,
              retryImageSend = true,
          )
    }
    composeTestRule.onNodeWithTag(RetryButtonTestTags.BUTTON).performClick()
    composeTestRule.waitForIdle()
    assertEquals(listOf(imageUri to "Keep caption", imageUri to "Keep caption"), imageDrafts)

    composeTestRule.runOnIdle { state.value = state.value.copy(isSending = false, errorMsg = null) }
    composeTestRule.waitForIdle()
    composeTestRule.onAllNodesWithContentDescription("Selected image preview").assertCountEquals(0)
    composeTestRule.onNodeWithTag(ChatScreenTestTags.SEND_BUTTON).assertIsNotEnabled()
  }

  /**
   * Breaks if a chosen image does not enable Send, is not sent with its caption, or removing it
   * does not disable Send again.
   */
  @Test
  fun selectedImagePreviewCanBeRemovedOrSent() {
    val registry = TestActivityResultRegistry()
    val state = mutableStateOf(ChatUiState(chat = sampleChat, isLoading = false, isMember = true))
    var sentUri: Uri? = null
    var sentCaption: String? = null
    composeTestRule.setContent {
      CompositionLocalProvider(
          LocalActivityResultRegistryOwner provides
              object : ActivityResultRegistryOwner {
                override val activityResultRegistry = registry
              },
      ) {
        AppTheme {
          ChatContent(
              state = state.value,
              currentUserId = "u2",
              onSendImageMessage = { uri, caption ->
                sentUri = uri
                sentCaption = caption
                state.value = state.value.copy(isSending = true)
              },
          )
        }
      }
    }
    composeTestRule.onNodeWithTag(ChatScreenTestTags.ATTACH_IMAGE_BUTTON).performClick()
    registry.dispatchResult(Uri.parse("content://media/selected.png"))
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag(ChatScreenTestTags.SEND_BUTTON).assertIsEnabled()
    composeTestRule.onNodeWithTag(ChatScreenTestTags.INPUT_FIELD).performTextInput("Photo")
    composeTestRule.onNodeWithTag(ChatScreenTestTags.SEND_BUTTON).performClick()
    composeTestRule.runOnIdle { state.value = state.value.copy(isSending = false) }
    composeTestRule.waitForIdle()
    assertEquals(Uri.parse("content://media/selected.png"), sentUri)
    assertEquals("Photo", sentCaption)

    composeTestRule.onNodeWithTag(ChatScreenTestTags.ATTACH_IMAGE_BUTTON).performClick()
    registry.dispatchResult(Uri.parse("content://media/remove.png"))
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithContentDescription("Close").performClick()
    composeTestRule.onNodeWithTag(ChatScreenTestTags.SEND_BUTTON).assertIsNotEnabled()
  }

  /** Breaks if the preview of the chat screen no longer renders its sample message. */
  @Test
  fun chatScreenPreviewRendersSuccessfully() {
    composeTestRule.setContent { ChatScreenPreview() }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("CAMILLE · 13:58").assertIsDisplayed()
  }

  /**
   * Breaks if picking an image and tapping Send does not upload it to the chat folder and add one
   * message with that image URL and an empty text, or shows an error.
   */
  @Test
  fun chatScreenWiresSendImageMessageToViewModel() {
    val registry = TestActivityResultRegistry()
    val contentResolver = mockk<ContentResolver>()
    every { contentResolver.getType(any()) } returns "image/png"
    every { contentResolver.openInputStream(any()) } answers
        {
          ByteArrayInputStream("test image".toByteArray())
        }
    val context =
        object : ContextWrapper(ApplicationProvider.getApplicationContext<Context>()) {
          override fun getContentResolver(): ContentResolver = contentResolver
        }
    val usersRepo = UsersRepositoryLocal(listOf(userCamille, userVous))
    val localChatRepo = ScriptedChatRepository(sampleChat)
    val imageStorage = mockk<ImageStorage>(relaxed = true)
    coEvery { imageStorage.upload(any(), any()) } returns "https://example.com/img.png"
    val dataRepo =
        DataRepositoryLocal(
            authRepository = mockk(),
            eventsRepository = EventsRepositoryLocal(listOf(event)),
            usersRepository = usersRepo,
            chatRepository = localChatRepo,
            imageStorage = imageStorage,
        )
    val viewModel = ChatViewModel("e1", "c1", dataRepo, "u2", ioDispatcher = Dispatchers.Unconfined)

    composeTestRule.setContent {
      CompositionLocalProvider(
          LocalContext provides context,
          LocalActivityResultRegistryOwner provides
              object : ActivityResultRegistryOwner {
                override val activityResultRegistry = registry
              },
      ) {
        AppTheme { ChatScreen(viewModel = viewModel) }
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag(ChatScreenTestTags.ATTACH_IMAGE_BUTTON).performClick()
    registry.dispatchResult(Uri.parse("content://media/test.png"))
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag(ChatScreenTestTags.SEND_BUTTON).assertIsEnabled()
    composeTestRule.onNodeWithTag(ChatScreenTestTags.SEND_BUTTON).performClick()
    composeTestRule.waitUntil(5_000) {
      localChatRepo.chatState.messages.size == sampleChat.messages.size + 1 ||
          viewModel.uiState.value.errorMsg != null
    }
    assertEquals(null, viewModel.uiState.value.errorMsg)
    val message = localChatRepo.chatState.messages.last().content as MessageContent.Text
    assertEquals("", message.text)
    assertEquals("https://example.com/img.png", message.imageUrl)
    coVerify(exactly = 1) { imageStorage.upload(any(), "chat") }
  }

  private class ScriptedChatRepository(initialChat: Chat) : ChatRepository {
    var chatState = initialChat
    var addMessageFailure: Exception? = null

    override fun getNewUid(): String = "m99"

    override suspend fun getAllChats(): List<Chat> = listOf(chatState)

    override suspend fun getChat(chatId: String): Chat = chatState

    override suspend fun getChatsForEvent(eventId: String): List<Chat> = listOf(chatState)

    override suspend fun addChat(chat: Chat) {
      chatState = chat
    }

    override suspend fun editChat(chatId: String, newValue: Chat) {
      chatState = newValue
    }

    override suspend fun deleteChat(chatId: String) {}

    override suspend fun addMessage(
        chatId: String,
        message: ChatMessage,
    ) {
      addMessageFailure?.let { throw it }
      chatState = chatState.addMessage(message)
    }

    override suspend fun deleteMessage(
        chatId: String,
        messageId: String,
    ) {}

    override suspend fun addMember(
        chatId: String,
        userId: String,
    ) {}

    override suspend fun removeMember(
        chatId: String,
        userId: String,
    ) {}
  }
}
