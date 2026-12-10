// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
package com.android.festivar.ui.chat.edit

import android.os.Looper
import androidx.lifecycle.viewModelScope
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.festivar.R
import com.android.festivar.model.authentication.FakeAuthRepository
import com.android.festivar.model.chat.Chat
import com.android.festivar.model.chat.ChatMessage
import com.android.festivar.model.chat.ChatRepository
import com.android.festivar.model.chat.ChatRepositoryLocal
import com.android.festivar.model.chat.MessageContent
import com.android.festivar.model.datarepository.DataRepositoryLocal
import com.android.festivar.model.event.Event
import com.android.festivar.model.event.EventsRepository
import com.android.festivar.model.event.EventsRepositoryLocal
import com.android.festivar.model.event.role.Role
import com.android.festivar.model.user.User
import com.android.festivar.ui.chat.ChatFormState
import com.android.festivar.ui.components.forms.FieldError
import java.io.IOException
import java.time.ZonedDateTime
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf

@RunWith(AndroidJUnit4::class)
class EditChatViewModelTest {
  private val owner = User("owner-1", name = "Marie", surname = "Daron")
  private val member = User("member-1", name = "Noah", surname = "Favre")
  private val otherMember = User("member-2", name = "Camille", surname = "Roy")
  private val event =
      Event(
          eventId = "event-1",
          ownerId = owner.uid,
          title = "Festival",
          members = listOf(owner, member, otherMember),
          startDate = ZonedDateTime.parse("2026-11-06T16:00:00+01:00"),
          endDate = ZonedDateTime.parse("2026-11-07T04:00:00+01:00"),
      )
  private val originalChat =
      Chat(
          chatId = "chat-1",
          eventId = event.eventId,
          name = "Bar crew",
          messages =
              listOf(
                  ChatMessage(
                      "message-1",
                      owner.uid,
                      ZonedDateTime.parse("2026-11-06T16:30:00+01:00"),
                      MessageContent.Text("Ready for doors?"),
                  )
              ),
          members = listOf(owner.uid, member.uid),
      )
  private val eventsRepository = ScriptedEventsRepository(EventsRepositoryLocal(listOf(event)))
  private val chatRepository = ScriptedChatRepository(ChatRepositoryLocal(listOf(originalChat)))
  private val dataRepository =
      DataRepositoryLocal(
          authRepository = FakeAuthRepository(),
          eventsRepository = eventsRepository,
          chatRepository = chatRepository,
      )

  private fun viewModel(
      chatId: String = originalChat.chatId,
      currentUserId: String = owner.uid,
  ) = EditChatViewModel(chatId, currentUserId, dataRepository)

  private fun readyViewModel(name: String = "Bar crew"): EditChatViewModel =
      viewModel().apply {
        load()
        idle()
        updateName(name)
      }

  private fun idle() = shadowOf(Looper.getMainLooper()).idle()

  private class ScriptedEventsRepository(private val local: EventsRepositoryLocal) :
      EventsRepository by local {
    var beforeRead: suspend () -> Unit = {}
    var eventOverride: Event? = null
    var readCount = 0

    override suspend fun getEvent(eventId: String): Event {
      readCount++
      beforeRead()
      return eventOverride ?: local.getEvent(eventId)
    }
  }

  private class ScriptedChatRepository(private val local: ChatRepositoryLocal) :
      ChatRepository by local {
    var beforeRead: suspend () -> Unit = {}
    var beforeEdit: suspend () -> Unit = {}
    var readCount = 0
    var editCount = 0

    override suspend fun getChat(chatId: String): Chat {
      readCount++
      beforeRead()
      return local.getChat(chatId)
    }

    override suspend fun editChat(chatId: String, newValue: Chat) {
      editCount++
      beforeEdit()
      local.editChat(chatId, newValue)
    }
  }

  /** Breaks if blank identifiers are accepted by the edit chat ViewModel. */
  @Test
  fun blankIdsFailFast() {
    assertThrows(IllegalArgumentException::class.java) {
      EditChatViewModel(" ", owner.uid, dataRepository)
    }
    assertThrows(IllegalArgumentException::class.java) {
      EditChatViewModel(originalChat.chatId, " ", dataRepository)
    }
  }

  /** Breaks if loading does not populate existing chat values and event members. */
  @Test
  fun loadPopulatesTheExistingChatAndSelectedMembers() {
    val vm = viewModel()

    vm.load()
    idle()

    val state = vm.uiState.value
    assertEquals(originalChat, state.chat)
    assertEquals(event, state.event)
    assertEquals(ChatFormState(name = originalChat.name), state.form)
    assertEquals(listOf(owner, member, otherMember), state.members)
    assertEquals(listOf(member.uid), state.selectedMemberIds)
    assertEquals(owner.uid, state.currentUserId)
    assertEquals(2, state.selectedMemberCount)
    assertTrue(state.isAuthorized == true)
    assertTrue(state.canSave)
    assertFalse(state.isLoading)
    assertNull(state.errorMsg)
  }

  /**
   * Breaks if edit-chat discard confirmation ignores changes or treats restored values as dirty.
   */
  @Test
  fun discardConfirmationTracksChangesFromOriginalChat() {
    val vm = viewModel()
    vm.load()
    idle()

    assertFalse(vm.uiState.value.needsDiscardConfirmation)
    vm.updateName("Stage crew")
    assertTrue(vm.uiState.value.needsDiscardConfirmation)
    vm.updateName(originalChat.name)
    assertFalse(vm.uiState.value.needsDiscardConfirmation)

    vm.toggleMember(member.uid)
    assertTrue(vm.uiState.value.needsDiscardConfirmation)
    vm.toggleMember(member.uid)
    assertFalse(vm.uiState.value.needsDiscardConfirmation)
  }

  /**
   * Breaks if discard confirmation misses a null or saved chat, misfilters event members, or
   * ignores only one kind of edit.
   */
  @Test
  fun discardConfirmationCoversEveryChangeBranch() {
    val withoutChat =
        EditChatUiState(
            members = listOf(owner, member),
            currentUserId = owner.uid,
        )
    assertFalse(withoutChat.needsDiscardConfirmation)

    val chatWithNonEventMember =
        originalChat.copy(members = listOf(owner.uid, member.uid, "former-member"))
    val loaded =
        EditChatUiState(
            chat = chatWithNonEventMember,
            event = event,
            form = ChatFormState(name = originalChat.name),
            members = listOf(owner, member),
            selectedMemberIds = listOf(member.uid),
            currentUserId = owner.uid,
        )
    assertFalse(loaded.needsDiscardConfirmation)

    assertTrue(loaded.copy(form = ChatFormState(name = "Stage crew")).needsDiscardConfirmation)
    assertTrue(
        loaded
            .copy(selectedMemberIds = listOf(member.uid, otherMember.uid))
            .needsDiscardConfirmation
    )
    assertFalse(
        loaded
            .copy(isSaved = true, form = ChatFormState(name = "Stage crew"))
            .needsDiscardConfirmation
    )
  }

  /** Breaks if repeated loads replace a populated chat or read it more than once. */
  @Test
  fun loadRunsOnlyOnceAfterSuccess() {
    val vm = viewModel()

    vm.load()
    vm.load()
    idle()

    assertEquals(1, chatRepository.readCount)
    assertEquals(1, eventsRepository.readCount)
  }

  /** Breaks if a member without CAN_CREATE_CHAT can load the edit form. */
  @Test
  fun loadDeniesMembersWithoutChatEditPermission() {
    eventsRepository.eventOverride = event.setRole(owner.uid, member.uid, Role.STAFF)
    val vm = viewModel(currentUserId = member.uid)

    vm.load()
    idle()

    assertFalse(vm.uiState.value.isLoading)
    assertFalse(vm.uiState.value.canSave)
    assertEquals(false, vm.uiState.value.isAuthorized)
    assertNull(vm.uiState.value.chat)
    assertNull(vm.uiState.value.event)
    assertNull(vm.uiState.value.errorMsg)
  }

  /** Breaks if a user outside the event can load the edit form. */
  @Test
  fun loadDeniesAUserOutsideTheEvent() {
    val vm = viewModel(currentUserId = "not-a-member")

    vm.load()
    idle()

    assertEquals(false, vm.uiState.value.isAuthorized)
    assertNull(vm.uiState.value.chat)
    assertNull(vm.uiState.value.errorMsg)
  }

  /** Breaks if a failed chat load prevents retrying or leaves the screen loading. */
  @Test
  fun aFailedChatLoadCanBeRetried() {
    chatRepository.beforeRead = { throw IOException("offline") }
    val vm = viewModel()

    vm.load()
    idle()

    assertEquals(R.string.edit_chat_error_load_failed, vm.uiState.value.errorMsg)
    assertFalse(vm.uiState.value.isLoading)

    chatRepository.beforeRead = {}
    vm.load()
    idle()

    assertEquals(originalChat, vm.uiState.value.chat)
    assertNull(vm.uiState.value.errorMsg)
  }

  /** Breaks if an event load failure is reported as a successful chat load. */
  @Test
  fun aFailedEventLoadShowsLoadError() {
    eventsRepository.beforeRead = { throw IOException("offline") }
    val vm = viewModel()

    vm.load()
    idle()

    assertEquals(R.string.edit_chat_error_load_failed, vm.uiState.value.errorMsg)
    assertNull(vm.uiState.value.chat)
    assertFalse(vm.uiState.value.isLoading)
  }

  /** Breaks if a cancelled load becomes a user-visible load failure. */
  @Test
  fun aCancelledLoadShowsNoError() {
    val never = CompletableDeferred<Unit>()
    chatRepository.beforeRead = { never.await() }
    val vm = viewModel().apply { load() }

    vm.viewModelScope.cancel()
    idle()

    assertNull(vm.uiState.value.errorMsg)
    assertFalse(vm.uiState.value.isLoading)
  }

  /** Breaks if an active load is started a second time. */
  @Test
  fun loadIgnoresASecondRequestWhileTheFirstIsActive() {
    val gate = CompletableDeferred<Unit>()
    chatRepository.beforeRead = { gate.await() }
    val vm = viewModel()

    vm.load()
    idle()
    vm.load()

    assertEquals(1, chatRepository.readCount)
    gate.complete(Unit)
    idle()
    assertEquals(originalChat, vm.uiState.value.chat)
  }

  /** Breaks if the current user or a non-event user can be toggled as a member. */
  @Test
  fun onlyOtherEventMembersCanBeToggled() {
    val vm = viewModel().apply { load() }
    idle()

    vm.toggleMember(owner.uid)
    vm.toggleMember("outside-event")
    assertEquals(listOf(member.uid), vm.uiState.value.selectedMemberIds)

    vm.toggleMember(member.uid)
    assertTrue(vm.uiState.value.selectedMemberIds.isEmpty())
    vm.toggleMember(otherMember.uid)
    assertEquals(listOf(otherMember.uid), vm.uiState.value.selectedMemberIds)
  }

  /** Breaks if invalid names or an empty selection can be saved. */
  @Test
  fun formValidationControlsSaveAvailability() {
    val vm = viewModel().apply { load() }
    idle()

    vm.updateName("  ")
    assertEquals(FieldError.EMPTY_CHAT_NAME, vm.uiState.value.form.nameError)
    assertFalse(vm.uiState.value.canSave)

    vm.updateName("x".repeat(81))
    assertEquals(FieldError.TOO_LONG_CHAT_NAME, vm.uiState.value.form.nameError)
    assertFalse(vm.uiState.value.canSave)

    vm.updateName("  Stage crew  ")
    vm.toggleMember(otherMember.uid)
    assertEquals("Stage crew", vm.uiState.value.form.trimmedName)
    assertNull(vm.uiState.value.form.nameError)
    assertTrue(vm.uiState.value.canSave)
  }

  /** Breaks if saveChat loses chat identity, event, or existing messages. */
  @Test
  fun saveUpdatesTheTrimmedNameAndMembersWithoutReplacingChatData() {
    val vm = readyViewModel("  Stage crew  ")
    vm.toggleMember(member.uid)
    vm.toggleMember(otherMember.uid)

    vm.saveChat()
    idle()

    val saved = runBlocking { chatRepository.getChat(originalChat.chatId) }
    assertEquals(originalChat.chatId, saved.chatId)
    assertEquals(originalChat.eventId, saved.eventId)
    assertEquals("Stage crew", saved.name)
    assertEquals(listOf(owner.uid, otherMember.uid), saved.members)
    assertEquals(originalChat.messages, saved.messages)
    assertTrue(vm.uiState.value.isSaved)
    assertFalse(vm.uiState.value.isSaving)
    assertFalse(vm.uiState.value.isEditable)
    assertNull(vm.uiState.value.errorMsg)
  }

  /** Breaks if a second save writes while the first update is pending. */
  @Test
  fun aSecondSaveWhileSavingIsIgnored() {
    val gate = CompletableDeferred<Unit>()
    chatRepository.beforeEdit = { gate.await() }
    val vm = readyViewModel()

    vm.saveChat()
    idle()
    vm.saveChat()

    assertTrue(vm.uiState.value.isSaving)
    assertEquals(1, chatRepository.editCount)
    gate.complete(Unit)
    idle()

    assertTrue(vm.uiState.value.isSaved)
    assertEquals(1, chatRepository.editCount)
  }

  /** Breaks if a revoked edit permission is ignored when the chat is saved. */
  @Test
  fun saveRechecksPermissionBeforeEditing() {
    val managerEvent = event.setRole(owner.uid, member.uid, Role.STAFF_MANAGER)
    eventsRepository.eventOverride = managerEvent
    val vm = viewModel(currentUserId = member.uid)
    vm.load()
    idle()
    vm.updateName("Updated")
    assertTrue(vm.uiState.value.canSave)

    eventsRepository.eventOverride = managerEvent.setRole(owner.uid, member.uid, Role.STAFF)
    vm.saveChat()
    idle()

    assertEquals(false, vm.uiState.value.isAuthorized)
    assertFalse(vm.uiState.value.isSaving)
    assertEquals(0, chatRepository.editCount)
  }

  /** Breaks if an edit failure looks successful or leaves the form locked. */
  @Test
  fun aFailedSaveShowsAnErrorAndLeavesTheFormEditable() {
    chatRepository.beforeEdit = { throw IOException("offline") }
    val vm = readyViewModel()

    vm.saveChat()
    idle()

    assertEquals(R.string.edit_chat_error_save_failed, vm.uiState.value.errorMsg)
    assertFalse(vm.uiState.value.isSaving)
    assertFalse(vm.uiState.value.isSaved)
    assertTrue(vm.uiState.value.isEditable)
  }

  /** Breaks if a cancelled save becomes a user-visible save failure. */
  @Test
  fun aCancelledSaveShowsNoError() {
    val never = CompletableDeferred<Unit>()
    chatRepository.beforeEdit = { never.await() }
    val vm = readyViewModel().apply { saveChat() }
    idle()

    vm.viewModelScope.cancel()
    idle()

    assertNull(vm.uiState.value.errorMsg)
    assertFalse(vm.uiState.value.isSaving)
  }

  /** Breaks if form or member edits are accepted before loading or after saving. */
  @Test
  fun editsAreIgnoredBeforeLoadAndAfterSave() {
    val vm = viewModel()
    vm.updateName("Too early")
    vm.toggleMember(member.uid)
    assertEquals("Too early", vm.uiState.value.form.name)
    assertTrue(vm.uiState.value.selectedMemberIds.isEmpty())

    vm.load()
    idle()
    vm.saveChat()
    idle()
    vm.updateName("Too late")
    vm.toggleMember(otherMember.uid)
    assertEquals("Bar crew", vm.uiState.value.form.name)
    assertEquals(listOf(member.uid), vm.uiState.value.selectedMemberIds)
  }

  /** Breaks if canSave accepts an incomplete or busy edit state. */
  @Test
  fun canSaveRejectsEveryInvalidState() {
    val valid =
        EditChatUiState(
            chat = originalChat,
            event = event,
            form = ChatFormState(name = "Chat"),
            members = listOf(owner, member),
            selectedMemberIds = listOf(member.uid),
            currentUserId = owner.uid,
            isAuthorized = true,
        )

    assertTrue(valid.canSave)
    assertFalse(valid.copy(chat = null).canSave)
    assertFalse(valid.copy(event = null).canSave)
    assertFalse(valid.copy(isAuthorized = false).canSave)
    assertFalse(valid.copy(isAuthorized = null).canSave)
    assertFalse(valid.copy(form = ChatFormState()).canSave)
    assertFalse(valid.copy(currentUserId = "unknown").canSave)
    assertFalse(valid.copy(selectedMemberIds = emptyList()).canSave)
    assertFalse(valid.copy(selectedMemberIds = listOf(owner.uid)).canSave)
    assertFalse(valid.copy(selectedMemberIds = listOf("unknown")).canSave)
    assertFalse(valid.copy(isLoading = true).canSave)
    assertFalse(valid.copy(isSaving = true).canSave)
    assertFalse(valid.copy(isSaved = true).canSave)
    assertEquals(2, valid.selectedMemberCount)
    assertEquals(1, valid.copy(currentUserId = "").selectedMemberCount)
    assertTrue(valid.isEditable)
    assertFalse(valid.copy(isSaving = true).isEditable)
    assertFalse(valid.copy(isSaved = true).isEditable)
  }

  /** Breaks if a missing chat repository leaves loading or save state stuck. */
  @Test
  fun missingChatRepositoryReportsLoadFailure() {
    val noChatRepository =
        DataRepositoryLocal(
            authRepository = FakeAuthRepository(),
            eventsRepository = eventsRepository,
            chatRepository = null,
        )
    val vm = EditChatViewModel(originalChat.chatId, owner.uid, noChatRepository)

    vm.load()
    idle()

    assertEquals(R.string.edit_chat_error_load_failed, vm.uiState.value.errorMsg)
    assertFalse(vm.uiState.value.isLoading)
  }
}
