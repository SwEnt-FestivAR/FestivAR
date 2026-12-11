// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.event.map

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.android.festivar.R
import com.android.festivar.model.map.geometry.EPFL_LOCATION
import com.android.festivar.ui.components.layout.FestivarSheetTestTags
import com.android.festivar.ui.components.map.FestivarMapTestTags
import com.android.festivar.ui.components.map.FullScreenMapTestTags
import com.android.festivar.ui.components.map.MapStateScreenTestTags
import com.android.festivar.ui.components.states.EmptyStateTestTags
import com.android.festivar.ui.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** A pin is drawn by Google Maps, so no UI test sees it: the pin has its own tests. */
@RunWith(AndroidJUnit4::class)
class EventMapContentTest {
  @get:Rule val composeTestRule = createComposeRule()

  private val loading = EventMapUIState(isLoading = true)
  private val loaded = EventMapUIState(isLoading = false, location = EPFL_LOCATION)
  private val nothingToShow = EventMapUIState(isLoading = false, location = null)

  private var backCalls = 0
  private val selected = mutableListOf<EventMapFilter>()
  private val opened = mutableListOf<String>()

  private fun show(state: EventMapUIState) {
    composeTestRule.setContent {
      AppTheme {
        EventMapContent(
            state,
            onBack = { backCalls++ },
            onRetry = {},
            onSelectFilter = { selected += it },
            onSelectTasks = {},
            onClearSelection = {},
            onOpenTask = { opened += it },
        )
      }
    }
  }

  private fun assertNotOnScreen(vararg tags: String) = tags.forEach {
    composeTestRule.onNodeWithTag(it).assertDoesNotExist()
  }

  private fun string(id: Int): String =
      InstrumentationRegistry.getInstrumentation().targetContext.getString(id)

  /** Breaks if the map or its back button is not on screen for an event with a location. */
  @Test
  fun withALocation_showsTheMapAndTheBackButton() {
    show(loaded)

    composeTestRule.onNodeWithTag(FestivarMapTestTags.MAP).assertIsDisplayed()
    composeTestRule.onNodeWithTag(FullScreenMapTestTags.BACK_BUTTON).assertIsDisplayed()
    assertNotOnScreen(MapStateScreenTestTags.LOADING, MapStateScreenTestTags.ERROR)
  }

  /** Breaks if the back button of the event map does not call the back callback, once. */
  @Test
  fun withALocation_backButtonCallsOnBackOnce() {
    show(loaded)

    composeTestRule.onNodeWithTag(FullScreenMapTestTags.BACK_BUTTON).performClick()

    assertEquals(1, backCalls)
  }

  /**
   * Breaks if the user faces a blank screen, a map of nowhere, or another title than the one of the
   * event map, while the event loads.
   */
  @Test
  fun whileLoading_showsTheSpinnerAndTheBackButtonOnly() {
    show(loading)

    composeTestRule.onNodeWithTag(MapStateScreenTestTags.LOADING).assertIsDisplayed()
    composeTestRule.onNodeWithTag(MapStateScreenTestTags.BACK_BUTTON).assertIsDisplayed()
    composeTestRule.onNodeWithText(string(R.string.event_map_title)).assertIsDisplayed()
    assertNotOnScreen(FestivarMapTestTags.MAP, MapStateScreenTestTags.ERROR)
  }

  /** Breaks if the back button of the loading screen does not call the back callback, once. */
  @Test
  fun whileLoading_backButtonCallsOnBackOnce() {
    show(loading)

    composeTestRule.onNodeWithTag(MapStateScreenTestTags.BACK_BUTTON).performClick()

    assertEquals(1, backCalls)
  }

  /**
   * Breaks if an event with nothing to show leaves the user without an explanation, or with another
   * title, message or hint than those of the event map, in that role.
   */
  @Test
  fun withNothingToShow_explainsAndOffersToRetry() {
    show(nothingToShow)

    composeTestRule.onNodeWithTag(MapStateScreenTestTags.ERROR).assertIsDisplayed()
    composeTestRule.onNodeWithTag(MapStateScreenTestTags.RETRY).assertIsDisplayed()
    composeTestRule.onNodeWithTag(MapStateScreenTestTags.BACK_BUTTON).assertIsDisplayed()
    composeTestRule.onNodeWithText(string(R.string.event_map_title)).assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(EmptyStateTestTags.TITLE)
        .assertTextEquals(string(R.string.map_error))
    composeTestRule.onNodeWithText(string(R.string.map_error_hint)).assertIsDisplayed()
    assertNotOnScreen(FestivarMapTestTags.MAP, MapStateScreenTestTags.LOADING)
  }

  private val chips =
      arrayOf(
          EventMapTestTags.CHIP_OPEN,
          EventMapTestTags.CHIP_MINE,
          EventMapTestTags.CHIP_ALL,
      )

  /** Two tasks on the map, one of them completed and assigned to the user. */
  private val withTasks =
      loaded.copy(
          tasks =
              listOf(
                  previewEventTasks[0],
                  previewEventTasks[1].copy(completed = true),
              ),
          canSeeTasks = true,
          myTaskIds = setOf(previewEventTasks[1].taskId),
      )

  /** Breaks if the chips are missing, or are not "Open", "My tasks" and "All" from the left. */
  @Test
  fun withTasksOnTheMap_showsTheChipsInOrder() {
    show(withTasks)

    val lefts = chips.map {
      composeTestRule.onNodeWithTag(it).assertIsDisplayed().getUnclippedBoundsInRoot().left
    }
    assertTrue(lefts[0] < lefts[1] && lefts[1] < lefts[2])
  }

  /** Breaks if a chip has another label, or the number of tasks of another chip. */
  @Test
  fun eachChipShowsItsNumberOfTasks() {
    show(withTasks.copy(tasks = withTasks.tasks + previewEventTasks[2]))

    composeTestRule
        .onNodeWithTag(EventMapTestTags.CHIP_OPEN)
        .assertTextEquals(string(R.string.event_map_chip_open), "2")
    composeTestRule
        .onNodeWithTag(EventMapTestTags.CHIP_MINE)
        .assertTextEquals(string(R.string.event_map_chip_mine), "1")
    composeTestRule
        .onNodeWithTag(EventMapTestTags.CHIP_ALL)
        .assertTextEquals(string(R.string.event_map_chip_all), "3")
  }

  /** Breaks if another chip than the one of the state looks selected. */
  @Test
  fun onlyTheChipOfTheFilterIsSelected() {
    show(withTasks.copy(filter = EventMapFilter.MINE))

    composeTestRule.onNodeWithTag(EventMapTestTags.CHIP_MINE).assertIsSelected()
    composeTestRule.onNodeWithTag(EventMapTestTags.CHIP_OPEN).assertIsNotSelected()
    composeTestRule.onNodeWithTag(EventMapTestTags.CHIP_ALL).assertIsNotSelected()
  }

  /** Breaks if tapping a chip does not ask for its filter. */
  @Test
  fun tappingAChipSelectsItsFilter() {
    show(withTasks)

    chips.forEach { composeTestRule.onNodeWithTag(it).performClick() }

    assertEquals(
        listOf(EventMapFilter.OPEN, EventMapFilter.MINE, EventMapFilter.ALL),
        selected,
    )
  }

  /** Breaks if the chips are shown when no task has a location. */
  @Test
  fun withNoTaskOnTheMap_showsNoChip() {
    show(withTasks.copy(tasks = withTasks.tasks.map { it.copy(location = null) }))

    assertNotOnScreen(*chips)
  }

  /** Breaks if a user who cannot see the tasks sees the chips, with their numbers. */
  @Test
  fun withoutThePermissionToSeeTasks_showsNoChip() {
    show(withTasks.copy(canSeeTasks = false))

    assertNotOnScreen(*chips)
  }

  /** Breaks if the map has a task sheet before any pin is selected. */
  @Test
  fun withNoSelectedPin_showsNoTaskSheet() {
    show(withTasks)

    assertNotOnScreen(FestivarSheetTestTags.SHEET)
  }

  /** Breaks if the sheet of the selected pin is missing, or "Open" does not report its task. */
  @Test
  fun withASelectedPin_showsItsTasksAndOpensThem() {
    show(withTasks.copy(selectedTaskIds = setOf(previewEventTasks[0].taskId)))

    composeTestRule.onNodeWithTag(FestivarSheetTestTags.SHEET).assertIsDisplayed()
    composeTestRule.onNodeWithTag(TaskSheetTestTags.OPEN_TASK).performClick()

    assertEquals(listOf(previewEventTasks[0].taskId), opened)
  }
}
