// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.navigation.event

import androidx.compose.material3.Text
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.ViewModelProvider
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.festivar.model.authentication.FakeAuthRepository
import com.android.festivar.model.datarepository.DataRepositoryLocal
import com.android.festivar.model.event.Event
import com.android.festivar.model.event.EventsRepositoryLocal
import com.android.festivar.model.map.geometry.EPFL_LOCATION
import com.android.festivar.model.user.User
import com.android.festivar.navigation.AppScreens
import com.android.festivar.ui.components.states.EmptyStateCardTestTags
import com.android.festivar.ui.event.location.EventLocationScreenTestTags
import com.android.festivar.ui.event.location.EventLocationViewModel
import com.android.festivar.ui.theme.AppTheme
import com.google.firebase.auth.FirebaseUser
import io.mockk.every
import io.mockk.mockk
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class EventLocationRouteTest {
  @get:Rule val composeTestRule = createComposeRule()

  /** Opens [route] on "event-1", which has no location, as its owner, from a start screen. */
  private fun open(route: String, shownTag: String): NavHostController {
    val user = mockk<FirebaseUser>(relaxed = true) { every { uid } returns "owner-1" }
    val start = ZonedDateTime.now().plusDays(1)
    val event =
        Event(
            eventId = "event-1",
            ownerId = "owner-1",
            title = "Summer festival",
            members = listOf(User("owner-1")),
            startDate = start,
            endDate = start.plusDays(1),
        )
    val dataRepository =
        DataRepositoryLocal(
            FakeAuthRepository(user),
            eventsRepository = EventsRepositoryLocal(listOf(event)),
        )
    lateinit var navController: NavHostController
    composeTestRule.setContent {
      AppTheme {
        navController = rememberNavController()
        NavHost(navController, startDestination = "start") {
          composable("start") { Text("Start") }
          eventGraph(navController, dataRepository)
        }
      }
    }
    composeTestRule.runOnIdle { navController.navigate(route) }
    composeTestRule.waitUntil(timeoutMillis = 5_000) {
      composeTestRule.onAllNodesWithTag(shownTag).fetchSemanticsNodes().isNotEmpty()
    }
    return navController
  }

  private fun openRoute() =
      open(AppScreens.eventLocation("event-1"), EventLocationScreenTestTags.BACK)

  /**
   * Breaks if the position screen of an event has no route, does not load the event of the route
   * for the signed-in user, or its back button does not return to the previous screen.
   */
  @Test
  fun eventLocationRoute_showsTheMapOfTheEventAndBackReturns() {
    val navController = openRoute()

    composeTestRule.onNodeWithTag(EventLocationScreenTestTags.BACK).performClick()
    composeTestRule.waitForIdle()

    assertEquals("start", navController.currentBackStackEntry?.destination?.route)
  }

  /** Breaks if saving the place on the route does not return to the previous screen. */
  @Test
  fun eventLocationRoute_afterASaveReturns() {
    val navController = openRoute()
    // The map cannot be tapped here, so the place is chosen on the ViewModel of the route.
    val viewModel = composeTestRule.runOnIdle {
      ViewModelProvider(navController.currentBackStackEntry!!)
          .get("event-1:owner-1", EventLocationViewModel::class.java)
    }
    composeTestRule.waitUntil(timeoutMillis = 5_000) {
      viewModel.uiState.value.cameraCenter != null
    }
    composeTestRule.runOnIdle {
      viewModel.placeAt(EPFL_LOCATION)
      viewModel.rename("Stage")
    }

    composeTestRule.onNodeWithTag(EventLocationScreenTestTags.SAVE_POSITION).performClick()
    composeTestRule.waitForIdle()

    assertEquals("start", navController.currentBackStackEntry?.destination?.route)
  }

  /** Breaks if "Set position" on the event details does not open the position screen. */
  @Test
  fun setPositionOnTheDetails_opensThePositionScreenOfTheEvent() {
    val navController = open(AppScreens.eventDetails("event-1"), EmptyStateCardTestTags.ACTION)

    composeTestRule.onNodeWithTag(EmptyStateCardTestTags.ACTION).performScrollTo().performClick()
    composeTestRule.waitForIdle()

    val entry = navController.currentBackStackEntry
    assertEquals("EventLocation/{eventId}", entry?.destination?.route)
    assertEquals("event-1", entry?.arguments?.getString("eventId"))
  }
}
