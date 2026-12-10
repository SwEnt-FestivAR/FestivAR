// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.navigation.event

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.rememberNavController
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.festivar.model.ar.ArAvailability
import com.android.festivar.model.ar.ArSupport
import com.android.festivar.model.ar.ArSupportProvider
import com.android.festivar.model.authentication.FakeAuthRepository
import com.android.festivar.model.datarepository.DataRepositoryLocal
import com.android.festivar.model.event.Event
import com.android.festivar.model.event.EventsRepositoryLocal
import com.android.festivar.model.event.role.Role
import com.android.festivar.model.user.User
import com.android.festivar.navigation.AppScreens
import com.android.festivar.ui.ar.ArEntryTestTags
import com.android.festivar.ui.theme.AppTheme
import com.google.firebase.auth.FirebaseUser
import io.mockk.every
import io.mockk.mockk
import java.time.ZonedDateTime
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The AR destination refuses a user whose role does not let them see AR, however it is reached. */
@RunWith(AndroidJUnit4::class)
class ArRouteRoleTest {
  @get:Rule val composeTestRule = createComposeRule()

  /** The phone answers that it cannot do AR: had the role been let through, this would show. */
  @Before
  fun answerTheArCheck() {
    ArSupportProvider.override = ArSupport { ArAvailability.UNSUPPORTED }
  }

  @After
  fun forgetTheArCheck() {
    ArSupportProvider.override = null
  }

  /**
   * Opens the event details of an event owned by someone else, where "visitor-1" is a visitor, for
   * the signed-in [uid], then the AR destination of the event as a stale back stack or a link
   * would, and waits until it is left.
   */
  private fun openTheArRouteAs(uid: String): NavHostController {
    val eventId = "event-123"
    val start = ZonedDateTime.now().plusDays(1)
    val event =
        Event(
            eventId = eventId,
            ownerId = "owner-1",
            title = "Summer festival",
            members = listOf(User("owner-1"), User("visitor-1")),
            roles = mapOf("owner-1" to Role.OWNER, "visitor-1" to Role.VISITOR),
            startDate = start,
            endDate = start.plusDays(1),
        )
    val user = mockk<FirebaseUser> { every { this@mockk.uid } returns uid }
    val dataRepository =
        DataRepositoryLocal(
            authRepository = FakeAuthRepository(currentUser = user),
            eventsRepository = EventsRepositoryLocal(listOf(event)),
        )
    lateinit var navController: NavHostController
    composeTestRule.setContent {
      AppTheme {
        navController = rememberNavController()
        NavHost(navController, startDestination = AppScreens.eventDetails(eventId)) {
          eventGraph(navController, dataRepository)
        }
      }
    }
    composeTestRule.runOnIdle { navController.navigate(AppScreens.ar(eventId, event.title)) }
    composeTestRule.waitUntil(timeoutMillis = 5_000) {
      navController.currentBackStackEntry?.destination?.route?.startsWith(AppScreens.Ar.name) ==
          false
    }
    composeTestRule.onNodeWithTag(ArEntryTestTags.UNAVAILABLE_TITLE).assertDoesNotExist()
    return navController
  }

  /**
   * Breaks if the AR destination opens for a visitor of the event when it is reached without the
   * row of the details, or does not send them back to the event details.
   */
  @Test
  fun arRoute_sendsAVisitorBackToTheDetails() {
    val navController = openTheArRouteAs("visitor-1")

    assertEquals(
        "${AppScreens.EventDetails.name}/{eventId}",
        navController.currentBackStackEntry?.destination?.route,
    )
  }

  /**
   * Breaks if the AR destination opens for a signed-in user who is not a member of the event, or
   * crashes on them.
   */
  @Test
  fun arRoute_sendsANonMemberAway() {
    openTheArRouteAs("stranger-1")
  }
}
