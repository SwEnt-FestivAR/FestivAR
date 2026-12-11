// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.task.details

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.festivar.model.audio.PendingRecording
import com.android.festivar.model.audio.PlayerState
import com.android.festivar.model.datarepository.DataRepositoryLocal
import com.android.festivar.model.event.Event
import com.android.festivar.model.event.EventsRepositoryLocal
import com.android.festivar.model.event.role.Role
import com.android.festivar.model.task.Task
import com.android.festivar.model.task.TasksRepositoryLocal
import com.android.festivar.model.user.User
import com.android.festivar.model.user.UsersRepositoryLocal
import com.android.festivar.model.voicenote.VoiceNote
import com.android.festivar.ui.theme.AppTheme
import io.mockk.mockk
import java.time.Duration
import java.time.ZoneOffset
import java.time.ZonedDateTime
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * What [TaskDetailsScreen] does when the user leaves it or the app, what it shows once the task is
 * gone, and what it keeps across a rotation, on Robolectric.
 */
@RunWith(AndroidJUnit4::class)
class TaskDetailsLeaveAndGoneTest {
  @get:Rule val composeTestRule = createComposeRule()

  private val owner = User("owner")
  private val start = ZonedDateTime.of(2026, 10, 17, 8, 0, 0, 0, ZoneOffset.UTC)
  private val note =
      VoiceNote("n1", "https://fake/t1/1.m4a", Duration.ofSeconds(4), start, listOf(0.5f))
  private val recorder = FakeVoiceRecorder()
  private val player = FakeVoicePlayer()
  private val services = VoiceNoteServices(recorder, FakeAudioRepository(), player)

  /** A [LifecycleOwner] whose state the test moves itself. */
  private class TestLifecycleOwner : LifecycleOwner {
    val registry = LifecycleRegistry.createUnsafe(this)
    override val lifecycle: Lifecycle
      get() = registry
  }

  private val lifecycleOwner = TestLifecycleOwner()

  /** Shows the screen of [task], seen by the owner of its event, under [lifecycleOwner]. */
  private fun showScreen(task: Task, onBack: () -> Unit = {}): TaskDetailsViewModel {
    val event =
        Event(
            eventId = task.eventId,
            ownerId = owner.uid,
            title = "Summer festival",
            members = listOf(owner),
            roles = mapOf(owner.uid to Role.OWNER),
            tasks = listOf(task),
            startDate = start,
            endDate = start.plusHours(10),
        )
    val tasks = TasksRepositoryLocal()
    runBlocking { tasks.addTask(task) }
    val data =
        DataRepositoryLocal(
            authRepository = mockk(),
            tasksRepository = tasks,
            eventsRepository = EventsRepositoryLocal(listOf(event)),
            usersRepository = UsersRepositoryLocal(listOf(owner)),
        )
    val viewModel = TaskDetailsViewModel(task.taskId, owner, data, services)
    composeTestRule.runOnUiThread { lifecycleOwner.registry.currentState = Lifecycle.State.RESUMED }
    composeTestRule.setContent {
      CompositionLocalProvider(LocalLifecycleOwner provides lifecycleOwner) {
        AppTheme { TaskDetailsScreen(viewModel = viewModel, onBack = onBack) }
      }
    }
    composeTestRule.waitUntil { viewModel.uiState.value.task != null }
    return viewModel
  }

  /** Moves the screen to the background, as leaving it for another screen or pressing Home. */
  private fun leave() {
    composeTestRule.runOnUiThread { lifecycleOwner.registry.currentState = Lifecycle.State.CREATED }
    composeTestRule.waitForIdle()
  }

  /**
   * Breaks if leaving the screen or pressing Home keeps the microphone recording until the screen
   * is closed for good, or drops what was recorded.
   */
  @Test
  fun leavingStopsTheRecordingAndKeepsItWaiting() {
    val viewModel = showScreen(Task("t1", "e1", "Run power to stage", ownerId = owner.uid))
    viewModel.voiceNote.startRecording()

    leave()

    assertEquals(
        PendingRecording.Waiting(recorder.duration),
        viewModel.voiceNote.uiState.value.pending,
    )
    assertFalse(viewModel.voiceNote.uiState.value.isRecording)
  }

  /** Breaks if leaving the screen or pressing Home lets the voice note play on. */
  @Test
  fun leavingPausesTheVoiceNote() {
    val viewModel =
        showScreen(Task("t1", "e1", "Run power to stage", ownerId = owner.uid, voiceNote = note))
    viewModel.voiceNote.togglePlay()

    leave()

    assertEquals(PlayerState.Paused(note.audioUrl), player.state.value)
  }

  /**
   * Breaks if a gone task shows no sentence, keeps an action, or its Close button does not leave.
   */
  @Test
  fun aGoneTaskSaysSoAndCloseLeaves() {
    var backs = 0
    composeTestRule.setContent {
      AppTheme {
        TaskDetailsContent(
            TaskDetailsUiState(currentUserId = owner.uid, isLoading = false, isGone = true),
            onBack = { backs++ },
        )
      }
    }

    composeTestRule
        .onNodeWithTag(TaskDetailsScreenTestTags.GONE)
        .assertIsDisplayed()
        .assertTextEquals("This task no longer exists.")
    composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.FIXED_BOTTOM_BAR).assertDoesNotExist()
    composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.GONE_CLOSE).performClick()

    assertEquals(1, backs)
  }

  /** Breaks if rotating the phone closes the delete confirmation the user opened. */
  @Test
  fun theDeleteConfirmationSurvivesARotation() {
    val restoration = StateRestorationTester(composeTestRule)
    val state =
        TaskDetailsUiState(
            currentUserId = owner.uid,
            task = Task("t1", "e1", "Run power to stage", ownerId = owner.uid),
            isLoading = false,
            permissions = TaskDetailsPermissions(editPermission = true, deletePermission = true),
        )
    restoration.setContent { AppTheme { TaskDetailsContent(state) } }
    composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.MORE_ACTIONS_BUTTON).performClick()
    composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.DELETE_MENU_ITEM).performClick()

    restoration.emulateSavedInstanceStateRestore()

    composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.DELETE_DIALOG).assertIsDisplayed()
  }
}
