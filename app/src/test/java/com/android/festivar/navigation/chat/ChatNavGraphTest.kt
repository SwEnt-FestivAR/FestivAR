// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.navigation.chat

import androidx.compose.material3.Text
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.festivar.model.authentication.FakeAuthRepository
import com.android.festivar.model.chat.Chat
import com.android.festivar.model.chat.ChatRepositoryLocal
import com.android.festivar.model.datarepository.DataRepositoryLocal
import com.android.festivar.model.event.Event
import com.android.festivar.model.event.EventsRepositoryLocal
import com.android.festivar.model.event.role.Role
import com.android.festivar.model.user.User
import com.android.festivar.navigation.AppScreens
import com.android.festivar.ui.chat.overview.ChatsOverviewScreenTestTags as Tags
import com.google.firebase.auth.FirebaseUser
import io.mockk.every
import io.mockk.mockk
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

private const val EVENT_ID = "e1"
private const val STAFF_ID = "staff"
private const val PREVIOUS_SCREEN = "previous screen"

/** Opens the chats overview route from another screen, as the event details do. */
@RunWith(AndroidJUnit4::class)
class ChatNavGraphTest {
  @get:Rule val composeTestRule = createComposeRule()

  /**
   * Breaks if the event id of the route or the signed-in user does not reach the view model (the
   * general chat of the event is then not shown, or the screen leaves at once), or if back does not
   * pop the route, e.g. by navigating to the previous screen instead.
   */
  @Test
  fun routeShowsTheChatsOfItsEventAndBackPopsIt() {
    val event =
        Event(
            eventId = EVENT_ID,
            ownerId = "owner",
            title = "Balelec",
            members = listOf(User("owner"), User(STAFF_ID)),
            roles = mapOf("owner" to Role.OWNER, STAFF_ID to Role.STAFF),
            startDate = ZonedDateTime.now().plusDays(1),
            endDate = ZonedDateTime.now().plusDays(2),
        )
    val dataRepository =
        DataRepositoryLocal(
            FakeAuthRepository(
                currentUser = mockk<FirebaseUser> { every { uid } returns STAFF_ID }
            ),
            eventsRepository = EventsRepositoryLocal(listOf(event)),
            chatRepository =
                ChatRepositoryLocal(listOf(Chat(chatId = EVENT_ID, eventId = EVENT_ID))),
        )
    lateinit var navController: NavHostController
    composeTestRule.setContent {
      navController = rememberNavController()
      NavHost(navController = navController, startDestination = PREVIOUS_SCREEN) {
        composable(PREVIOUS_SCREEN) { Text(PREVIOUS_SCREEN) }
        chatGraph(navController, dataRepository)
      }
    }
    composeTestRule.runOnUiThread { navController.navigate(AppScreens.chatsOverview(EVENT_ID)) }

    composeTestRule.onNodeWithTag(Tags.chatRow(EVENT_ID)).assertIsDisplayed()
    composeTestRule.onNodeWithTag(Tags.BACK_BUTTON).performClick()

    composeTestRule.runOnIdle {
      assertEquals(PREVIOUS_SCREEN, navController.currentDestination?.route)
      assertNull(navController.previousBackStackEntry)
    }
    composeTestRule.onNodeWithText(PREVIOUS_SCREEN).assertIsDisplayed()
  }
}
