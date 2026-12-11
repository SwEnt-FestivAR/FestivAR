// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Gemini <noreply@google.com>
package com.android.festivar.ui.task.details

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onChild
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.festivar.model.datarepository.DataRepositoryLocal
import com.android.festivar.model.event.Event
import com.android.festivar.model.event.EventsRepositoryLocal
import com.android.festivar.model.event.role.Role
import com.android.festivar.model.firestore.NotCachedException
import com.android.festivar.model.task.Task
import com.android.festivar.model.task.TasksRepository
import com.android.festivar.model.task.TasksRepositoryLocal
import com.android.festivar.model.user.User
import com.android.festivar.model.user.UsersRepositoryLocal
import com.android.festivar.ui.components.people.PeopleCardTestTags
import com.android.festivar.ui.components.states.RefreshableListTestTags
import com.android.festivar.ui.components.states.assertFailedReloadKeeps
import com.android.festivar.ui.theme.AppTheme
import io.mockk.mockk
import java.time.ZonedDateTime
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The height given to each preview, so that its list has room to compose the page. */
private val PreviewHeight = 800.dp

/**
 * Wiring only: the screen shows the ViewModel's state and calls back. The rules are unit tested.
 * Also composes the previews once, so one that crashes is caught by the tests. What each state
 * shows is tested in TaskDetailsContentTest.
 */
@RunWith(AndroidJUnit4::class)
class TaskDetailsScreenTest {
  @get:Rule val composeTestRule = createComposeRule()

  private val sami = User("u1", "Sami", "Kabbaj")
  private val teamLead = User("owner-1")
  private val visitor = User("visitor")
  private val task = Task("t1", "e1", "Run power to stage", maxAssign = 1, ownerId = "owner-1")

  private lateinit var repository: TasksRepositoryLocal
  private lateinit var dataRepository: DataRepositoryLocal

  // Taking the task goes through dataRepository.joinTask, which also reads its event and the user.
  // The roles in the event decide what each user may do: Sami is staff, the owner of the task a
  // team lead.
  @Before
  fun setUp() {
    val start = ZonedDateTime.parse("2026-07-01T14:00:00+02:00")
    val eventOwner = User("owner")
    val event =
        Event(
            eventId = task.eventId,
            ownerId = eventOwner.uid,
            title = "Summer festival",
            members = listOf(eventOwner, sami, teamLead, visitor),
            roles =
                mapOf(
                    eventOwner.uid to Role.OWNER,
                    sami.uid to Role.STAFF,
                    teamLead.uid to Role.TEAM_LEAD,
                    visitor.uid to Role.VISITOR,
                ),
            tasks = listOf(task),
            startDate = start,
            endDate = start.plusHours(10),
        )
    repository = TasksRepositoryLocal()
    runBlocking { repository.addTask(task) }
    dataRepository =
        DataRepositoryLocal(
            authRepository = mockk(),
            tasksRepository = repository,
            eventsRepository = EventsRepositoryLocal(listOf(event)),
            usersRepository = UsersRepositoryLocal(listOf(sami, teamLead, visitor)),
        )
  }

  private fun exists(tag: String) =
      composeTestRule.onAllNodes(hasTestTag(tag)).fetchSemanticsNodes().isNotEmpty()

  private fun setScreen(
      user: User,
      onBack: () -> Unit = {},
      onEdit: (String) -> Unit = {},
      onTaskDeleted: () -> Unit = {},
  ) {
    val viewModel = TaskDetailsViewModel(task.taskId, user, dataRepository)
    composeTestRule.setContent {
      AppTheme {
        TaskDetailsScreen(
            viewModel = viewModel,
            onBack = onBack,
            onEdit = onEdit,
            onTaskDeleted = onTaskDeleted,
        )
      }
    }
  }

  private fun showScreen(
      user: User = sami,
      onBack: () -> Unit = {},
      onEdit: (String) -> Unit = {},
      onTaskDeleted: () -> Unit = {},
  ) {
    setScreen(user, onBack, onEdit, onTaskDeleted)
    composeTestRule.waitUntil(5_000) { exists(TaskDetailsScreenTestTags.TITLE) }
  }

  /**
   * Breaks if a role that may edit the task gets no edit button, or the tap does not pass the id.
   */
  @Test
  fun theOwnerSeesTheEditButtonAndATapCallsOnEdit() {
    val edited = mutableListOf<String>()
    showScreen(user = teamLead, onEdit = { edited += it })

    composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.MORE_ACTIONS_BUTTON).performClick()
    composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.EDIT_MENU_ITEM).performClick()

    assertEquals(listOf(task.taskId), edited)
  }

  /** Breaks if a staff member, whose role may not edit tasks, is offered the edit. */
  @Test
  fun aVolunteerSeesNoOwnerMenu() {
    showScreen()

    assertFalse(exists(TaskDetailsScreenTestTags.MORE_ACTIONS_BUTTON))
  }

  /** Breaks if a visitor of the event, who may not see its tasks, stays on the screen. */
  @Test
  fun aVisitorIsSentBack() {
    var backs = 0
    setScreen(user = visitor, onBack = { backs++ })

    composeTestRule.waitUntil(5_000) { backs == 1 }
    assertEquals(1, backs)
    assertFalse(exists(TaskDetailsScreenTestTags.TITLE))
  }

  /** Breaks if the screen leaves before the task is loaded, for a user who may see it. */
  @Test
  fun aVolunteerWhoMaySeeTheTaskIsNotSentBack() {
    var backs = 0
    showScreen(onBack = { backs++ })

    assertEquals(0, backs)
  }

  /**
   * Breaks if confirming the deletion from the menu of a role that may delete the task does not
   * call onTaskDeleted once.
   */
  @Test
  fun successfulDeletionCallsOnTaskDeleted() {
    var deletionCount = 0
    showScreen(user = teamLead, onTaskDeleted = { deletionCount++ })

    composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.MORE_ACTIONS_BUTTON).performClick()
    composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.DELETE_MENU_ITEM).performClick()
    composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.DELETE_CONFIRM_BUTTON).performClick()

    composeTestRule.waitUntil(5_000) { deletionCount == 1 }
    assertEquals(1, deletionCount)
  }

  private fun assertBadge(label: String) =
      composeTestRule
          .onNodeWithTag(TaskDetailsScreenTestTags.STATUS_BADGE)
          .onChild()
          .assertTextContains(label)

  /** Breaks if the screen does not show the loaded task's title and Open badge. */
  @Test
  fun showsTheLoadedTask() {
    showScreen()
    composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.TITLE).assertTextContains(task.title)
    assertBadge("Open")
  }

  /** Breaks if the top bar does not show the event name. */
  @Test
  fun topBarShowsEventName() {
    showScreen()
    composeTestRule
        .onNodeWithTag(TaskDetailsScreenTestTags.EVENT_TITLE)
        .assertTextContains("Summer festival")
  }

  /** Breaks if taking the task does not store the user on it or show it as Yours. */
  @Test
  fun takingTheTaskSavesItAndShowsItAsYours() {
    showScreen()
    composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.TAKE_BUTTON).performClick()
    composeTestRule.waitUntil(5_000) { exists(TaskDetailsScreenTestTags.GIVE_BACK_BUTTON) }
    assertBadge("Yours")
    val saved = runBlocking { repository.getTask(task.taskId) }
    assertEquals(listOf(sami.uid), saved.assignees.map { it.uid })
  }

  /** Breaks if confirming the give back does not free the stored task or show it as Open. */
  @Test
  fun confirmingGiveBackThroughTheViewModelFreesTheStoredTask() {
    showScreen()
    composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.TAKE_BUTTON).performClick()
    composeTestRule.waitUntil(5_000) { exists(TaskDetailsScreenTestTags.GIVE_BACK_BUTTON) }
    composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.GIVE_BACK_BUTTON).performClick()
    composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.GIVE_BACK_CONFIRM_BUTTON).performClick()
    composeTestRule.waitUntil(5_000) { exists(TaskDetailsScreenTestTags.TAKE_BUTTON) }
    assertBadge("Open")
    val saved = runBlocking { repository.getTask(task.taskId) }
    assertEquals(emptyList<String>(), saved.assignees.map { it.uid })
  }

  /** Breaks if confirming mark done does not complete the stored task or show it as Done. */
  @Test
  fun confirmingMarkDoneThroughTheViewModelCompletesTheStoredTask() {
    showScreen()
    composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.TAKE_BUTTON).performClick()
    composeTestRule.waitUntil(5_000) { exists(TaskDetailsScreenTestTags.MARK_DONE_BUTTON) }
    composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.MARK_DONE_BUTTON).performClick()
    composeTestRule.waitUntil(5_000) { exists(TaskDetailsScreenTestTags.MARK_DONE_CONFIRM_BUTTON) }
    composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.MARK_DONE_CONFIRM_BUTTON).performClick()
    composeTestRule.waitUntil(5_000) { exists(TaskDetailsScreenTestTags.STATUS_BADGE) }
    assertBadge("Done")
    val saved = runBlocking { repository.getTask(task.taskId) }
    assertTrue(saved.completed)
  }

  /** Breaks if taking the task does not show the On this task section with one person. */
  @Test
  fun takingTheTaskShowsMeOnIt() {
    showScreen()
    composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.TAKE_BUTTON).performClick()
    composeTestRule.waitUntil(5_000) { exists(TaskDetailsScreenTestTags.ON_THIS_TASK_SECTION) }
    composeTestRule
        .onNodeWithTag(TaskDetailsScreenTestTags.ON_THIS_TASK_SECTION)
        .assertIsDisplayed()
    composeTestRule
        .onNode(
            hasTestTag(PeopleCardTestTags.COUNT).and(hasText("1 person")),
            useUnmergedTree = true,
        )
        .performScrollTo()
        .assertIsDisplayed()
  }

  /**
   * Breaks if a tap on a task deleted while its details are open answers "save failed" with the old
   * task and its buttons still shown, instead of saying it is gone with a Close that leaves once.
   */
  @Test
  fun aTaskDeletedWhileOpenIsSaidToBeGoneAndCloseLeaves() {
    var backs = 0
    showScreen(onBack = { backs++ })
    runBlocking { repository.deleteTask(task.taskId) }

    composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.TAKE_BUTTON).performClick()
    composeTestRule.waitUntil(5_000) { exists(TaskDetailsScreenTestTags.GONE) }

    assertFalse(exists(TaskDetailsScreenTestTags.TITLE))
    assertFalse(exists(TaskDetailsScreenTestTags.TAKE_BUTTON))
    assertFalse(exists(TaskDetailsScreenTestTags.ERROR_MESSAGE))
    assertEquals(0, backs)
    composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.GONE_CLOSE).performClick()
    assertEquals(1, backs)
  }

  /** Breaks if the back button does not call onBack once. */
  @Test
  fun backIsForwarded() {
    var backs = 0
    showScreen(onBack = { backs++ })
    composeTestRule.onNodeWithTag(TaskDetailsScreenTestTags.BACK_BUTTON).performClick()
    assertEquals(1, backs)
  }

  /** Breaks if swiping down does not reload, or a failed reload hides the task or the retry. */
  @Test
  fun swipingDownReloadsAndAFailureKeepsTheTaskWithARetry() {
    val stored = repository
    var loads = 0
    var fails = false
    val failing =
        object : TasksRepository by stored {
          override suspend fun getTask(taskId: String): Task {
            loads++
            check(!fails) { "fetch failed" }
            return stored.getTask(taskId)
          }
        }
    dataRepository =
        DataRepositoryLocal(
            authRepository = mockk(),
            tasksRepository = failing,
            eventsRepository = dataRepository.eventsRepository,
            usersRepository = dataRepository.usersRepository,
        )
    showScreen()
    composeTestRule.assertFailedReloadKeeps(
        contentTag = TaskDetailsScreenTestTags.TITLE,
        loads = { loads },
        setFails = { fails = it },
    )
  }

  /**
   * Breaks if Task details loads forever, or offers no Retry, when the task was never cached
   * offline.
   */
  @Test
  fun neverCachedTaskShowsTheErrorWithRetry() {
    var loads = 0
    val stored = repository
    val notCached =
        object : TasksRepository by stored {
          override suspend fun getTask(taskId: String): Task {
            loads++
            throw NotCachedException("task $taskId was never cached")
          }
        }
    dataRepository =
        DataRepositoryLocal(
            authRepository = mockk(),
            tasksRepository = notCached,
            eventsRepository = dataRepository.eventsRepository,
            usersRepository = dataRepository.usersRepository,
        )
    setScreen(sami)
    composeTestRule.waitUntil(5_000) { exists(RefreshableListTestTags.ERROR_STATE) }

    composeTestRule.onNodeWithTag(RefreshableListTestTags.ERROR_STATE).assertIsDisplayed()
    composeTestRule.onNodeWithTag(RefreshableListTestTags.RETRY).assertIsDisplayed()
    assertFalse(exists(RefreshableListTestTags.LOADING))
    val before = loads
    composeTestRule.onNodeWithTag(RefreshableListTestTags.RETRY).performClick()
    composeTestRule.waitUntil(5_000) { loads > before }
  }

  @Composable
  private fun Preview(content: @Composable () -> Unit) {
    Box(Modifier.height(PreviewHeight)) { content() }
  }

  /**
   * Breaks if one of the previews no longer composes, or one showing a task loses its status badge.
   */
  @Test
  fun previewsCompose() {
    composeTestRule.setContent {
      Column(Modifier.verticalScroll(rememberScrollState())) {
        Preview { TaskDetailsOpenPreview() }
        Preview { TaskDetailsTakenPreview() }
        Preview { TaskDetailsYoursPreview() }
        Preview { TaskDetailsDonePreview() }
        Preview { TaskDetailsLoadErrorPreview() }
        Preview { TaskDetailsSaveErrorPreview() }
      }
    }
    // Every preview but the load error shows a task, so has a status badge.
    composeTestRule.onAllNodesWithTag(TaskDetailsScreenTestTags.STATUS_BADGE).assertCountEquals(5)
  }
}
