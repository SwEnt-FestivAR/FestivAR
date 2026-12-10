// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
// Written with the help of an AI coding assistant and reviewed line by line by the author.
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.task.overview

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.android.festivar.R
import com.android.festivar.model.task.Task
import com.android.festivar.ui.components.states.RefreshableListTestTags
import java.time.LocalDate
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The stateless overview: what it renders for a given state, with no ViewModel. */
@RunWith(AndroidJUnit4::class)
class TaskOverviewContentTest {
  @get:Rule val composeTestRule = createComposeRule()

  private fun row(
      id: String,
      minutes: Int? = null,
      start: LocalTime? = null,
      completed: Boolean = false,
      isMine: Boolean = false,
      isFull: Boolean = false,
  ) =
      OverviewRowUi(
          task = Task(id, EVENT, "Task $id", completed = completed, ownerId = "owner-1"),
          location = "",
          peopleNeeded = 1,
          estimatedMinutes = minutes,
          startTime = start,
          assigned = if (isFull) 1 else 0,
          isMine = isMine,
          isFull = isFull,
      )

  private val rows =
      listOf(
          OverviewSectionUi(
              OverviewGroup.NOW,
              listOf(row("mine", 60, LocalTime.of(10, 0), isMine = true)),
          ),
          OverviewSectionUi(
              OverviewGroup.MORNING,
              listOf(row("done", 20, LocalTime.of(9, 0), completed = true)),
          ),
          OverviewSectionUi(
              OverviewGroup.AFTERNOON,
              listOf(row("full", 90, LocalTime.of(14, 0), isFull = true)),
          ),
          OverviewSectionUi(
              OverviewGroup.EVENING,
              listOf(row("late", start = LocalTime.of(19, 0))),
          ),
          OverviewSectionUi(OverviewGroup.ANYTIME, listOf(row("open"))),
      )

  private fun setContent(state: TaskOverviewUiState) {
    composeTestRule.setContent { TaskOverviewContent(state) }
  }

  /** Breaks if a length stops reading <m> min, <h> h or <h> h <m> min. */
  @Test
  fun lengthsAreWordedInMinutesHoursOrBoth() {
    setContent(TaskOverviewUiState(isLoading = false, sections = rows, counts = SOME_TASKS))

    composeTestRule.onNodeWithText("20 min").assertIsDisplayed()
    composeTestRule.onNodeWithText("1 h").assertIsDisplayed()
    composeTestRule.onNodeWithText("1 h 30 min").assertIsDisplayed()
  }

  /** Breaks if a zero estimate shows as 0 min, or an odd one stops reading 1 h 1 min. */
  @Test
  fun aZeroEstimateIsHiddenAndAnOddOneReadsHoursAndMinutes() {
    val sections =
        listOf(
            OverviewSectionUi(
                OverviewGroup.ANYTIME,
                listOf(row("zero", 0), row("odd", 61)),
            )
        )
    setContent(TaskOverviewUiState(isLoading = false, sections = sections, counts = SOME_TASKS))

    composeTestRule.onNodeWithText("0 min").assertDoesNotExist()
    composeTestRule.onNodeWithText("1 h 1 min").assertIsDisplayed()
  }

  /** Breaks if the spoken pin stops putting done over mine over taken over open. */
  @Test
  fun thePinSpeaksDoneOverMineOverTakenOverOpen() {
    val sections =
        listOf(
            OverviewSectionUi(
                OverviewGroup.ANYTIME,
                listOf(
                    row("done", completed = true, isMine = true, isFull = true),
                    row("mine", isMine = true, isFull = true),
                    row("taken", isFull = true),
                    row("open"),
                ),
            )
        )
    setContent(TaskOverviewUiState(isLoading = false, sections = sections, counts = SOME_TASKS))

    mapOf(
            "done" to "Done task",
            "mine" to "Your task",
            "taken" to "Taken task",
            "open" to "Open task",
        )
        .forEach { (id, spoken) ->
          composeTestRule
              .onNode(
                  hasTestTag(TaskOverviewScreenTestTags.row(id)) and hasContentDescription(spoken)
              )
              .assertIsDisplayed()
        }
  }

  /** Breaks if a dated section stops naming its day beside the part of the day. */
  @Test
  fun aDatedSectionShowsItsDay() {
    val day = LocalDate.of(2026, 10, 11)
    val sections = listOf(OverviewSectionUi(OverviewGroup.MORNING, listOf(row("a")), day))
    setContent(TaskOverviewUiState(isLoading = false, sections = sections, counts = SOME_TASKS))

    composeTestRule
        .onNodeWithTag(TaskOverviewScreenTestTags.section(OverviewGroup.MORNING, day))
        .assertIsDisplayed()
    composeTestRule.onNodeWithText("MORNING · SUN 11 OCT").assertIsDisplayed()
  }

  /** Breaks if a done, mine, full or open row, or a section, stops rendering. */
  @Test
  fun everyKindOfRowAndEverySectionRenders() {
    setContent(TaskOverviewUiState(isLoading = false, sections = rows, counts = SOME_TASKS))

    rows.forEach { section ->
      composeTestRule
          .onNodeWithTag(TaskOverviewScreenTestTags.section(section.group))
          .assertIsDisplayed()
      section.rows.forEach {
        composeTestRule
            .onNodeWithTag(TaskOverviewScreenTestTags.row(it.task.taskId))
            .assertIsDisplayed()
      }
    }
  }

  /**
   * Breaks if the error message or its retry stops showing, the empty line shows, or retry stops
   * calling back.
   */
  @Test
  fun anErrorShowsItsMessageAndRetryCallsBack() {
    var retried = false
    composeTestRule.setContent {
      TaskOverviewContent(
          TaskOverviewUiState(isLoading = false, errorMsg = R.string.overview_load_failed),
          onRefresh = { retried = true },
      )
    }

    composeTestRule
        .onNodeWithTag(RefreshableListTestTags.ERROR_MESSAGE)
        .assertIsDisplayed()
        .assertTextContains("Could not load the tasks. Try again.")
    composeTestRule.onNodeWithTag(TaskOverviewScreenTestTags.EMPTY).assertDoesNotExist()
    composeTestRule.onNodeWithTag(RefreshableListTestTags.RETRY).performClick()
    assertTrue(retried)
  }

  /** Breaks if the first load shows the empty line or rows instead of the spinner. */
  @Test
  fun loadingShowsTheSpinnerAndNeitherTheEmptyLineNorRows() {
    setContent(TaskOverviewUiState(isLoading = true))

    composeTestRule.onNodeWithTag(RefreshableListTestTags.LOADING).assertIsDisplayed()
    composeTestRule.onNodeWithTag(TaskOverviewScreenTestTags.EMPTY).assertDoesNotExist()
    composeTestRule
        .onNodeWithTag(TaskOverviewScreenTestTags.section(OverviewGroup.NOW))
        .assertDoesNotExist()
  }

  /** Breaks if a refresh over existing rows hides them behind the spinner. */
  @Test
  fun aRefreshKeepsTheRowsAndHidesTheSpinner() {
    setContent(TaskOverviewUiState(isLoading = true, sections = rows, counts = SOME_TASKS))

    composeTestRule.onNodeWithTag(RefreshableListTestTags.LOADING).assertDoesNotExist()
    composeTestRule.onNodeWithTag(TaskOverviewScreenTestTags.row("open")).assertIsDisplayed()
  }

  /** Breaks if a failed reload under a filter showing nothing replaces it with the error state. */
  @Test
  fun aFailedReloadOfAnEmptyFilterKeepsItsLineUnderTheError() {
    setContent(
        TaskOverviewUiState(
            isLoading = false,
            errorMsg = R.string.overview_load_failed,
            counts = SOME_TASKS,
        )
    )

    composeTestRule.onNodeWithTag(RefreshableListTestTags.INLINE_ERROR).assertIsDisplayed()
    composeTestRule.onNodeWithTag(RefreshableListTestTags.FILTER_EMPTY).assertIsDisplayed()
    composeTestRule.onNodeWithTag(RefreshableListTestTags.ERROR_STATE).assertDoesNotExist()
  }

  /** Breaks if a search finding nothing among existing tasks stops naming its query. */
  @Test
  fun aSearchFindingNothingAmongTasksNamesItsQuery() {
    setContent(TaskOverviewUiState(isLoading = false, counts = SOME_TASKS, noResultsFor = "zzz"))
    val context = InstrumentationRegistry.getInstrumentation().targetContext

    composeTestRule
        .onNodeWithTag(RefreshableListTestTags.FILTER_EMPTY)
        .assertTextContains(context.getString(R.string.overview_no_results, "zzz"))
  }

  /** Breaks if a chip showing none of the existing tasks loses the filter hint. */
  @Test
  fun aChipShowingNoneOfTheTasksSaysToTryAnother() {
    setContent(TaskOverviewUiState(isLoading = false, counts = SOME_TASKS))
    val context = InstrumentationRegistry.getInstrumentation().targetContext

    composeTestRule
        .onNodeWithTag(RefreshableListTestTags.FILTER_EMPTY)
        .assertTextContains(context.getString(R.string.overview_empty))
  }

  /** Breaks if switching the chip keeps the previous scroll instead of starting at the top. */
  @Test
  fun switchingChipStartsBackAtTheTopOfTheList() {
    val manyRows = listOf(OverviewSectionUi(OverviewGroup.ANYTIME, (1..30).map { row("task$it") }))
    var filter by mutableStateOf(OverviewFilter.OPEN)
    composeTestRule.setContent {
      TaskOverviewContent(
          TaskOverviewUiState(
              filter = filter,
              isLoading = false,
              sections = manyRows,
              counts = SOME_TASKS,
          )
      )
    }
    composeTestRule
        .onNode(hasScrollToNodeAction())
        .performScrollToNode(hasTestTag(TaskOverviewScreenTestTags.row("task30")))

    filter = OverviewFilter.ALL

    composeTestRule.onNodeWithTag(TaskOverviewScreenTestTags.row("task1")).assertIsDisplayed()
  }

  /** Breaks if the open search field stops showing the state's query. */
  @Test
  fun anOpenSearchShowsTheQuery() {
    setContent(TaskOverviewUiState(isLoading = false, searchOpen = true, query = "bunt"))

    composeTestRule
        .onNodeWithTag(TaskOverviewScreenTestTags.SEARCH_FIELD)
        .assertIsDisplayed()
        .assertTextContains("bunt")
  }

  /** Breaks if a search finding nothing shows the empty line instead of naming its query. */
  @Test
  fun aSearchThatFindsNothingNamesItsQueryInsteadOfTheEmptyLine() {
    setContent(
        TaskOverviewUiState(
            isLoading = false,
            searchOpen = true,
            query = "  zzz ",
            noResultsFor = "zzz",
        )
    )
    val expected =
        InstrumentationRegistry.getInstrumentation()
            .targetContext
            .getString(R.string.overview_no_results, "zzz")

    composeTestRule
        .onNodeWithTag(TaskOverviewScreenTestTags.NO_RESULTS)
        .assertIsDisplayed()
        .assertTextContains(expected)
    composeTestRule.onNodeWithTag(TaskOverviewScreenTestTags.EMPTY).assertDoesNotExist()
  }

  /**
   * Breaks if an event with no task tells the user to try another filter, or the no results line
   * shows without the ViewModel asking for it.
   */
  @Test
  fun anEventWithNoTaskSaysItHasNoneYet() {
    setContent(TaskOverviewUiState(isLoading = false, searchOpen = true, query = "   "))

    val context = InstrumentationRegistry.getInstrumentation().targetContext

    composeTestRule
        .onNodeWithTag(TaskOverviewScreenTestTags.EMPTY)
        .assertIsDisplayed()
        .assertTextContains(context.getString(R.string.overview_no_tasks))
    composeTestRule.onNodeWithTag(TaskOverviewScreenTestTags.NO_RESULTS).assertDoesNotExist()
  }

  /** Breaks if the Add task button shows to a user whose role may not create tasks. */
  @Test
  fun addTaskIsHiddenWithoutThePermissionToCreateATask() {
    setContent(
        TaskOverviewUiState(
            isLoading = false,
            sections = rows,
            counts = SOME_TASKS,
            permissions = TaskOverviewPermissions(canSeeTasks = true, canCreateTask = false),
        )
    )

    composeTestRule.onNodeWithTag(TaskOverviewScreenTestTags.row("open")).assertIsDisplayed()
    composeTestRule.onNodeWithTag(TaskOverviewScreenTestTags.ADD_TASK).assertDoesNotExist()
  }

  /**
   * Breaks if the Add task button is hidden from a user who may create tasks, or stops calling
   * back.
   */
  @Test
  fun addTaskShowsWithThePermissionToCreateATaskAndCallsBack() {
    var adds = 0
    composeTestRule.setContent {
      TaskOverviewContent(
          TaskOverviewUiState(
              isLoading = false,
              permissions = TaskOverviewPermissions(canSeeTasks = true, canCreateTask = true),
          ),
          onAddTask = { adds++ },
      )
    }

    composeTestRule
        .onNodeWithTag(TaskOverviewScreenTestTags.ADD_TASK)
        .assertIsDisplayed()
        .performClick()
    assertEquals(1, adds)
  }

  private companion object {
    const val EVENT = "fete"

    /** The counts of an event that has tasks, whether or not the chip and the search show them. */
    val SOME_TASKS = mapOf(OverviewFilter.ALL to 1)
  }
}
