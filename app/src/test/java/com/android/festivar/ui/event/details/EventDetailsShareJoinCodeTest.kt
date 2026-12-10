// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.event.details

import android.annotation.SuppressLint
import android.app.Application
import android.content.Intent
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.core.content.IntentCompat
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.festivar.model.event.Event
import com.android.festivar.model.event.joinCodeOf
import com.android.festivar.ui.event.MembersFixture
import com.android.festivar.ui.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf

@RunWith(AndroidJUnit4::class)
class EventDetailsShareJoinCodeTest {

  @get:Rule val composeTestRule = createComposeRule()

  private val application = ApplicationProvider.getApplicationContext<Application>()

  private val organizer = MembersFixture.organizer
  private val event = MembersFixture.eventOf(organizer, MembersFixture.lea)

  /** Shows [event] to its organizer. */
  @SuppressLint("ViewModelConstructorInComposable")
  private fun setContent(event: Event) {
    composeTestRule.setContent {
      AppTheme {
        EventDetailsScreen(
            viewModel =
                EventDetailsViewModel(
                    MembersFixture.dataRepositoryWith(event),
                    event.eventId,
                    organizer.uid,
                ),
            onBack = {},
            onTasksButtonClicked = {},
            onAnnouncementsClicked = {},
            onChatsClicked = {},
            onEditClicked = {},
        )
      }
    }
    composeTestRule.waitForIdle()
  }

  /** The plain text intent the chooser [intent] wraps. */
  private fun sentIntentOf(intent: Intent): Intent {
    val sent = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_INTENT, Intent::class.java)
    assertNotNull(sent)
    return sent!!
  }

  /** Breaks if the share intent is not a chooser, so the user cannot pick the app to send with. */
  @Test
  fun shareIntentIsAChooser() {
    val intent = shareJoinCodeIntent("Join with ABC123")

    assertEquals(Intent.ACTION_CHOOSER, intent.action)
  }

  /** Breaks if the shared intent does not send the given text as plain text. */
  @Test
  fun shareIntentSendsTheTextAsPlainText() {
    val sent = sentIntentOf(shareJoinCodeIntent("Join with ABC123"))

    assertEquals(Intent.ACTION_SEND, sent.action)
    assertEquals("text/plain", sent.type)
    assertEquals("Join with ABC123", sent.getStringExtra(Intent.EXTRA_TEXT))
  }

  /** Breaks if tapping the share button does not open the share sheet with the event's code. */
  @Test
  fun tappingShareOpensTheShareSheetWithTheJoinCode() {
    setContent(event)
    shadowOf(application).clearNextStartedActivities()

    composeTestRule
        .onNodeWithTag(EventDetailsScreenTestTags.JOIN_CODE_SHARE_BUTTON)
        .performScrollTo()
        .performClick()

    val opened = shadowOf(application).nextStartedActivity
    assertNotNull(opened)
    assertEquals(Intent.ACTION_CHOOSER, opened.action)
    assertEquals(
        "Join this event on FestivAR with the code ${joinCodeOf(event)}",
        sentIntentOf(opened).getStringExtra(Intent.EXTRA_TEXT),
    )
  }
}
