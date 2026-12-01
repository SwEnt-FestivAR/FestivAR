// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
package com.android.festivar.navigation.chat

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.festivar.model.authentication.FakeAuthRepository
import com.android.festivar.model.chat.ChatRepositoryLocal
import com.android.festivar.model.datarepository.DataRepositoryLocal
import com.android.festivar.model.event.Event
import com.android.festivar.model.event.EventsRepositoryLocal
import com.android.festivar.model.user.User
import com.android.festivar.navigation.AppScreens
import com.android.festivar.ui.chat.ChatFormTestTags
import com.android.festivar.ui.chat.overview.ChatsOverviewScreenTestTags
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
class ChatNavGraphTest {
  @get:Rule val composeTestRule = createComposeRule()

  private val owner = User("owner-1", name = "Marie", surname = "Daron")
  private val member = User("member-1", name = "Noah", surname = "Favre")
  private val event =
      Event(
          eventId = "event-1",
          ownerId = owner.uid,
          title = "Fête de l'Asso",
          members = listOf(owner, member),
          startDate = ZonedDateTime.parse("2026-11-06T16:00:00+01:00"),
          endDate = ZonedDateTime.parse("2026-11-07T04:00:00+01:00"),
      )

  private fun dataRepository(userId: String) =
      DataRepositoryLocal(
          authRepository =
              FakeAuthRepository(
                  currentUser = mockk<FirebaseUser> { every { uid } returns userId }
              ),
          eventsRepository = EventsRepositoryLocal(listOf(event)),
          chatRepository = ChatRepositoryLocal(),
      )

  /** Breaks if an authorized user cannot navigate from chat overview to chat creation and back. */
  @Test
  fun overviewOpensCreateChatAndBackReturnsToOverview() {
    lateinit var navController: NavHostController
    composeTestRule.setContent {
      AppTheme {
        navController = rememberNavController()
        NavHost(navController, startDestination = "start") {
          composable("start") {}
          chatGraph(navController, dataRepository(owner.uid))
        }
      }
    }
    composeTestRule.runOnIdle { navController.navigate(AppScreens.chatsOverview(event.eventId)) }
    composeTestRule
        .onNodeWithTag(ChatsOverviewScreenTestTags.CREATE_CHAT_FAB)
        .assertIsDisplayed()
        .performClick()
    composeTestRule.onNodeWithTag(ChatFormTestTags.NAME_FIELD).assertIsDisplayed()
    assertEquals(
        "${AppScreens.CreateChat.name}/{eventId}",
        navController.currentBackStackEntry?.destination?.route,
    )
    assertEquals(
        event.eventId,
        navController.currentBackStackEntry?.arguments?.getString("eventId"),
    )

    composeTestRule.onNodeWithTag(ChatFormTestTags.BACK_BUTTON).performClick()
    composeTestRule.waitForIdle()

    assertEquals(
        "${AppScreens.ChatsOverview.name}/{eventId}",
        navController.currentBackStackEntry?.destination?.route,
    )
  }

  /** Breaks if a member without CAN_CREATE_CHAT can remain on the create-chat route. */
  @Test
  fun createChatRouteReturnsToPreviousScreenWithoutPermission() {
    lateinit var navController: NavHostController
    composeTestRule.setContent {
      AppTheme {
        navController = rememberNavController()
        NavHost(navController, startDestination = "start") {
          composable("start") {}
          chatGraph(navController, dataRepository(member.uid))
        }
      }
    }
    composeTestRule.runOnIdle { navController.navigate(AppScreens.createChat(event.eventId)) }
    composeTestRule.waitUntil(timeoutMillis = 5_000) {
      navController.currentBackStackEntry?.destination?.route == "start"
    }

    assertEquals("start", navController.currentBackStackEntry?.destination?.route)
    composeTestRule.onNodeWithTag(ChatFormTestTags.NAME_FIELD).assertDoesNotExist()
  }
}
