// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
package com.android.festivar.ui.chat.edit

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.festivar.R
import com.android.festivar.model.authentication.FakeAuthRepository
import com.android.festivar.model.chat.Chat
import com.android.festivar.model.chat.ChatRepositoryLocal
import com.android.festivar.model.datarepository.DataRepositoryLocal
import com.android.festivar.model.event.Event
import com.android.festivar.model.event.EventsRepositoryLocal
import com.android.festivar.model.event.role.Role
import com.android.festivar.model.user.User
import com.android.festivar.ui.chat.ChatFormTestTags
import com.android.festivar.ui.components.RetryButtonTestTags
import com.android.festivar.ui.theme.AppTheme
import java.time.ZonedDateTime
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class EditChatScreenTest {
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
  private val chat =
      Chat(
          chatId = "chat-1",
          eventId = event.eventId,
          name = "Bar crew",
          members = listOf(owner.uid, member.uid),
      )

  private fun viewModel(
      event: Event = this.event,
      currentUserId: String = owner.uid,
      chats: ChatRepositoryLocal = ChatRepositoryLocal(listOf(chat)),
  ) =
      EditChatViewModel(
          chatId = chat.chatId,
          currentUserId = currentUserId,
          dataRepository =
              DataRepositoryLocal(
                  authRepository = FakeAuthRepository(),
                  eventsRepository = EventsRepositoryLocal(listOf(event)),
                  chatRepository = chats,
              ),
      )

  /** Breaks if the edit screen does not show the loaded chat, members, and edit labels. */
  @Test
  fun showsExistingChatAndEditLabels() {
    val vm = viewModel()
    composeTestRule.setContent { AppTheme { EditChatScreen(vm, {}, {}) } }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithText(event.title).assertIsDisplayed()
    composeTestRule.onNodeWithText("Edit chat").assertIsDisplayed()
    composeTestRule.onNodeWithText("Noah Favre").assertIsDisplayed()
    composeTestRule.onNodeWithTag(ChatFormTestTags.NAME_FIELD).assertIsDisplayed()
    composeTestRule.onNodeWithText("Bar crew").assertIsDisplayed()
    composeTestRule.onNodeWithTag(ChatFormTestTags.SUBMIT).assertIsEnabled()
  }

  /** Breaks if back asks to discard an unchanged edit-chat form. */
  @Test
  fun backFromUnchangedFormLeavesWithoutConfirmation() {
    var backCount = 0
    composeTestRule.setContent { AppTheme { EditChatScreen(viewModel(), { backCount++ }, {}) } }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(ChatFormTestTags.BACK_BUTTON).performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onAllNodesWithTag(ChatFormTestTags.DISCARD_DIALOG).assertCountEquals(0)
    assertEquals(1, backCount)
  }

  /** Breaks if changed edit-chat values cannot be kept or discarded after back. */
  @Test
  fun backFromChangedFormAsksBeforeLeaving() {
    var backCount = 0
    composeTestRule.setContent { AppTheme { EditChatScreen(viewModel(), { backCount++ }, {}) } }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag(ChatFormTestTags.NAME_FIELD).performTextReplacement("Stage crew")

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

    assertEquals(1, backCount)
  }

  /** Breaks if submitting an edit fails to save changes or notify the caller. */
  @Test
  fun editingAndSavingUpdatesChatAndCallsCompletion() {
    val chats = ChatRepositoryLocal(listOf(chat))
    val vm = viewModel(chats = chats)
    var saved = false
    composeTestRule.setContent { AppTheme { EditChatScreen(vm, {}, { saved = true }) } }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(ChatFormTestTags.NAME_FIELD).performTextReplacement("Stage crew")
    composeTestRule.onNodeWithTag(ChatFormTestTags.SUBMIT).performClick()
    composeTestRule.waitUntil(timeoutMillis = 5_000) { vm.uiState.value.isSaved }
    composeTestRule.waitForIdle()

    val updated = runBlocking { chats.getChat(chat.chatId) }
    assertEquals("Stage crew", updated.name)
    assertEquals(chat.chatId, updated.chatId)
    assertEquals(chat.members, updated.members)
    assertTrue(saved)
  }

  /** Breaks if users without chat permission remain on the edit screen. */
  @Test
  fun unauthorizedUserIsReturnedToCaller() {
    val unauthorizedEvent = event.setRole(owner.uid, member.uid, Role.STAFF)
    val vm = viewModel(unauthorizedEvent, currentUserId = member.uid)
    var wentBack = false
    composeTestRule.setContent { AppTheme { EditChatScreen(vm, { wentBack = true }, {}) } }
    composeTestRule.waitForIdle()

    assertTrue(wentBack)
  }

  /** Breaks if a failed edit-chat load hides its error or retry action. */
  @Test
  fun failedLoadShowsRetryAndLoadError() {
    val vm = viewModel(chats = ChatRepositoryLocal(emptyList()))
    composeTestRule.setContent { AppTheme { EditChatScreen(vm, {}, {}) } }
    composeTestRule.waitUntil(timeoutMillis = 5_000) {
      vm.uiState.value.errorMsg == R.string.edit_chat_error_load_failed
    }

    composeTestRule.onNodeWithTag(ChatFormTestTags.SAVE_ERROR).assertIsDisplayed()
    composeTestRule.onNodeWithTag(RetryButtonTestTags.BUTTON).assertIsDisplayed()
  }

  /** Breaks if the edit chat screen preview fails to render. */
  @Test
  fun editChatScreenPreviewRendersWithoutCrashing() {
    composeTestRule.setContent { EditChatScreenPreview() }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithText("Fête de l'Asso 2026").assertIsDisplayed()
    composeTestRule.onNodeWithTag(ChatFormTestTags.NAME_FIELD).assertIsDisplayed()
    composeTestRule.onNodeWithTag(ChatFormTestTags.SUBMIT).assertIsDisplayed()
  }
}
