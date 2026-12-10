// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.event.map

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.height
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.festivar.R
import com.android.festivar.model.task.Task
import com.android.festivar.model.user.User
import com.android.festivar.ui.components.layout.FestivarSheetTestTags
import com.android.festivar.ui.components.map.MapPinTestTags
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** UI tests of the sheet listing tasks over the map. */
@RunWith(AndroidJUnit4::class)
class TaskSheetTest {
  @get:Rule val composeTestRule = createComposeRule()

  private val clicked = mutableListOf<String>()
  private val opened = mutableListOf<String>()

  private val nineThirty = ZonedDateTime.of(2026, 10, 17, 9, 30, 0, 0, ZoneId.systemDefault())

  private fun task(id: String, title: String = "Task $id", startTime: ZonedDateTime? = null) =
      Task(
          taskId = id,
          eventId = "event",
          title = title,
          startTime = startTime,
          ownerId = "owner",
      )

  private fun setSheet(tasks: List<Task>) {
    composeTestRule.setContent {
      TaskSheet("Heading", tasks, onTaskClick = clicked::add, onOpenTask = opened::add)
    }
  }

  private val resources = ApplicationProvider.getApplicationContext<Context>().resources

  private val nobody = resources.getString(R.string.task_sheet_nobody)

  private fun people(assigned: Int, needed: Int) =
      resources.getQuantityString(R.plurals.task_sheet_people, needed, assigned, needed)

  private fun timeAndCrew(time: String, crew: String) =
      resources.getString(R.string.task_sheet_time_crew, time, crew)

  private fun rows() = composeTestRule.onAllNodesWithTag(TaskSheetTestTags.ROW)

  private fun openButtons() = composeTestRule.onAllNodesWithTag(TaskSheetTestTags.OPEN_TASK)

  /** Breaks if the heading, a row, or a row's pin or button is missing. */
  @Test
  fun sheet_showsItsHeadingAndOneRowPerTask() {
    setSheet(listOf(task("1"), task("2")))

    composeTestRule.onNodeWithTag(FestivarSheetTestTags.TITLE).assertTextEquals("Heading")
    rows().assertCountEquals(2)
    rows()[0].assertTextContains("Task 1")
    rows()[1].assertTextContains("Task 2")
    composeTestRule
        .onAllNodesWithTag(MapPinTestTags.TASK, useUnmergedTree = true)
        .assertCountEquals(2)
    openButtons().assertCountEquals(2)
    openButtons()[0].assertTextEquals(resources.getString(R.string.task_sheet_open))
  }

  /** Breaks if the start time is not shown in the time zone of the phone before the crew. */
  @Test
  fun row_showsTheLocalStartTimeAndTheCrew() {
    val elsewhere = nineThirty.withZoneSameInstant(ZoneOffset.ofHours(9))
    setSheet(listOf(task("1", startTime = elsewhere)))

    rows()[0].assertTextContains(timeAndCrew("09:30", nobody))
  }

  /** Breaks if a task without a start time keeps a separator or a placeholder. */
  @Test
  fun rowWithoutStartTime_showsOnlyTheCrew() {
    setSheet(listOf(task("1")))

    rows()[0].assertTextContains(nobody)
  }

  /** Breaks if the one person of a task, who has no name, is not counted in the singular. */
  @Test
  fun rowOfANamelessPerson_countsOnePerson() {
    setSheet(listOf(task("1").copy(assignees = listOf(User(uid = "anonymous")))))

    rows()[0].assertTextContains(people(1, 1))
  }

  /** Breaks if the plural follows the people on the task instead of the people it needs. */
  @Test
  fun rowOfOneOfSeveralPeople_countsInThePlural() {
    val one = listOf(User(uid = "sami"))
    setSheet(listOf(task("1").copy(maxAssign = 4, assignees = one)))

    rows()[0].assertTextContains(people(1, 4))
  }

  /** Breaks if "Open" reports the id of another task, or also counts as a tap on the row. */
  @Test
  fun open_reportsTheTaskOfItsRowOnly() {
    setSheet(listOf(task("1"), task("2")))

    openButtons()[1].performClick()

    assertEquals(listOf("2"), opened)
    assertEquals(emptyList<String>(), clicked)
  }

  /** Breaks if a tap on a row reports nothing, another id, or opens the task. */
  @Test
  fun tapOnARow_reportsItsTaskWithoutOpeningIt() {
    setSheet(listOf(task("1"), task("2")))

    composeTestRule.onNodeWithText("Task 2").performClick()

    assertEquals(listOf("2"), clicked)
    assertEquals(emptyList<String>(), opened)
  }

  /** Breaks if a long title takes a third line or is cut without an ellipsis. */
  @Test
  @GraphicsMode(GraphicsMode.Mode.NATIVE) // Measures the real text, so that the title wraps.
  fun longTitle_isCutAfterTwoLines() {
    val title = "Set up the bar by the main stage ".repeat(6)
    setSheet(listOf(task("1", title = title)))

    val layouts = mutableListOf<TextLayoutResult>()
    composeTestRule
        .onNodeWithText(title, useUnmergedTree = true)
        .fetchSemanticsNode()
        .config[SemanticsActions.GetTextLayoutResult]
        .action!!(layouts)

    assertEquals(2, layouts.single().lineCount)
    assertTrue(layouts.single().isLineEllipsized(1))
  }

  private val manyTasks = (1..30).map { task("$it") }

  /** Shows the sheet in a full screen, as over a map, so that it can be compared with it. */
  private fun setSheetOverFullScreen() {
    composeTestRule.setContent {
      Box(Modifier.fillMaxSize()) {
        TaskSheet("Heading", manyTasks, onTaskClick = {}, onOpenTask = {})
      }
    }
  }

  private fun assertSheetLeavesRoomForTheMap() {
    val sheet =
        composeTestRule.onNodeWithTag(FestivarSheetTestTags.SHEET).getUnclippedBoundsInRoot()
    assertTrue(sheet.height < composeTestRule.onRoot().getUnclippedBoundsInRoot().height)
  }

  private fun scrollTo(title: String) {
    composeTestRule.onNode(hasScrollAction()).performScrollToNode(hasText(title))
  }

  /** Breaks if a long list covers the whole screen or its last task cannot be reached. */
  @Test
  fun longList_scrollsInsideTheSheet() {
    setSheetOverFullScreen()

    assertSheetLeavesRoomForTheMap()
    scrollTo("Task 30")

    composeTestRule.onNodeWithText("Task 30").assertIsDisplayed()
    composeTestRule.onNodeWithTag(FestivarSheetTestTags.TITLE).assertIsDisplayed()
  }

  /** Breaks if the same tasks in another order keep the old scroll position. */
  @Test
  fun reorderedList_returnsToTheTop() {
    var tasks by mutableStateOf(manyTasks)
    composeTestRule.setContent { TaskSheet("Heading", tasks, onTaskClick = {}, onOpenTask = {}) }
    scrollTo("Task 30")

    tasks = manyTasks.reversed()

    composeTestRule.onNodeWithText("Task 30").assertIsDisplayed()
  }

  /** Breaks if the screen cannot place the sheet with its modifier. */
  @Test
  fun modifier_placesTheSheet() {
    composeTestRule.setContent {
      Box(Modifier.fillMaxSize()) {
        TaskSheet(
            "Heading",
            listOf(task("1")),
            onTaskClick = {},
            onOpenTask = {},
            modifier = Modifier.align(Alignment.BottomCenter),
        )
      }
    }

    val sheet =
        composeTestRule.onNodeWithTag(FestivarSheetTestTags.SHEET).getUnclippedBoundsInRoot()
    assertEquals(composeTestRule.onRoot().getUnclippedBoundsInRoot().bottom, sheet.bottom)
  }

  /** Breaks if other tasks open scrolled down, or a reload of the same tasks jumps to the top. */
  @Test
  fun list_returnsToTheTopOnlyForOtherTasks() {
    var tasks by mutableStateOf(manyTasks)
    composeTestRule.setContent { TaskSheet("Heading", tasks, onTaskClick = {}, onOpenTask = {}) }
    scrollTo("Task 30")

    tasks = manyTasks.map { it.copy(description = "Reloaded") }
    composeTestRule.onNodeWithText("Task 30").assertIsDisplayed()

    tasks = listOf(task("new")) + manyTasks
    composeTestRule.onNodeWithText("Task new").assertIsDisplayed()
  }

  /** Breaks if a preview no longer shows one task, or several with each kind of crew. */
  @Test
  @Config(qualifiers = "+h900dp") // Tall enough for both sheets to compose all their rows.
  fun previews_showOneTaskAndSeveralTasks() {
    composeTestRule.setContent {
      Column {
        TaskSheetOneTaskPreview()
        TaskSheetSeveralTasksPreview()
      }
    }

    rows().assertCountEquals(4)
    val withSami = resources.getString(R.string.task_sheet_with, "Sami K.")
    composeTestRule.onAllNodesWithText(timeAndCrew("09:30", withSami)).assertCountEquals(2)
    composeTestRule.onNodeWithText(timeAndCrew("10:00", people(2, 3))).assertIsDisplayed()
    composeTestRule.onNodeWithText(timeAndCrew("11:30", nobody)).assertIsDisplayed()
  }
}
