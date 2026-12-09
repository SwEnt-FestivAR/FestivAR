// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
package com.android.festivar.ui.chat.create

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.festivar.model.authentication.FakeAuthRepository
import com.android.festivar.model.chat.Chat
import com.android.festivar.model.chat.ChatRepository
import com.android.festivar.model.chat.ChatRepositoryLocal
import com.android.festivar.model.datarepository.DataRepositoryLocal
import com.android.festivar.model.event.Event
import com.android.festivar.model.event.EventsRepository
import com.android.festivar.model.event.EventsRepositoryLocal
import com.android.festivar.model.user.User
import com.android.festivar.ui.chat.ChatFormTestTags
import com.android.festivar.ui.components.RetryButtonTestTags
import com.android.festivar.ui.theme.AppTheme
import java.io.IOException
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CreateChatScreenTest {
  @get:Rule val composeTestRule = createComposeRule()

  private val owner = User("owner-1", name = "Marie", surname = "Daron")
  private val member = User("member-1", name = "Noah", surname = "Favre")
  private val event =
      Event(
          eventId = "event-1",
          ownerId = owner.uid,
          title = "Fête de l'Asso 2026",
          members = listOf(owner, member),
          startDate = ZonedDateTime.parse("2026-11-06T16:00:00+01:00"),
          endDate = ZonedDateTime.parse("2026-11-07T04:00:00+01:00"),
      )

  private fun viewModel() =
      CreateChatViewModel(
          eventId = event.eventId,
          currentUserId = owner.uid,
          dataRepository =
              DataRepositoryLocal(
                  authRepository = FakeAuthRepository(),
                  eventsRepository = EventsRepositoryLocal(listOf(event)),
                  chatRepository = ChatRepositoryLocal(),
              ),
      )

  private class ScriptedEventsRepository(private val local: EventsRepositoryLocal) :
      EventsRepository by local {
    var beforeRead: suspend () -> Unit = {}

    override suspend fun getEvent(eventId: String): Event {
      beforeRead()
      return local.getEvent(eventId)
    }
  }

  private class ScriptedChatRepository(private val local: ChatRepositoryLocal) :
      ChatRepository by local {
    var beforeAdd: suspend () -> Unit = {}

    override suspend fun addChat(chat: Chat) {
      beforeAdd()
      local.addChat(chat)
    }
  }

  /** Breaks if the chat form hides event context or enables submit before valid input. */
  @Test
  fun showsEventAndKeepsSubmitDisabledUntilFormIsValid() {
    val vm = viewModel()
    composeTestRule.setContent { AppTheme { CreateChatScreen(vm, {}, {}) } }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithText(event.title).assertIsDisplayed()
    composeTestRule.onNodeWithTag(ChatFormTestTags.NAME_FIELD).assertIsDisplayed()
    composeTestRule.onNodeWithTag(ChatFormTestTags.SUBMIT).assertIsNotEnabled()
  }

  /** Breaks if back asks to discard an untouched create-chat form. */
  @Test
  fun backFromUntouchedFormLeavesWithoutConfirmation() {
    var backCount = 0
    composeTestRule.setContent { AppTheme { CreateChatScreen(viewModel(), { backCount++ }, {}) } }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(ChatFormTestTags.BACK_BUTTON).performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onAllNodesWithTag(ChatFormTestTags.DISCARD_DIALOG).assertCountEquals(0)
    assertEquals(1, backCount)
  }

  /** Breaks if changed create-chat values cannot be kept or discarded after back. */
  @Test
  fun backFromChangedFormAsksBeforeLeaving() {
    var backCount = 0
    composeTestRule.setContent { AppTheme { CreateChatScreen(viewModel(), { backCount++ }, {}) } }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag(ChatFormTestTags.NAME_FIELD).performTextInput("Bar crew")

    composeTestRule.onNodeWithTag(ChatFormTestTags.BACK_BUTTON).performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(ChatFormTestTags.DISCARD_DIALOG).assertIsDisplayed()
    composeTestRule.onNodeWithTag(ChatFormTestTags.KEEP_EDITING_BUTTON).performClick()
    composeTestRule.onAllNodesWithTag(ChatFormTestTags.DISCARD_DIALOG).assertCountEquals(0)
    assertEquals(0, backCount)

    composeTestRule.onNodeWithTag(ChatFormTestTags.BACK_BUTTON).performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag(ChatFormTestTags.DISCARD_BUTTON).performClick()
    composeTestRule.waitForIdle()

    assertTrue(backCount == 1)
  }

  /**
   * Breaks if the creator can be unselected, or a name and a chosen member do not create the chat
   * and call onCreated.
   */
  @Test
  fun selectingMemberAndNameCreatesChat() {
    val vm = viewModel()
    var created = false
    composeTestRule.setContent { AppTheme { CreateChatScreen(vm, {}, { created = true }) } }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(ChatFormTestTags.NAME_FIELD).performTextInput("Bar crew")
    composeTestRule.onNodeWithTag(ChatFormTestTags.MEMBERS_PICKER).performClick()
    composeTestRule
        .onNodeWithTag("${ChatFormTestTags.MEMBER_ROW_PREFIX}${owner.uid}")
        .assertIsNotEnabled()
    composeTestRule
        .onNodeWithTag("${ChatFormTestTags.MEMBER_ROW_PREFIX}${member.uid}")
        .performClick()
    composeTestRule.onNodeWithText("Done").performClick()
    composeTestRule.onNodeWithTag(ChatFormTestTags.SUBMIT).performClick()

    composeTestRule.waitUntil(timeoutMillis = 5_000) { vm.uiState.value.isCreated }
    composeTestRule.waitForIdle()

    assertTrue(created)
  }

  /**
   * Breaks if a failed event load leaves the create screen without a working retry or if retry does
   * not disappear after recovery.
   */
  @Test
  fun loadFailureShowsRetryAndRetryReloadsEvent() {
    val eventsRepository = ScriptedEventsRepository(EventsRepositoryLocal(listOf(event)))
    eventsRepository.beforeRead = { throw IOException("offline") }
    val vm =
        CreateChatViewModel(
            eventId = event.eventId,
            currentUserId = owner.uid,
            dataRepository =
                DataRepositoryLocal(
                    authRepository = FakeAuthRepository(),
                    eventsRepository = eventsRepository,
                    chatRepository = ChatRepositoryLocal(),
                ),
        )

    composeTestRule.setContent { AppTheme { CreateChatScreen(vm, {}, {}) } }
    composeTestRule.waitUntil(timeoutMillis = 5_000) { vm.uiState.value.errorMsg != null }

    composeTestRule.onNodeWithTag(RetryButtonTestTags.BUTTON).assertIsDisplayed()

    eventsRepository.beforeRead = {}
    composeTestRule.onNodeWithTag(RetryButtonTestTags.BUTTON).performClick()
    composeTestRule.waitUntil(timeoutMillis = 5_000) { vm.uiState.value.event != null }

    composeTestRule.onNodeWithTag(RetryButtonTestTags.BUTTON).assertDoesNotExist()
  }

  /**
   * Breaks if a save error is mistaken for a load error and shows a retry button, or if the retry
   * branch leaks into a loaded form.
   */
  @Test
  fun saveFailureKeepsLoadedEventWithoutRetry() {
    val chatRepository = ScriptedChatRepository(ChatRepositoryLocal())
    chatRepository.beforeAdd = { throw IOException("offline") }
    val vm =
        CreateChatViewModel(
            eventId = event.eventId,
            currentUserId = owner.uid,
            dataRepository =
                DataRepositoryLocal(
                    authRepository = FakeAuthRepository(),
                    eventsRepository = EventsRepositoryLocal(listOf(event)),
                    chatRepository = chatRepository,
                ),
        )

    composeTestRule.setContent { AppTheme { CreateChatScreen(vm, {}, {}) } }
    composeTestRule.waitUntil(timeoutMillis = 5_000) { vm.uiState.value.event != null }

    composeTestRule.onNodeWithTag(ChatFormTestTags.NAME_FIELD).performTextInput("Bar crew")
    composeTestRule.onNodeWithTag(ChatFormTestTags.MEMBERS_PICKER).performClick()
    composeTestRule
        .onNodeWithTag("${ChatFormTestTags.MEMBER_ROW_PREFIX}${member.uid}")
        .performClick()
    composeTestRule.onNodeWithText("Done").performClick()
    composeTestRule.onNodeWithTag(ChatFormTestTags.SUBMIT).performClick()
    composeTestRule.waitUntil(timeoutMillis = 5_000) { vm.uiState.value.errorMsg != null }

    composeTestRule.onNodeWithTag(RetryButtonTestTags.BUTTON).assertDoesNotExist()
  }

  /**
   * Breaks if the create chat preview no longer shows its event, its name field and an enabled
   * submit button.
   */
  @Test
  fun createChatScreenPreview_rendersWithoutCrashingAndShowsContent() {
    composeTestRule.setContent { CreateChatScreenPreview() }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithText("Fête de l'Asso 2026").assertIsDisplayed()
    composeTestRule.onNodeWithTag(ChatFormTestTags.NAME_FIELD).assertIsDisplayed()
    composeTestRule.onNodeWithTag(ChatFormTestTags.SUBMIT).assertIsDisplayed().assertIsEnabled()
  }
}
