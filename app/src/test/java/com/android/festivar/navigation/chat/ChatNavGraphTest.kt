// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.navigation.chat

import androidx.compose.material3.Text
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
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
import com.android.festivar.ui.chat.ChatFormTestTags
import com.android.festivar.ui.chat.ChatScreenTestTags
import com.android.festivar.ui.chat.details.ChatDetailsScreenTestTags
import com.android.festivar.ui.chat.mychats.MyChatsScreenTestTags
import com.android.festivar.ui.chat.overview.ChatsOverviewScreenTestTags
import com.android.festivar.ui.theme.AppTheme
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
                  currentUser = mockk<FirebaseUser> { every { uid } returns userId },
              ),
          eventsRepository = EventsRepositoryLocal(listOf(event)),
          chatRepository = ChatRepositoryLocal(),
      )

  private fun chatDataRepository(userId: String): DataRepositoryLocal {
    val chat =
        Chat(
            chatId = "chat-1",
            eventId = event.eventId,
            name = "Bar Crew",
            members = listOf(owner.uid, member.uid),
        )
    return DataRepositoryLocal(
        authRepository =
            FakeAuthRepository(
                currentUser = mockk<FirebaseUser> { every { uid } returns userId },
            ),
        eventsRepository = EventsRepositoryLocal(listOf(event)),
        chatRepository = ChatRepositoryLocal(listOf(chat)),
    )
  }

  /** A repository where [STAFF_ID], signed in, is a staff member of an event with its chat. */
  private fun staffDataRepository(): DataRepositoryLocal {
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
    return DataRepositoryLocal(
        FakeAuthRepository(currentUser = mockk<FirebaseUser> { every { uid } returns STAFF_ID }),
        eventsRepository = EventsRepositoryLocal(listOf(event)),
        chatRepository = ChatRepositoryLocal(listOf(Chat(chatId = EVENT_ID, eventId = EVENT_ID))),
    )
  }

  /** A repository where [owner], signed in, is the owner of an event with a custom chat. */
  private fun ownerDataRepository(): DataRepositoryLocal {
    val event =
        Event(
            eventId = EVENT_ID,
            ownerId = owner.uid,
            title = "Balelec",
            members = listOf(owner),
            chatIds = listOf(EVENT_ID, "chat-1"),
            roles = mapOf(owner.uid to Role.OWNER),
            startDate = ZonedDateTime.now().plusDays(1),
            endDate = ZonedDateTime.now().plusDays(2),
        )
    return DataRepositoryLocal(
        FakeAuthRepository(currentUser = mockk<FirebaseUser> { every { uid } returns owner.uid }),
        eventsRepository = EventsRepositoryLocal(listOf(event)),
        chatRepository =
            ChatRepositoryLocal(
                listOf(
                    Chat(chatId = EVENT_ID, eventId = EVENT_ID),
                    Chat(chatId = "chat-1", eventId = EVENT_ID, members = listOf(owner.uid)),
                ),
            ),
    )
  }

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
  }

  /**
   * Breaks if the event id or the signed-in user does not reach the overview, so its chat is
   * missing, or its back arrow does not leave the previous screen alone on the back stack.
   */
  @Test
  fun routeShowsTheChatsOfItsEventAndBackPopsIt() {
    val dataRepository = staffDataRepository()
    lateinit var navController: NavHostController
    composeTestRule.setContent {
      AppTheme {
        navController = rememberNavController()
        NavHost(navController = navController, startDestination = PREVIOUS_SCREEN) {
          composable(PREVIOUS_SCREEN) { Text(PREVIOUS_SCREEN) }
          chatGraph(navController, dataRepository)
        }
      }
    }
    composeTestRule.runOnUiThread { navController.navigate(AppScreens.chatsOverview(EVENT_ID)) }

    composeTestRule.onNodeWithTag(ChatsOverviewScreenTestTags.chatRow(EVENT_ID)).assertIsDisplayed()
    composeTestRule.onNodeWithTag(ChatsOverviewScreenTestTags.BACK_BUTTON).performClick()

    composeTestRule.runOnIdle {
      assertEquals(PREVIOUS_SCREEN, navController.currentDestination?.route)
      assertNull(navController.previousBackStackEntry)
    }
    composeTestRule.onNodeWithText(PREVIOUS_SCREEN).assertIsDisplayed()
  }

  /**
   * Breaks if the My chats route is not in the chat graph, does not pass the signed-in user, opens
   * the overview of another event, opens it twice on a double tap, or back from it does not return
   * to My chats or pops past it.
   */
  @Test
  fun myChatsOpensTheOverviewOfTheClickedEventOnceAndBackReturnsOnce() {
    val dataRepository = staffDataRepository()
    lateinit var navController: NavHostController
    composeTestRule.setContent {
      AppTheme {
        navController = rememberNavController()
        NavHost(navController = navController, startDestination = AppScreens.MyChats.name) {
          chatGraph(navController, dataRepository)
        }
      }
    }

    composeTestRule.onNodeWithTag(MyChatsScreenTestTags.chatRow(EVENT_ID)).assertIsDisplayed()
    composeTestRule.onNodeWithTag(MyChatsScreenTestTags.chatRow(EVENT_ID)).performTouchInput {
      click()
      click()
    }

    composeTestRule.waitForIdle()
    composeTestRule.runOnIdle {
      assertEquals(
          "${AppScreens.ChatsOverview.name}/{eventId}",
          navController.currentDestination?.route,
      )
      assertEquals(EVENT_ID, navController.currentBackStackEntry?.arguments?.getString("eventId"))
      assertEquals(
          AppScreens.MyChats.name,
          navController.previousBackStackEntry?.destination?.route,
      )
    }

    composeTestRule.onNodeWithTag(ChatsOverviewScreenTestTags.BACK_BUTTON).performTouchInput {
      click()
      click()
    }

    composeTestRule.waitForIdle()
    composeTestRule.runOnIdle {
      assertEquals(AppScreens.MyChats.name, navController.currentDestination?.route)
      assertNull(navController.previousBackStackEntry)
    }
    composeTestRule.onNodeWithTag(MyChatsScreenTestTags.TITLE).assertIsDisplayed()
  }

  /**
   * Breaks if clicking the details button on the chat screen does not open chat details and back
   * does not return.
   */
  @Test
  fun chatScreenOpensChatDetailsAndBackReturns() {
    val dataRepository = staffDataRepository()
    lateinit var navController: NavHostController
    composeTestRule.setContent {
      AppTheme {
        navController = rememberNavController()
        NavHost(navController = navController, startDestination = "start") {
          composable("start") {}
          chatGraph(navController, dataRepository)
        }
      }
    }
    composeTestRule.runOnIdle { navController.navigate(AppScreens.chat(EVENT_ID, EVENT_ID)) }

    composeTestRule.onNodeWithTag(ChatScreenTestTags.SCREEN).assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(ChatScreenTestTags.DETAILS_BUTTON)
        .assertIsDisplayed()
        .performClick()

    composeTestRule.onNodeWithTag(ChatDetailsScreenTestTags.TITLE).assertIsDisplayed()
    assertEquals(
        "${AppScreens.ChatDetails.name}/{eventId}/{chatId}",
        navController.currentBackStackEntry?.destination?.route,
    )

    composeTestRule.onNodeWithTag(ChatDetailsScreenTestTags.BACK_BUTTON).performClick()
    composeTestRule.waitForIdle()

    assertEquals(
        "${AppScreens.Chat.name}/{eventId}/{chatId}",
        navController.currentBackStackEntry?.destination?.route,
    )
  }

  /**
   * Breaks if clicking edit chat on chat details does not open edit chat and back does not return.
   */
  @Test
  fun chatDetailsOpensEditChatAndBackReturns() {
    val dataRepository = ownerDataRepository()
    lateinit var navController: NavHostController
    composeTestRule.setContent {
      AppTheme {
        navController = rememberNavController()
        NavHost(navController = navController, startDestination = "start") {
          composable("start") {}
          chatGraph(navController, dataRepository)
        }
      }
    }
    composeTestRule.runOnIdle { navController.navigate(AppScreens.chatDetails(EVENT_ID, "chat-1")) }

    composeTestRule.onNodeWithTag(ChatDetailsScreenTestTags.TITLE).assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(ChatDetailsScreenTestTags.MORE_BUTTON)
        .assertIsDisplayed()
        .performClick()
    composeTestRule
        .onNodeWithTag(ChatDetailsScreenTestTags.EDIT_CHAT)
        .assertIsDisplayed()
        .performClick()

    composeTestRule.onNodeWithTag(ChatFormTestTags.NAME_FIELD).assertIsDisplayed()
    assertEquals(
        "${AppScreens.EditChat.name}/{chatId}",
        navController.currentBackStackEntry?.destination?.route,
    )

    composeTestRule.onNodeWithTag(ChatFormTestTags.BACK_BUTTON).performClick()
    composeTestRule.waitForIdle()

    assertEquals(
        "${AppScreens.ChatDetails.name}/{eventId}/{chatId}",
        navController.currentBackStackEntry?.destination?.route,
    )
  }

  /**
   * Breaks if deleting a chat from chat details does not return to the event-specific chats
   * overview.
   */
  @Test
  fun chatDetailsDeletesChatAndReturnsToChatsOverview() {
    val dataRepository = ownerDataRepository()
    lateinit var navController: NavHostController
    composeTestRule.setContent {
      AppTheme {
        navController = rememberNavController()
        NavHost(
            navController = navController,
            startDestination = AppScreens.chatsOverview(EVENT_ID),
        ) {
          chatGraph(navController, dataRepository)
        }
      }
    }
    composeTestRule.waitUntil(timeoutMillis = 5_000) {
      composeTestRule
          .onAllNodesWithTag(ChatsOverviewScreenTestTags.CREATE_CHAT_FAB)
          .fetchSemanticsNodes()
          .isNotEmpty()
    }
    composeTestRule.runOnIdle { navController.navigate(AppScreens.chatDetails(EVENT_ID, "chat-1")) }
    composeTestRule.waitUntil(timeoutMillis = 5_000) {
      composeTestRule
          .onAllNodesWithTag(ChatDetailsScreenTestTags.TITLE)
          .fetchSemanticsNodes()
          .isNotEmpty()
    }
    composeTestRule.onNodeWithTag(ChatDetailsScreenTestTags.MORE_BUTTON).performClick()
    composeTestRule.waitUntil(timeoutMillis = 5_000) {
      composeTestRule
          .onAllNodesWithTag(ChatDetailsScreenTestTags.DELETE_CHAT)
          .fetchSemanticsNodes()
          .isNotEmpty()
    }
    composeTestRule.onNodeWithTag(ChatDetailsScreenTestTags.DELETE_CHAT).performClick()
    composeTestRule.waitUntil(timeoutMillis = 5_000) {
      composeTestRule
          .onAllNodesWithTag(ChatDetailsScreenTestTags.DELETE_CONFIRM_BUTTON)
          .fetchSemanticsNodes()
          .isNotEmpty()
    }
    composeTestRule.onNodeWithTag(ChatDetailsScreenTestTags.DELETE_CONFIRM_BUTTON).performClick()
    composeTestRule.waitForIdle()

    assertEquals(
        "${AppScreens.ChatsOverview.name}/{eventId}",
        navController.currentBackStackEntry?.destination?.route,
    )
    assertEquals(
        EVENT_ID,
        navController.currentBackStackEntry?.arguments?.getString("eventId"),
    )
  }

  /** Breaks if an authorized user cannot navigate to edit chat and back. */
  @Test
  fun editChatRouteDisplaysEditScreenAndBackReturnsToPreviousScreen() {
    lateinit var navController: NavHostController
    val dataRepo = chatDataRepository(owner.uid)
    composeTestRule.setContent {
      AppTheme {
        navController = rememberNavController()
        NavHost(navController, startDestination = "start") {
          composable("start") {}
          chatGraph(navController, dataRepo)
        }
      }
    }
    composeTestRule.runOnIdle { navController.navigate(AppScreens.editChat("chat-1")) }
    composeTestRule.onNodeWithTag(ChatFormTestTags.NAME_FIELD).assertIsDisplayed()
    assertEquals(
        "${AppScreens.EditChat.name}/{chatId}",
        navController.currentBackStackEntry?.destination?.route,
    )
    assertEquals(
        "chat-1",
        navController.currentBackStackEntry?.arguments?.getString("chatId"),
    )

    composeTestRule.onNodeWithTag(ChatFormTestTags.BACK_BUTTON).performClick()
    composeTestRule.waitForIdle()

    assertEquals(
        "start",
        navController.currentBackStackEntry?.destination?.route,
    )
  }

  /** Breaks if a member without edit permissions can remain on the edit-chat route. */
  @Test
  fun editChatRouteReturnsToPreviousScreenWithoutPermission() {
    lateinit var navController: NavHostController
    val dataRepo = chatDataRepository(member.uid)
    composeTestRule.setContent {
      AppTheme {
        navController = rememberNavController()
        NavHost(navController, startDestination = "start") {
          composable("start") {}
          chatGraph(navController, dataRepo)
        }
      }
    }
    composeTestRule.runOnIdle { navController.navigate(AppScreens.editChat("chat-1")) }
    composeTestRule.waitUntil(timeoutMillis = 5_000) {
      navController.currentBackStackEntry?.destination?.route == "start"
    }

    assertEquals("start", navController.currentBackStackEntry?.destination?.route)
  }

  /** Breaks if saving an edit on the edit-chat route does not pop back to the previous screen. */
  @Test
  fun editChatRoutePopsOnSavedChat() {
    lateinit var navController: NavHostController
    val dataRepo = chatDataRepository(owner.uid)
    composeTestRule.setContent {
      AppTheme {
        navController = rememberNavController()
        NavHost(navController, startDestination = "start") {
          composable("start") {}
          chatGraph(navController, dataRepo)
        }
      }
    }
    composeTestRule.runOnIdle { navController.navigate(AppScreens.editChat("chat-1")) }
    composeTestRule.onNodeWithTag(ChatFormTestTags.NAME_FIELD).assertIsDisplayed()
    composeTestRule.onNodeWithTag(ChatFormTestTags.SUBMIT).performClick()
    composeTestRule.waitForIdle()

    assertEquals(
        "start",
        navController.currentBackStackEntry?.destination?.route,
    )
  }
}
