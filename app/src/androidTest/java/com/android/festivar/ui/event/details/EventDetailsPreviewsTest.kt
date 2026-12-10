package com.android.festivar.ui.event.details

// Co-authored-by: Copilot App
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onChild
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.android.festivar.R
import com.android.festivar.ui.components.map.FestivarMapTestTags
import com.android.festivar.ui.components.map.MapCardTestTags
import com.android.festivar.ui.components.states.RefreshableListTestTags
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Renders the Event Details previews so that preview regressions are caught by instrumented tests.
 */
@RunWith(AndroidJUnit4::class)
class EventDetailsPreviewsTest {
  @get:Rule val composeTestRule = createComposeRule()

  /** Breaks if the preview of the map card stops showing the card, its map or its expand icon. */
  @Test
  fun eventLocationCardPreview_showsTheCardWithItsMap() {
    composeTestRule.setContent { EventLocationCardPreview() }

    composeTestRule.onNodeWithTag(MapCardTestTags.CARD).assertIsDisplayed()
    // The clickable card merges its children into itself
    composeTestRule
        .onNodeWithTag(FestivarMapTestTags.MAP, useUnmergedTree = true)
        .assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(MapCardTestTags.OPEN_MAP, useUnmergedTree = true)
        .assertIsDisplayed()
  }

  /**
   * Breaks if the preview loses the event's name, subtitle, description, See tasks button or
   * Announcements row.
   */
  @Test
  fun eventDetailsScreenPreview_showsEventInformation() {
    composeTestRule.setContent { EventDetailsScreenPreview() }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(EventDetailsScreenTestTags.EVENT_NAME).assertIsDisplayed()
    composeTestRule.onNodeWithText("Fête de l'Asso 2026").assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(EventDetailsScreenTestTags.SUBTITLE)
        .assertTextEquals("Fri 16 Oct, 10:00 to Sun 18 Oct, 18:00 · Parc de Vidy, Lausanne")
    composeTestRule.onNodeWithTag(EventDetailsScreenTestTags.DESCRIPTION).assertIsDisplayed()
    composeTestRule.onNodeWithTag(EventDetailsScreenTestTags.SEE_TASKS_BUTTON).assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(EventDetailsScreenTestTags.ANNOUNCEMENTS_ROW)
        .assertIsDisplayed()
        .assertTextEquals("Announcements")
  }

  /** Breaks if the screen preview stops showing the Members card with its whole team. */
  @Test
  fun eventDetailsScreenPreview_showsTheMembersCard() {
    composeTestRule.setContent { EventDetailsScreenPreview() }
    composeTestRule.waitForIdle()

    // The card sits at the bottom of the screen: scroll to it, as small screens hide it
    composeTestRule
        .onNodeWithTag(EventDetailsScreenTestTags.MEMBERS_CARD)
        .performScrollTo()
        .assertIsDisplayed()
    composeTestRule.onNodeWithText("12 members").assertIsDisplayed()
  }

  /** Breaks if the Members list preview stops opening the list with the owner's badge. */
  @Test
  fun membersListPreview_showsTheListWithTheOwnerBadge() {
    composeTestRule.setContent { EventDetailsMembersListPreview() }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(EventDetailsScreenTestTags.MEMBERS_SHEET).assertIsDisplayed()
    composeTestRule.onNodeWithText("Olivia Roy").assertIsDisplayed()
    composeTestRule.onNodeWithText("Owner").assertIsDisplayed()
  }

  /** Breaks if the owner preview stops showing the menu button. */
  @Test
  fun ownerEventDetailsPreview_showsMenuButton() {
    composeTestRule.setContent { OwnerEventDetailsPreview() }
    composeTestRule.waitForIdle()

    composeTestRule
        .onNodeWithTag(EventDetailsScreenTestTags.MORE_ACTIONS_BUTTON)
        .assertIsDisplayed()
  }

  /** Breaks if the closed event preview stops showing the Closed chip. */
  @Test
  fun closedEventPreview_showsClosedChip() {
    composeTestRule.setContent { ClosedEventPreview() }
    composeTestRule.waitForIdle()

    composeTestRule
        .onNodeWithTag(EventDetailsScreenTestTags.STATUS_CHIP)
        .onChild()
        .assertTextEquals("Closed")
  }

  /** Breaks if the fetch error preview does not show the error, or still shows the event. */
  @Test
  fun fetchErrorPreview_showsFetchError() {
    composeTestRule.setContent { FetchErrorPreview() }
    composeTestRule.waitForIdle()

    val errorMessage =
        InstrumentationRegistry.getInstrumentation()
            .targetContext
            .getString(R.string.event_details_fetch_error)
    composeTestRule
        .onNodeWithTag(RefreshableListTestTags.ERROR_MESSAGE)
        .assertIsDisplayed()
        .assertTextEquals(errorMessage)
    assertTrue(
        composeTestRule
            .onAllNodesWithTag(EventDetailsScreenTestTags.EVENT_NAME)
            .fetchSemanticsNodes()
            .isEmpty()
    )
    assertTrue(
        composeTestRule
            .onAllNodesWithTag(EventDetailsScreenTestTags.SEE_TASKS_BUTTON)
            .fetchSemanticsNodes()
            .isEmpty()
    )
  }
}
