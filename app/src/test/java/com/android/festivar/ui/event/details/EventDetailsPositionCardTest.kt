// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.event.details

import android.annotation.SuppressLint
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.festivar.model.map.Location
import com.android.festivar.model.map.geometry.GeoPosition
import com.android.festivar.model.user.User
import com.android.festivar.ui.components.map.MapCardTestTags
import com.android.festivar.ui.components.states.EmptyStateCardTestTags
import com.android.festivar.ui.event.MembersFixture
import com.android.festivar.ui.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The invitation to place an event which is not on the map yet, on Robolectric. */
@RunWith(AndroidJUnit4::class)
class EventDetailsPositionCardTest {
  @get:Rule val composeTestRule = createComposeRule()

  private val organizer = MembersFixture.organizer
  private val event = MembersFixture.eventOf(organizer, MembersFixture.lea).copy(location = null)

  private var asked = 0

  /** Shows the event, with [location], to [user]. */
  @SuppressLint("ViewModelConstructorInComposable")
  private fun show(user: User = organizer, location: Location? = null) {
    val shown = event.copy(location = location)
    composeTestRule.setContent {
      AppTheme {
        EventDetailsScreen(
            viewModel =
                EventDetailsViewModel(
                    MembersFixture.dataRepositoryWith(shown),
                    shown.eventId,
                    user.uid,
                ),
            onBack = {},
            onTasksButtonClicked = {},
            onAnnouncementsClicked = {},
            onChatsClicked = {},
            onEditClicked = {},
            onSetPositionClicked = { asked++ },
        )
      }
    }
    composeTestRule.waitForIdle()
  }

  private fun card() = composeTestRule.onNodeWithTag(EmptyStateCardTestTags.CARD)

  /** Breaks if someone who may edit an event without a location is not invited to place it. */
  @Test
  fun invitation_isShownToAnEditorOfAnEventWithoutLocation() {
    show()

    card().performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag(MapCardTestTags.CARD).assertDoesNotExist()
  }

  /** Breaks if "Set position" does not ask, once, to place the event. */
  @Test
  fun setPosition_asksToPlaceTheEvent() {
    show()

    composeTestRule.onNodeWithTag(EmptyStateCardTestTags.ACTION).performScrollTo().performClick()

    composeTestRule.runOnIdle { assertEquals(1, asked) }
  }

  /** Breaks if a member who may not edit the event is invited to place it, or sees a map card. */
  @Test
  fun invitation_isHiddenFromSomeoneWhoMayNotEdit() {
    show(user = MembersFixture.lea)

    composeTestRule.onNodeWithTag(EventDetailsScreenTestTags.EVENT_NAME).assertIsDisplayed()
    card().assertDoesNotExist()
    composeTestRule.onNodeWithTag(MapCardTestTags.CARD).assertDoesNotExist()
  }

  /** Breaks if an event already on the map still shows the invitation. */
  @Test
  fun invitation_isHiddenWhenTheEventHasALocation() {
    show(location = Location("Vidy", GeoPosition(46.51, 6.59)))

    composeTestRule.onNodeWithTag(EventDetailsScreenTestTags.EVENT_NAME).assertIsDisplayed()
    card().assertDoesNotExist()
  }

  /** Breaks if the preview of an event without a location fails to compose or loses the card. */
  @Test
  fun preview_showsTheInvitation() {
    composeTestRule.setContent { EventDetailsNoLocationPreview() }

    card().performScrollTo().assertIsDisplayed()
  }
}
