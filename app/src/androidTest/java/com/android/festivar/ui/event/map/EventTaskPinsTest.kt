// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.event.map

import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.android.festivar.R
import com.android.festivar.model.map.geometry.EPFL_LOCATION
import com.android.festivar.ui.components.map.MapPinContent
import com.android.festivar.ui.components.map.MapPinKind
import com.android.festivar.ui.components.map.MapPinTestTags
import com.android.festivar.ui.theme.AppTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Google Maps draws the markers, so the image of a task marker is tested on its own. */
@RunWith(AndroidJUnit4::class)
class EventTaskPinsTest {
  @get:Rule val composeTestRule = createComposeRule()

  private fun pins(count: Int) = List(count) { EventTaskPin("task-$it", "Task $it", EPFL_LOCATION) }

  private fun show(pins: List<EventTaskPin>, showTitles: Boolean) {
    composeTestRule.setContent {
      AppTheme {
        MapPinContent(
            MapPinKind.TASK,
            taskPinLabel(pins, showTitles),
            Modifier.taskGroupTag(pins.size),
        )
      }
    }
  }

  private fun assertLabel(label: String) {
    composeTestRule
        .onNodeWithTag(MapPinTestTags.TITLE, useUnmergedTree = true)
        .assertTextEquals(label)
  }

  /** Breaks if a group is not tagged, or does not say how many tasks it stands for. */
  @Test
  fun aGroupOnTheFullMapIsLabelledWithItsCount() {
    show(pins(3), showTitles = true)

    composeTestRule.onNodeWithTag(EventMapTestTags.TASK_GROUP).assertIsDisplayed()
    assertLabel(
        InstrumentationRegistry.getInstrumentation()
            .targetContext
            .resources
            .getQuantityString(R.plurals.event_map_task_group, 3, 3)
    )
  }

  /** Breaks if a group has a label on the map card, or loses its tag there. */
  @Test
  fun aGroupOnTheMapCardHasNoLabel() {
    show(pins(2), showTitles = false)

    composeTestRule.onNodeWithTag(EventMapTestTags.TASK_GROUP).assertIsDisplayed()
    composeTestRule.onNodeWithTag(MapPinTestTags.TITLE, useUnmergedTree = true).assertDoesNotExist()
  }

  /** Breaks if a task alone has its title on the map card. */
  @Test
  fun aTaskAloneOnTheMapCardHasNoLabel() {
    show(pins(1), showTitles = false)

    composeTestRule.onNodeWithTag(MapPinTestTags.TITLE, useUnmergedTree = true).assertDoesNotExist()
  }

  /** Breaks if a task alone is taken for a group, or loses its title. */
  @Test
  fun aTaskAloneKeepsItsTitleAndIsNoGroup() {
    show(pins(1), showTitles = true)

    assertLabel("Task 0")
    composeTestRule.onNodeWithTag(EventMapTestTags.TASK_GROUP).assertDoesNotExist()
  }
}
