// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
// Written with the help of an AI coding assistant and reviewed line by line by the author.
// Co-authored-by: Claude Fable 5.1 <noreply@anthropic.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.task.overview

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.festivar.model.authentication.FakeAuthRepository
import com.android.festivar.model.datarepository.DataRepositoryLocal
import com.android.festivar.model.event.Event
import com.android.festivar.model.event.EventsRepositoryLocal
import com.android.festivar.model.event.role.Role
import com.android.festivar.model.map.Location
import com.android.festivar.model.map.geometry.GeoPosition
import com.android.festivar.model.task.Task
import com.android.festivar.model.task.TasksRepository
import com.android.festivar.model.task.TasksRepositoryLocal
import com.android.festivar.model.user.User
import com.android.festivar.ui.components.states.RefreshableListTestTags
import java.time.Duration
import java.time.ZonedDateTime
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Wiring only: the screen shows the ViewModel's state and calls back. The rules are unit tested.
 */
@RunWith(AndroidJUnit4::class)
class TaskOverviewScreenTest {
  @get:Rule val composeTestRule = createComposeRule()

  private val power =
      Task(
          "power",
          EVENT,
          "Run power to stage",
          estimatedTime = Duration.ofMinutes(80),
          location = Location("Stage", GeoPosition(46.5191, 6.5668)),
          maxAssign = 2,
          ownerId = "owner-1",
      )
  private val bunting =
      Task(
          "bunting",
          EVENT,
          "Hang bunting",
          location = Location("Marquee A", GeoPosition(46.5191, 6.5668)),
          ownerId = "owner-1",
      )
  private val sound =
      Task("sound", EVENT, "Sound check", assignees = listOf(User(ME)), ownerId = "owner-1")
  private val elsewhere =
      Task("elsewhere", "other-event", "Other event's task", ownerId = "owner-1")

  private val repository = TasksRepositoryLocal()

  /** The screen's view of [repository], counting how often it loads. */
  private val counting = CountingRepository(repository)

  /** Seeds this event's three tasks and one of another event. */
  @Before
  fun setUp() {
    runBlocking { listOf(power, bunting, sound, elsewhere).forEach { repository.addTask(it) } }
  }

  /** Shows the overview of [EVENT] for [ME], who has [role] in it, over the seeded repository. */
  private fun showOverview(
      role: Role,
      onBack: () -> Unit = {},
      onOpenTask: (String) -> Unit = {},
      onAddTask: () -> Unit = {},
  ) {
    val start = ZonedDateTime.now()
    val event =
        Event(
            eventId = EVENT,
            ownerId = OWNER,
            title = "Festival",
            members = listOf(User(OWNER), User(ME)),
            roles = mapOf(OWNER to Role.OWNER, ME to role),
            startDate = start,
            endDate = start.plusDays(1),
        )
    val viewModel =
        TaskOverviewViewModel(
            EVENT,
            ME,
            DataRepositoryLocal(
                authRepository = FakeAuthRepository(),
                tasksRepository = counting,
                eventsRepository = EventsRepositoryLocal(listOf(event)),
            ),
        )
    composeTestRule.setContent {
      TaskOverviewScreen(
          viewModel,
          onBack = onBack,
          onOpenTask = onOpenTask,
          onAddTask = onAddTask,
      )
    }
  }

  /**
   * Shows the overview of [EVENT] for [ME], a team lead unless told otherwise, over the seeded
   * repository, once its rows are in.
   */
  private fun setOverview(
      role: Role = Role.TEAM_LEAD,
      onBack: () -> Unit = {},
      onOpenTask: (String) -> Unit = {},
      onAddTask: () -> Unit = {},
  ) {
    showOverview(role, onBack, onOpenTask, onAddTask)
    composeTestRule.waitUntil(5_000) {
      composeTestRule
          .onAllNodesWithTag(TaskOverviewScreenTestTags.row(power.taskId))
          .fetchSemanticsNodes()
          .isNotEmpty()
    }
  }

  private fun assertRowGone(taskId: String) =
      composeTestRule.onNodeWithTag(TaskOverviewScreenTestTags.row(taskId)).assertDoesNotExist()

  /** Turns red when the title or a chip disappears or a chip stops showing its count. */
  @Test
  fun titleAndTheFourChipsShowWithTheirCounts() {
    setOverview()

    composeTestRule.onNodeWithTag(TaskOverviewScreenTestTags.TITLE).assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(TaskOverviewScreenTestTags.CHIP_OPEN)
        .assertIsDisplayed()
        .assertTextContains("2")
    composeTestRule
        .onNodeWithTag(TaskOverviewScreenTestTags.CHIP_MINE)
        .assertIsDisplayed()
        .assertTextContains("1")
    composeTestRule
        .onNodeWithTag(TaskOverviewScreenTestTags.CHIP_DONE)
        .assertIsDisplayed()
        .assertTextContains("0")
    composeTestRule
        .onNodeWithTag(TaskOverviewScreenTestTags.CHIP_ALL)
        .assertIsDisplayed()
        .assertTextContains("3")
  }

  /** Turns red when the screen shows another event's tasks or drops one of this event's. */
  @Test
  fun onlyThisEventsRowsAreShown() {
    setOverview()
    composeTestRule.onNodeWithTag(TaskOverviewScreenTestTags.CHIP_ALL).performClick()

    listOf(power, bunting, sound).forEach {
      composeTestRule.onNodeWithTag(TaskOverviewScreenTestTags.row(it.taskId)).assertIsDisplayed()
    }
    assertRowGone(elsewhere.taskId)
  }

  /** Turns red when the screen stops wording a row's place, people and length from resources. */
  @Test
  fun aRowShowsItsPlacePeopleAndLength() {
    setOverview()

    composeTestRule.onNodeWithText("Stage · 2 people needed · 1 h 20 min").assertIsDisplayed()
  }

  /** Turns red when a row stops calling onOpenTask with its own id. */
  @Test
  fun tappingARowOpensThatTask() {
    var opened: String? = null
    setOverview(onOpenTask = { opened = it })

    composeTestRule.onNodeWithTag(TaskOverviewScreenTestTags.row(bunting.taskId)).performClick()

    assertEquals(bunting.taskId, opened)
  }

  /** Turns red when the Done chip stops filtering or the empty line stops showing. */
  @Test
  fun doneWithNothingDoneShowsTheEmptyLine() {
    setOverview()

    composeTestRule.onNodeWithTag(TaskOverviewScreenTestTags.CHIP_DONE).performClick()

    composeTestRule.onNodeWithTag(RefreshableListTestTags.FILTER_EMPTY).assertIsDisplayed()
    assertRowGone(power.taskId)
  }

  /** Turns red when the search field stops reaching the ViewModel's query. */
  @Test
  fun searchingByTitleFiltersTheRows() {
    setOverview()

    composeTestRule.onNodeWithTag(TaskOverviewScreenTestTags.SEARCH).performClick()
    composeTestRule.onNodeWithTag(TaskOverviewScreenTestTags.SEARCH_FIELD).performTextInput("bunt")

    composeTestRule
        .onNodeWithTag(TaskOverviewScreenTestTags.row(bunting.taskId))
        .assertIsDisplayed()
    assertRowGone(power.taskId)
  }

  /** Turns red when the Add task button is dropped or no longer calls back. */
  @Test
  fun tappingAddTaskCallsOnAddTask() {
    var adds = 0
    setOverview(onAddTask = { adds++ })

    composeTestRule
        .onNodeWithTag(TaskOverviewScreenTestTags.ADD_TASK)
        .assertIsDisplayed()
        .performClick()

    assertEquals(1, adds)
  }

  /**
   * Breaks if a staff member, who may see but not create tasks, gets the Add task button or is sent
   * back.
   */
  @Test
  fun aStaffMemberSeesTheTasksWithoutTheAddTaskButton() {
    var backs = 0
    setOverview(role = Role.STAFF, onBack = { backs++ })
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(TaskOverviewScreenTestTags.row(power.taskId)).assertIsDisplayed()
    composeTestRule.onNodeWithTag(TaskOverviewScreenTestTags.ADD_TASK).assertDoesNotExist()
    assertEquals(0, backs)
  }

  /** Breaks if a visitor, who may not see the tasks, is not sent back once, or sees a task. */
  @Test
  fun aVisitorIsSentBackOnceTheEventIsLoaded() {
    var backs = 0
    showOverview(role = Role.VISITOR, onBack = { backs++ })

    composeTestRule.waitUntil(5_000) { backs > 0 }
    composeTestRule.waitForIdle()

    assertEquals(1, backs)
    assertRowGone(power.taskId)
    composeTestRule.onNodeWithTag(TaskOverviewScreenTestTags.ADD_TASK).assertDoesNotExist()
  }

  /** Turns red when the back button stops calling onBack. */
  @Test
  fun backCallsOnBack() {
    var back = false
    setOverview(onBack = { back = true })

    composeTestRule.onNodeWithTag(TaskOverviewScreenTestTags.BACK).performClick()

    assertTrue(back)
  }

  /** Turns red when a second load effect beside the resume load fetches the tasks again on open. */
  @Test
  fun openingTheScreenLoadsTheTasksExactlyOnce() {
    setOverview()
    composeTestRule.waitForIdle()

    assertEquals(1, counting.loads.get())
  }

  /** Breaks if swiping down does not reload, or a failed reload hides the rows or the retry. */
  @Test
  fun swipingDownReloadsAndAFailureKeepsTheRowsWithARetry() {
    setOverview()
    composeTestRule.waitForIdle()
    val loadsBefore = counting.loads.get()
    counting.fails = true

    composeTestRule.onNodeWithTag(RefreshableListTestTags.PULL_TO_REFRESH).performTouchInput {
      swipeDown()
    }
    composeTestRule.waitUntil(5_000) { counting.loads.get() == loadsBefore + 1 }

    composeTestRule.onNodeWithTag(RefreshableListTestTags.INLINE_ERROR).assertIsDisplayed()
    composeTestRule.onNodeWithTag(TaskOverviewScreenTestTags.row(power.taskId)).assertIsDisplayed()

    counting.fails = false
    composeTestRule.onNodeWithTag(RefreshableListTestTags.RETRY).performClick()

    composeTestRule.onNodeWithTag(RefreshableListTestTags.INLINE_ERROR).assertDoesNotExist()
  }

  /** Reads through [inner], counting every load in [loads] and failing it while [fails] is set. */
  private class CountingRepository(private val inner: TasksRepositoryLocal) :
      TasksRepository by inner {
    val loads = AtomicInteger()
    @Volatile var fails = false

    override suspend fun getAllTasks(eventId: String): List<Task> {
      loads.incrementAndGet()
      check(!fails) { "fetch failed" }
      return inner.getAllTasks(eventId)
    }
  }

  private companion object {
    const val EVENT = "fete"
    const val ME = "me"
    const val OWNER = "owner-1"
  }
}
