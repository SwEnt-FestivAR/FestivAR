// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.chat.edit

import androidx.activity.OnBackPressedDispatcher
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.festivar.R
import com.android.festivar.model.authentication.FakeAuthRepository
import com.android.festivar.model.chat.Chat
import com.android.festivar.model.chat.ChatRepository
import com.android.festivar.model.chat.ChatRepositoryLocal
import com.android.festivar.model.datarepository.DataRepositoryLocal
import com.android.festivar.model.event.Event
import com.android.festivar.model.event.EventsRepositoryLocal
import com.android.festivar.model.event.role.Role
import com.android.festivar.model.user.User
import com.android.festivar.ui.chat.ChatFormTestTags
import com.android.festivar.ui.components.RetryButtonTestTags
import com.android.festivar.ui.theme.AppTheme
import java.io.IOException
import java.time.ZonedDateTime
import kotlinx.coroutines.CompletableDeferred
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

  // STUB over the local repository: editChat waits for saveGate, so a save can be kept running,
  // then fails while saveFails.
  private val saveGate = CompletableDeferred<Unit>()
  private var saveFails = false
  private var backCount = 0
  private lateinit var backDispatcher: OnBackPressedDispatcher

  private inner class GatedChatRepository(private val local: ChatRepositoryLocal) :
      ChatRepository by local {
    override suspend fun editChat(chatId: String, newValue: Chat) {
      saveGate.await()
      if (saveFails) throw IOException("offline")
      local.editChat(chatId, newValue)
    }
  }

  /** Shows the screen, renames the chat and taps save; the save then waits for [saveGate]. */
  private fun startASave(): EditChatViewModel {
    val vm =
        EditChatViewModel(
            chatId = chat.chatId,
            currentUserId = owner.uid,
            dataRepository =
                DataRepositoryLocal(
                    authRepository = FakeAuthRepository(),
                    eventsRepository = EventsRepositoryLocal(listOf(event)),
                    chatRepository = GatedChatRepository(ChatRepositoryLocal(listOf(chat))),
                ),
        )
    composeTestRule.setContent {
      backDispatcher =
          checkNotNull(LocalOnBackPressedDispatcherOwner.current).onBackPressedDispatcher
      AppTheme { EditChatScreen(vm, { backCount++ }, {}) }
    }
    composeTestRule.waitUntil(timeoutMillis = 5_000) { vm.uiState.value.chat != null }
    composeTestRule.onNodeWithTag(ChatFormTestTags.NAME_FIELD).performTextReplacement("Stage crew")
    composeTestRule.onNodeWithTag(ChatFormTestTags.SUBMIT).performClick()
    composeTestRule.waitUntil(timeoutMillis = 5_000) { vm.uiState.value.isSaving }
    return vm
  }

  private val formActions =
      listOf(
          ChatFormTestTags.NAME_FIELD,
          ChatFormTestTags.MEMBERS_PICKER,
          ChatFormTestTags.BACK_BUTTON,
      )

  /** Breaks if the name, the member picker, back or save can be used while the chat saves. */
  @Test
  fun whileSaving_theFormIsDisabled() {
    startASave()

    (formActions + ChatFormTestTags.SUBMIT).forEach {
      composeTestRule.onNodeWithTag(it).assertIsNotEnabled()
    }
  }

  /** Breaks if system back leaves the screen while the chat saves. */
  @Test
  fun whileSaving_systemBackDoesNothing() {
    startASave()

    composeTestRule.runOnUiThread { backDispatcher.onBackPressed() }

    composeTestRule.waitForIdle()
    assertEquals(0, backCount)
  }

  /** Breaks if the form or back stay blocked once a save has failed. */
  @Test
  fun afterAFailedSave_theFormAndBackWorkAgain() {
    saveFails = true
    val vm = startASave()

    saveGate.complete(Unit)
    composeTestRule.waitUntil(timeoutMillis = 5_000) {
      vm.uiState.value.errorMsg == R.string.edit_chat_error_save_failed
    }

    composeTestRule.onNodeWithTag(ChatFormTestTags.SAVE_ERROR).assertIsDisplayed()
    formActions.forEach { composeTestRule.onNodeWithTag(it).assertIsEnabled() }
    composeTestRule.runOnUiThread { backDispatcher.onBackPressed() }
    composeTestRule.waitForIdle()
    assertEquals(1, backCount)
  }
}
