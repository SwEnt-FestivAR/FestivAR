// Co-authored-by: Gemini
package com.android.festivar.ui.chat

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.festivar.R
import com.android.festivar.model.chat.Chat
import com.android.festivar.model.chat.ChatMessage
import com.android.festivar.model.chat.ChatRepository
import com.android.festivar.model.chat.MessageContent
import com.android.festivar.model.datarepository.DataRepositoryLocal
import com.android.festivar.model.user.User
import com.android.festivar.model.user.UsersRepositoryLocal
import com.android.festivar.ui.theme.AppTheme
import io.mockk.mockk
import java.io.IOException
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.ZonedDateTime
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
   * Breaks if state with null chat and not loading fails to render without loading indicator or
   * messages.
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

  /** Breaks if state with existing chat and loading true fails to render chat messages. */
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

  /** Breaks if messages, date header, author labels, or message text are not rendered correctly. */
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

  /** Breaks if an error message and retry button are not shown when state has an error. */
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
    composeTestRule.onNodeWithTag(ChatScreenTestTags.RETRY).performClick()
    assertTrue(retryClicked)
  }

  /** Breaks if a send failure displays an error and tapping retry retries the failed send. */
  @Test
  fun displaysSendErrorAndRetriesFailedSend() {
    val usersRepo = UsersRepositoryLocal(listOf(userCamille, userVous))
    val localChatRepo = ScriptedChatRepository(sampleChat)
    localChatRepo.addMessageFailure = IOException("offline")
    val dataRepo =
        DataRepositoryLocal(
            authRepository = mockk(),
            usersRepository = usersRepo,
            chatRepository = localChatRepo,
        )
    val viewModel = ChatViewModel("c1", dataRepo, "u2")

    composeTestRule.setContent { AppTheme { ChatScreen(viewModel = viewModel) } }

    composeTestRule.waitForIdle()
    composeTestRule
        .onNodeWithTag(ChatScreenTestTags.INPUT_FIELD)
        .performTextInput("Retry this message")
    composeTestRule.onNodeWithTag(ChatScreenTestTags.SEND_BUTTON).performClick()

    composeTestRule.onNodeWithTag(ChatScreenTestTags.ERROR).assertIsDisplayed()

    localChatRepo.addMessageFailure = null
    composeTestRule.onNodeWithTag(ChatScreenTestTags.RETRY).performClick()
    composeTestRule.waitForIdle()

    val updated = runBlocking { localChatRepo.getChat("c1") }
    assertEquals(
        "Retry this message",
        (updated.messages.last().content as MessageContent.Text).text,
    )
  }

  /** Breaks if connecting ChatScreen to ViewModel fails to render and load data. */
  @Test
  fun chatScreenConnectsToViewModelCorrectly() {
    val customChat = sampleChat.copy(name = "Equipe Securite")
    val usersRepo = UsersRepositoryLocal(listOf(userCamille, userVous))
    val localChatRepo = ScriptedChatRepository(customChat)
    val dataRepo =
        DataRepositoryLocal(
            authRepository = mockk(),
            usersRepository = usersRepo,
            chatRepository = localChatRepo,
        )
    val viewModel = ChatViewModel("c1", dataRepo, "u2")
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

  /** Breaks if ChatScreen default onBack or onSendMessage lambda fails to wire to ViewModel. */
  @Test
  fun chatScreenWithDefaultOnBackAndSendMessage() {
    val usersRepo = UsersRepositoryLocal(listOf(userCamille, userVous))
    val localChatRepo = ScriptedChatRepository(sampleChat)
    val dataRepo =
        DataRepositoryLocal(
            authRepository = mockk(),
            usersRepository = usersRepo,
            chatRepository = localChatRepo,
        )
    val viewModel = ChatViewModel("c1", dataRepo, "u2")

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

  /** Breaks if ChatScreen displays the default title when chat is null. */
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
            usersRepository = usersRepo,
            chatRepository = failingRepo,
        )
    val viewModel = ChatViewModel("c1", dataRepo, "u2")

    composeTestRule.setContent { AppTheme { ChatScreen(viewModel = viewModel) } }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("General").assertIsDisplayed()
  }

  /** Breaks if a message from an author missing from the authors map fails to display authorId. */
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

  /** Breaks if typing text into input bar when canSend is false enables the send button. */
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

    composeTestRule
        .onNodeWithTag(ChatScreenTestTags.INPUT_FIELD)
        .performTextInput("Cannot send this")

    composeTestRule.onNodeWithTag(ChatScreenTestTags.SEND_BUTTON).assertIsNotEnabled()
  }

  /** Breaks if ChatContent default callback parameter lambdas throw when executed. */
  @Test
  fun chatContentDefaultCallbacksExecuteWithoutErrors() {
    composeTestRule.setContent {
      AppTheme {
        ChatContent(
            state =
                ChatUiState(
                    chat = sampleChat,
                    isLoading = false,
                    errorMsg = R.string.chat_load_failed,
                ),
            currentUserId = "u2",
        )
      }
    }

    composeTestRule.onNodeWithTag(ChatScreenTestTags.BACK_BUTTON).performClick()
    composeTestRule.onNodeWithTag(ChatScreenTestTags.RETRY).performClick()
    composeTestRule.onNodeWithTag(ChatScreenTestTags.INPUT_FIELD).performTextInput("Typing text")
    composeTestRule.onNodeWithTag(ChatScreenTestTags.SEND_BUTTON).performClick()
  }

  /** Breaks if past dates are not rendered with date headers. */
  @Test
  fun pastDateHeaderRenders() {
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

  /** Breaks if the preview composable fails to render without throwing exceptions. */
  @Test
  fun chatScreenPreviewRendersSuccessfully() {
    composeTestRule.setContent { ChatScreenPreview() }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("CAMILLE · 13:58").assertIsDisplayed()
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
