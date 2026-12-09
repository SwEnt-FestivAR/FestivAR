// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Fable 5.2 <noreply@anthropic.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.announcement.edit

import android.os.Looper
import androidx.lifecycle.viewModelScope
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.festivar.R
import com.android.festivar.model.authentication.FakeAuthRepository
import com.android.festivar.model.datarepository.DataRepositoryLocal
import com.android.festivar.model.event.Event
import com.android.festivar.model.event.EventsRepository
import com.android.festivar.model.event.EventsRepositoryLocal
import com.android.festivar.model.event.announcement.Announcement
import com.android.festivar.model.event.announcement.AnnouncementPriority
import com.android.festivar.model.event.role.Role
import com.android.festivar.model.user.User
import com.android.festivar.ui.announcement.AnnouncementFormState
import com.android.festivar.ui.components.forms.FieldError
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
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

// The field rules (errors, trimming, matches) are tested in AnnouncementFormTest; these tests only
// cover what the ViewModel adds. Each one breaks on a change of the ViewModel no other test
// catches.
@RunWith(AndroidJUnit4::class)
class EditAnnouncementViewModelTest {
  private val zone = ZoneId.of("Europe/Zurich")
  private val clock = Clock.fixed(Instant.parse("2026-10-30T18:00:00Z"), zone)
  // Not the default priority of the form, so a priority left out of the form is seen.
  private val seeded =
      Announcement(
          announcementId = "ann-1",
          title = "Gates open",
          authorId = "author-1",
          content = "The north gate opens at 16:00.",
          priority = AnnouncementPriority.WARNING,
          updatedAt = ZonedDateTime.of(2026, 10, 30, 10, 0, 0, 0, zone),
          links = listOf("https://a.example"),
          pinned = false,
      )
  // One member per case of the edit rule: the owner and a staff manager may edit any announcement,
  // a team lead only their own (author-1 wrote it, lead-2 did not), and a staff member none.
  private val event =
      Event(
          eventId = "event-1",
          ownerId = "owner-1",
          title = "Balelec",
          members =
              listOf("owner-1", "manager-1", "author-1", "lead-2", "staff-1").map { User(it) },
          roles =
              mapOf(
                  "owner-1" to Role.OWNER,
                  "manager-1" to Role.STAFF_MANAGER,
                  "author-1" to Role.TEAM_LEAD,
                  "lead-2" to Role.TEAM_LEAD,
                  "staff-1" to Role.STAFF,
              ),
          startDate = ZonedDateTime.of(2026, 11, 6, 16, 0, 0, 0, zone),
          endDate = ZonedDateTime.of(2026, 11, 7, 4, 0, 0, 0, zone),
          announcements = listOf(seeded),
      )

  // FAKE: a real repository that keeps the event in memory. The tests read the stored
  // announcement back from it; nothing checks that a configured mock was called.
  private val repo = ScriptedRepository(EventsRepositoryLocal(listOf(event)))
  private val dataRepository = DataRepositoryLocal(FakeAuthRepository(), eventsRepository = repo)
  private val never = CompletableDeferred<Unit>()

  private fun viewModel(
      userId: String = "owner-1",
      clock: Clock = this.clock,
      saveTimeoutMs: Long = 1_000L,
  ) = EditAnnouncementViewModel("event-1", "ann-1", userId, dataRepository, clock, saveTimeoutMs)

  private fun editedViewModel(
      userId: String = "owner-1",
      clock: Clock = this.clock,
  ) =
      viewModel(userId, clock).apply {
        load()
        updateTitle("Doors open")
      }

  private fun stored(): Announcement = runBlocking {
    repo.local.getEvent("event-1").announcements.single()
  }

  private fun idle(seconds: Long = 0) =
      shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(seconds))

  private fun assertSaveError(vm: EditAnnouncementViewModel) {
    val state = vm.uiState.value
    assertEquals(R.string.edit_announcement_error_save_failed, state.errorMsg)
    assertFalse(state.isSaving)
    assertFalse(state.isSaved)
  }

  // Delegates to the in-memory repository. It counts reads and edits, and runs a hook before every
  // read, and before and after the real edit, so a test can hang or fail a call on either side of
  // the write.
  private class ScriptedRepository(val local: EventsRepositoryLocal) : EventsRepository by local {
    var edits = 0
    var reads = 0
    var beforeRead: suspend () -> Unit = {}
    var beforeEdit: suspend () -> Unit = {}
    var afterEdit: suspend () -> Unit = {}

    override suspend fun getEvent(eventId: String): Event {
      reads++
      beforeRead()
      return local.getEvent(eventId)
    }

    override suspend fun editAnnouncement(eventId: String, announcement: Announcement) {
      edits++
      beforeEdit()
      local.editAnnouncement(eventId, announcement)
      afterEdit()
    }
  }

  /** Breaks if a blank event id or announcement id is accepted when the ViewModel is built. */
  @Test
  fun blankIdsFailFast() {
    assertThrows(IllegalArgumentException::class.java) {
      EditAnnouncementViewModel(" ", "ann-1", "owner-1", dataRepository)
    }
    assertThrows(IllegalArgumentException::class.java) {
      EditAnnouncementViewModel("event-1", " ", "owner-1", dataRepository)
    }
  }

  /**
   * Breaks if a setter edits a form that is not loaded, if save() writes it, if hasChanges reads
   * the announcement before it is loaded, or if canEdit starts false, which makes the screen leave
   * before the load.
   */
  @Test
  fun beforeLoadNothingIsEditableOrSavable() {
    val vm = viewModel()
    assertTrue(vm.uiState.value.canEdit)

    vm.updateTitle("Typed too early")
    vm.save()

    assertEquals(AnnouncementFormState(), vm.uiState.value.form)
    assertFalse(vm.uiState.value.needsDiscardConfirmation)
    assertEquals(0, repo.edits)
  }

  /**
   * Breaks if a stored field is not mapped into the form, if the load stays loading, or if an
   * untouched form counts as a change.
   */
  @Test
  fun loadPrefillsTheFormWithoutErrorsOrChanges() {
    val vm = viewModel().apply { load() }

    val state = vm.uiState.value
    assertEquals(seeded, state.announcement)
    assertEquals(
        AnnouncementFormState(seeded.title, seeded.content, seeded.priority),
        state.form,
    )
    assertFalse(state.isLoading)
    assertFalse(state.needsDiscardConfirmation)
    assertFalse(state.canSave)
  }

  /**
   * Breaks if a failed load shows no load error or stays loading, if the error blocks a retry, or
   * if a missing event or member document (NoSuchElementException) is treated as a deletion.
   */
  @Test
  fun aFailedLoadShowsTheLoadErrorAndALaterLoadRecovers() {
    repo.beforeRead = { throw NoSuchElementException("event-1") }
    val vm = viewModel()

    vm.load()

    assertEquals(R.string.edit_announcement_error_load_failed, vm.uiState.value.errorMsg)
    assertFalse(vm.uiState.value.isLoading)

    repo.beforeRead = {}
    vm.load()

    assertEquals(seeded, vm.uiState.value.announcement)
    assertNull(vm.uiState.value.errorMsg)
  }

  /**
   * Breaks if an announcement deleted before the load is shown as a load error to retry, or if the
   * gone state reads the event again.
   */
  @Test
  fun anAnnouncementMissingAtLoadIsReportedGoneAndNeverLoadedAgain() {
    runBlocking { repo.local.deleteAnnouncement("event-1", "ann-1") }
    val vm = viewModel()

    vm.load()

    val state = vm.uiState.value
    assertTrue(state.isGone)
    assertNull(state.errorMsg)
    assertFalse(state.isLoading)

    val reads = repo.reads
    vm.load()

    assertEquals(reads, repo.reads)
  }

  /**
   * Breaks if the load guard ignores a running load or a loaded announcement, so a second call
   * reads again or wipes the unsaved edit, or if isLoading is not set while the load runs.
   */
  @Test
  fun loadIsNotRepeatedWhileRunningOrOnceLoadedAndKeepsEdits() {
    val gate = CompletableDeferred<Unit>()
    repo.beforeRead = { gate.await() }
    val vm = viewModel()

    vm.load()
    vm.load()

    assertTrue(vm.uiState.value.isLoading)
    assertEquals(1, repo.reads)

    gate.complete(Unit)
    idle()
    vm.updateTitle("Doors open")
    vm.load()

    assertEquals(1, repo.reads)
    assertEquals("Doors open", vm.uiState.value.form.title)
  }

  /** Breaks if a cancelled load falls into the generic catch and shows a load error. */
  @Test
  fun aCancelledLoadShowsNoError() {
    repo.beforeRead = { never.await() }
    val vm = viewModel().apply { load() }

    vm.viewModelScope.cancel()
    idle()

    assertNull(vm.uiState.value.errorMsg)
  }

  /**
   * Breaks if a stored blank content is not flagged from the start, or if canSave ignores an
   * invalid form.
   */
  @Test
  fun blankStoredContentShowsTheErrorFromTheStartAndNeedsContentToSave() {
    runBlocking { repo.local.editAnnouncement("event-1", seeded.copy(content = "")) }
    val vm = viewModel().apply { load() }

    assertEquals(FieldError.EMPTY_ANNOUNCEMENT_CONTENT, vm.uiState.value.form.contentError)

    vm.updatePriority(AnnouncementPriority.URGENT)
    assertFalse(vm.uiState.value.canSave)

    vm.updateContent("The north gate opens at 16:00.")
    assertTrue(vm.uiState.value.canSave)
  }

  /**
   * Breaks if hasChanges does not compare the form with the loaded announcement, or if
   * needsDiscardConfirmation does not follow it. The compared fields and the trimming are tested in
   * AnnouncementFormTest (matches).
   */
  @Test
  fun aFormThatDiffersFromTheLoadedAnnouncementHasChanges() {
    val vm = viewModel().apply { load() }

    vm.updatePriority(AnnouncementPriority.URGENT)
    assertTrue(vm.uiState.value.needsDiscardConfirmation)
  }

  /**
   * Breaks if a text is stored untrimmed or a field is not stored, if the time of the edit is not
   * now, if the save writes the copy loaded at screen open (undoing a pin toggled since), or if a
   * saved form still takes typing.
   */
  @Test
  fun saveStoresTheTrimmedEditsOnTheLatestCopy() {
    val vm = viewModel().apply { load() }
    runBlocking { repo.local.setAnnouncementPinned("event-1", "ann-1", true) }
    vm.updateTitle("  Doors open ")
    vm.updateContent(" The south gate opens at 17:00. ")
    vm.updatePriority(AnnouncementPriority.URGENT)

    vm.save()

    val expected =
        seeded.copy(
            title = "Doors open",
            content = "The south gate opens at 17:00.",
            priority = AnnouncementPriority.URGENT,
            updatedAt = ZonedDateTime.now(clock),
            pinned = true,
        )
    assertEquals(expected, stored())
    assertEquals(expected, vm.uiState.value.announcement)
    assertTrue(vm.uiState.value.isSaved)
    assertFalse(vm.uiState.value.isSaving)

    vm.updateTitle("Later")
    assertEquals("  Doors open ", vm.uiState.value.form.title)
  }

  /** Breaks if a device clock behind the stored time is written as is, which the model refuses. */
  @Test
  fun aClockBehindTheStoredTimeKeepsTheStoredTime() {
    val behind = Clock.fixed(Instant.parse("2026-10-30T05:00:00Z"), zone)
    val vm = editedViewModel(clock = behind)

    vm.save()

    assertEquals("Doors open", stored().title)
    assertEquals(seeded.updatedAt.toInstant(), stored().updatedAt.toInstant())
  }

  /**
   * Breaks if canEdit at load ignores the role, the permission to edit any announcement or only
   * one's own, or the author, if a non-member gets a load error instead of no right, or if a user
   * who cannot edit can still change the form.
   */
  @Test
  fun loadLetsOnlyTheMembersAllowedByTheirRoleEdit() {
    val allowed =
        mapOf(
            "owner-1" to true,
            "manager-1" to true,
            "author-1" to true,
            "lead-2" to false,
            "staff-1" to false,
            "outsider" to false,
        )

    allowed.forEach { (user, canEdit) ->
      val vm = editedViewModel(userId = user)

      val state = vm.uiState.value
      assertEquals(user, seeded, state.announcement)
      assertNull(user, state.errorMsg)
      assertEquals(user, canEdit, state.canEdit)
      assertEquals(user, canEdit, state.canSave)
      assertEquals(user, if (canEdit) "Doors open" else seeded.title, state.form.title)
    }
  }

  /**
   * Breaks if the right to edit is not checked again on the latest stored event before writing, so
   * a demoted or kicked out user can still save, or if the refusal stays saving or shows the save
   * error instead of turning canEdit off.
   */
  @Test
  fun aUserWhoCanNoLongerEditIsRefusedAtSaveWithoutWriting() {
    val demoted = event.copy(roles = event.roles + ("manager-1" to Role.STAFF))
    val kicked =
        event.copy(
            members = event.members.filterNot { it.uid == "manager-1" },
            roles = event.roles - "manager-1",
        )
    // The event stored at save time.
    listOf(demoted, kicked).forEach { latest ->
      runBlocking { repo.local.editEvent("event-1", event) }
      repo.edits = 0
      val vm = editedViewModel(userId = "manager-1")
      assertTrue(vm.uiState.value.canSave)
      runBlocking { repo.local.editEvent("event-1", latest) }

      vm.save()

      val state = vm.uiState.value
      assertFalse(state.canEdit)
      assertFalse(state.isSaving)
      assertFalse(state.isSaved)
      assertNull(state.errorMsg)
      assertEquals(0, repo.edits)
      assertEquals(seeded, stored())
    }
  }

  /**
   * Breaks if canSave or isEditable ignores isSaving or isSaved, so a second tap writes twice or
   * the inputs stay open, if typing during the save changes the form, or if a saved form that still
   * differs asks to discard.
   */
  @Test
  fun aSaveInProgressIgnoresASecondTapAndLaterTyping() {
    val gate = CompletableDeferred<Unit>()
    repo.beforeEdit = { gate.await() }
    val vm = editedViewModel()
    assertTrue(vm.uiState.value.isEditable)

    vm.save()
    assertTrue(vm.uiState.value.isSaving)
    assertFalse(vm.uiState.value.isEditable)
    vm.save()
    vm.updateTitle("Later")
    assertEquals("Doors open", vm.uiState.value.form.title)
    gate.complete(Unit)
    idle()

    assertEquals(1, repo.edits)
    assertEquals("Doors open", stored().title)
    val state = vm.uiState.value
    assertTrue(state.isSaved)
    assertFalse(state.canSave)
    assertFalse(state.isEditable)
    assertFalse(state.needsDiscardConfirmation)
  }

  /**
   * Breaks if a failed write is shown as saved, resets the form or leaves it locked, if a retry
   * keeps the old error, or if a write that landed before the failure is not read back as saved.
   */
  @Test
  fun aFailedSaveKeepsTheFormAndARetryThatLandedEndsAsSaved() {
    repo.beforeEdit = { throw IllegalStateException("offline") }
    val vm = editedViewModel()

    vm.save()

    assertSaveError(vm)
    assertTrue(vm.uiState.value.canSave)
    assertTrue(vm.uiState.value.isEditable)
    assertEquals(seeded, stored())

    repo.beforeEdit = {}
    repo.afterEdit = { throw IllegalStateException("ack lost") }
    vm.save()

    assertTrue(vm.uiState.value.isSaved)
    assertNull(vm.uiState.value.errorMsg)
    assertEquals(stored(), vm.uiState.value.announcement)
    assertEquals("Doors open", stored().title)
  }

  /**
   * Breaks if the write has no timeout, or if a timeout is reported as a failure without reading
   * back the write that landed.
   */
  @Test
  fun aTimeoutAfterTheWriteLandedEndsAsSaved() {
    repo.afterEdit = { never.await() }
    val vm = editedViewModel()

    vm.save()
    idle(seconds = 5)

    assertTrue(vm.uiState.value.isSaved)
    assertFalse(vm.uiState.value.isSaving)
    assertEquals("Doors open", vm.uiState.value.announcement?.title)
  }

  /**
   * Breaks if the read-back after a failed write has no timeout of its own, or lets its failure
   * escape, so the form stays saving or crashes.
   */
  @Test
  fun aReadBackThatFailsOrHangsEndsAsTheSaveError() {
    val readBacks: List<suspend () -> Unit> =
        listOf({ throw IllegalStateException("still offline") }, { never.await() })
    repo.beforeEdit = { throw IllegalStateException("offline") }

    readBacks.forEach { readBack ->
      repo.edits = 0
      repo.beforeRead = { if (repo.edits > 0) readBack() }
      val vm = editedViewModel()

      vm.save()
      idle(seconds = 5)

      assertSaveError(vm)
    }
  }

  /**
   * Breaks if an announcement deleted before or during the save ends as a save error with Save
   * still enabled, is written again, or leaves Back asking to discard.
   */
  @Test
  fun anAnnouncementDeletedBeforeOrDuringTheSaveIsReportedGoneAndStoresNothing() {
    listOf(false, true).forEach { duringTheSave ->
      runBlocking { repo.local.editEvent("event-1", event) }
      repo.edits = 0
      val vm = editedViewModel()
      repo.reads = 0
      val delete: suspend () -> Unit = { repo.local.deleteAnnouncement("event-1", "ann-1") }
      if (duringTheSave) repo.beforeEdit = delete else runBlocking { delete() }

      vm.save()
      idle()

      val state = vm.uiState.value
      assertTrue(state.isGone)
      assertNull(state.errorMsg)
      assertFalse(state.isSaving)
      assertFalse(state.needsDiscardConfirmation)
      assertFalse(state.canSave)
      assertTrue(runBlocking { repo.local.getEvent("event-1") }.announcements.isEmpty())
      // A save refused by editLatest is neither written nor read back.
      if (!duringTheSave) {
        assertEquals(0, repo.edits)
        assertEquals(1, repo.reads)
      }
    }
  }

  /**
   * Breaks if a cancellation during the read-back that follows a failed write falls into a generic
   * catch, so the form stays saving or shows an error the user did not cause.
   */
  @Test
  fun aSaveCancelledDuringTheReadBackClearsSavingAndShowsNoError() {
    repo.beforeEdit = { throw IllegalStateException("offline") }
    repo.beforeRead = { if (repo.edits > 0) never.await() }
    val vm = editedViewModel()
    vm.save()
    idle()
    assertTrue(vm.uiState.value.isSaving)

    vm.viewModelScope.cancel()
    idle()

    assertFalse(vm.uiState.value.isSaving)
    assertNull(vm.uiState.value.errorMsg)
  }
}
