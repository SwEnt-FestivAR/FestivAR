// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.chat.details

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.text.TextLayoutInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.festivar.R
import com.android.festivar.model.authentication.FakeAuthRepository
import com.android.festivar.model.chat.Chat
import com.android.festivar.model.chat.ChatRepository
import com.android.festivar.model.chat.ChatRepositoryLocal
import com.android.festivar.model.datarepository.DataRepositoryLocal
import com.android.festivar.model.event.Event
import com.android.festivar.model.event.EventsRepositoryLocal
import com.android.festivar.model.event.role.Role
import com.android.festivar.model.user.User
import com.android.festivar.model.user.UsersRepositoryLocal
import com.android.festivar.ui.components.RetryButtonTestTags
import com.android.festivar.ui.components.offline.LocalIsOnline
import com.android.festivar.ui.components.people.UserListTestTags
import com.android.festivar.ui.components.states.EmptyStateTestTags
import com.android.festivar.ui.components.states.RefreshableListTestTags
import com.android.festivar.ui.theme.AppTheme
import java.time.ZoneOffset
import java.time.ZonedDateTime
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

// The header leaves too little of the default 320x470dp window for the third row.
@Config(qualifiers = "w360dp-h640dp")
@RunWith(AndroidJUnit4::class)
class ChatDetailsScreenTest {
  @get:Rule val composeTestRule = createComposeRule()

  private val tags = ChatDetailsScreenTestTags
  private val me = User("me", "Léa", "Martin")
  private val noah = User("noah", "Noah", "Favre")
  private val zed = User("zed", "Zed", "Gone")

  // The event title is set on purpose: a header name built from it would differ from the chat name.
  private val loaded =
      ChatDetailsUIState(
          chat = Chat("bar", "event-1", name = "Bar crew", members = listOf("me", "noah", "zed")),
          eventTitle = "Fête de l'Asso 2026",
          members =
              listOf(
                  ChatDetailsMember(noah, Role.TEAM_LEAD),
                  ChatDetailsMember(me, Role.ADMIN, isCurrentUser = true),
                  ChatDetailsMember(zed, null),
              ),
          isLoading = false,
      )
  private val editor = ChatDetailsPermissions(canEditChat = true, canDeleteChat = true)

  /** What the screen reports back through its callbacks. */
  private class Callbacks {
    var backs = 0
    val edited = mutableListOf<String>()
    var deletes = 0
    var refreshes = 0
    var errorsShown = 0
  }

  /** Shows [ChatDetailsContent] with the state held by the returned setter. */
  private fun setContent(
      initial: ChatDetailsUIState
  ): Pair<Callbacks, (ChatDetailsUIState) -> Unit> {
    val callbacks = Callbacks()
    var uiState by mutableStateOf(initial)
    composeTestRule.setContent {
      AppTheme {
        ChatDetailsContent(
            uiState = uiState,
            onBack = { callbacks.backs++ },
            onEditChat = { callbacks.edited += it },
            onDeleteChat = { callbacks.deletes++ },
            onRefresh = { callbacks.refreshes++ },
            onErrorShown = { callbacks.errorsShown++ },
        )
      }
    }
    return callbacks to { uiState = it }
  }

  private fun tap(tag: String) = composeTestRule.onNodeWithTag(tag).performClick()

  private fun assertTitle(text: String) =
      composeTestRule.onNodeWithTag(tags.TITLE).assertTextEquals(text)

  private fun assertAbsent(vararg tag: String) = tag.forEach {
    composeTestRule.onNodeWithTag(it).assertDoesNotExist()
  }

  private fun inRow(uid: String, text: String, substring: Boolean = false) =
      hasText(text, substring) and hasAnyAncestor(hasTestTag(UserListTestTags.row(uid)))

  private fun layoutInputOf(tag: String): TextLayoutInput {
    val results = mutableListOf<TextLayoutResult>()
    val node = composeTestRule.onNodeWithTag(tag).fetchSemanticsNode()
    node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(results)
    return results.single().layoutInput
  }

  private fun top(uid: String): Dp =
      composeTestRule.onNodeWithTag(UserListTestTags.row(uid)).getUnclippedBoundsInRoot().top

  /**
   * Breaks if the top bar shows the chat name again, the header shows the event title as the name
   * or omits it, "(you)" is on the wrong member or on none, the role line still carries "You", a
   * former member is given a role such as Staff, the count is not the number of members, members
   * are re-sorted (the state lists noah first), a menu is shown without the right, or back is not
   * wired.
   */
  @Test
  fun aLoadedChatShowsTheHeaderTheCountAndTheMembers() {
    val (callbacks, _) = setContent(loaded)

    assertTitle("Chat details")
    composeTestRule.onNodeWithTag(tags.CHAT_NAME).assertTextEquals("Bar crew")
    composeTestRule.onNodeWithTag(tags.EVENT_NAME).assertTextEquals("Fête de l'Asso 2026")
    composeTestRule.onNodeWithTag(tags.MEMBER_COUNT).assertTextEquals("3 members")
    assertTrue(top("noah") < top("me") && top("me") < top("zed"))
    composeTestRule.onNode(inRow("me", "Léa Martin (you)")).assertIsDisplayed()
    composeTestRule.onNode(inRow("me", "Admin")).assertIsDisplayed()
    composeTestRule.onNode(inRow("noah", "Noah Favre")).assertIsDisplayed()
    composeTestRule.onNode(inRow("noah", "Team lead")).assertIsDisplayed()
    composeTestRule.onNode(inRow("noah", "(you)", substring = true)).assertDoesNotExist()
    val roleOrYou =
        hasText("Team lead") or hasText("Admin", true) or hasText("Staff") or hasText("(you)", true)
    val zedRow = hasAnyAncestor(hasTestTag(UserListTestTags.row("zed")))
    composeTestRule.onNode(zedRow and roleOrYou).assertDoesNotExist()
    assertAbsent(
        tags.MORE_BUTTON,
        RefreshableListTestTags.LOADING,
        RefreshableListTestTags.ERROR_STATE,
        RefreshableListTestTags.INLINE_ERROR,
    )

    tap(tags.BACK_BUTTON)
    assertEquals(1, callbacks.backs)
  }

  /**
   * Breaks if the menu item deletes at once, "Keep it" deletes, or confirming does not call the
   * callback once and close the dialog; if Delete is offered from the right to edit instead of the
   * right to delete, the edit callback gets something else than the chat id, or the menu stays
   * usable during a deletion.
   */
  @Test
  fun theMenuFollowsThePermissionsDeleteAsksFirstAndEditGivesTheChatId() {
    val (callbacks, setState) = setContent(loaded.copy(permissions = editor))

    openDeleteDialog()
    composeTestRule.onNodeWithText("Delete Bar crew?").assertIsDisplayed()
    composeTestRule
        .onNodeWithText("Its messages go with it. This cannot be undone.")
        .assertIsDisplayed()
    assertEquals(0, callbacks.deletes)
    tap(tags.DELETE_DISMISS_BUTTON)
    assertAbsent(tags.DELETE_DIALOG)
    assertEquals(0, callbacks.deletes)
    openDeleteDialog()
    tap(tags.DELETE_CONFIRM_BUTTON)
    assertAbsent(tags.DELETE_DIALOG)
    assertEquals(1, callbacks.deletes)

    tap(tags.MORE_BUTTON)
    composeTestRule.onNodeWithTag(tags.EDIT_CHAT).assertTextEquals("Edit chat")
    composeTestRule.onNodeWithTag(tags.DELETE_CHAT).assertTextEquals("Delete chat")
    tap(tags.EDIT_CHAT)
    assertEquals(listOf("bar"), callbacks.edited)

    setState(loaded.copy(permissions = ChatDetailsPermissions(canEditChat = true)))
    tap(tags.MORE_BUTTON)
    composeTestRule.onNodeWithTag(tags.EDIT_CHAT).assertIsDisplayed()
    assertAbsent(tags.DELETE_CHAT)

    setState(loaded.copy(permissions = editor, isDeleting = true))
    assertAbsent(tags.MORE_BUTTON)
  }

  /**
   * Breaks if the title depends on the state, the header is drawn without a chat, nothing loaded
   * shows no spinner or a crash on the missing chat, the error is shown while loading or with a
   * menu, the notice is shown over the error screen, Retry is not wired to `onRefresh`, a refresh
   * replaces the chat, a failed reload replaces the chat by the full error, is shown as a snackbar
   * without Retry or its Retry is not wired, a failed deletion is shown as a load error with Retry
   * or shows nowhere, or Dismiss is not wired.
   */
  @Test
  fun loadingLoadErrorAndErrorsOverAShownChat() {
    val list = RefreshableListTestTags
    val (callbacks, setState) = setContent(ChatDetailsUIState())

    composeTestRule.onNodeWithTag(list.LOADING).assertIsDisplayed()
    assertTitle("Chat details")
    assertAbsent(UserListTestTags.LIST, list.ERROR_STATE, tags.CHAT_NAME)

    setState(ChatDetailsUIState(permissions = editor, isLoading = false, hasLoadError = true))
    composeTestRule.onNodeWithTag(list.ERROR_MESSAGE).assertTextEquals("Failed to load chat.")
    assertTitle("Chat details")
    assertAbsent(
        list.LOADING,
        list.INLINE_ERROR,
        tags.MORE_BUTTON,
        tags.ACTION_ERROR,
        tags.CHAT_NAME,
    )
    tap(list.RETRY)
    assertEquals(1, callbacks.refreshes)

    // A retry in progress after a failed load shows the spinner, not the error.
    setState(ChatDetailsUIState(hasLoadError = true))
    composeTestRule.onNodeWithTag(list.LOADING).assertIsDisplayed()
    assertAbsent(list.ERROR_STATE, list.RETRY)

    setState(loaded.copy(isLoading = true))
    composeTestRule.onNodeWithTag(tags.CHAT_NAME).assertTextEquals("Bar crew")
    composeTestRule.onNodeWithTag(tags.MEMBER_COUNT).assertIsDisplayed()
    assertAbsent(list.LOADING)

    // The error line is above the chat: only the header and the count are asserted, not the rows.
    setState(loaded.copy(hasLoadError = true))
    composeTestRule.onNodeWithTag(list.INLINE_ERROR).assertIsDisplayed()
    composeTestRule.onNodeWithText("Failed to load chat.").assertIsDisplayed()
    composeTestRule.onNodeWithTag(tags.CHAT_NAME).assertTextEquals("Bar crew")
    composeTestRule.onNodeWithTag(tags.MEMBER_COUNT).assertIsDisplayed()
    assertAbsent(list.ERROR_STATE, tags.ACTION_ERROR)
    tap(list.RETRY)
    assertEquals(2, callbacks.refreshes)

    setState(loaded.copy(errorMsg = R.string.chat_details_delete_failed))
    composeTestRule.onNodeWithTag(tags.ACTION_ERROR).assertIsDisplayed()
    composeTestRule
        .onNodeWithText("Unable to delete the chat. Please try again.")
        .assertIsDisplayed()
    composeTestRule.onNodeWithTag(tags.CHAT_NAME).assertTextEquals("Bar crew")
    composeTestRule.onNodeWithTag(tags.MEMBER_COUNT).assertIsDisplayed()
    assertAbsent(list.ERROR_STATE, list.INLINE_ERROR)
    tap(tags.ACTION_ERROR_DISMISS)
    assertEquals(1, callbacks.errorsShown)
  }

  /**
   * Breaks if load is never called (spinner for ever), Retry is wired to nothing, or the chat is
   * loaded on the first composition only so its name stays stale after "Edit chat", or the screen's
   * back arrow is not wired to `onBack`.
   */
  @Test
  fun theScreenLoadsRetriesAndReloadsWhenItComesBack() {
    val chats = FlakyChatRepository(listOf(bar), fails = true)
    val owner = TestLifecycleOwner()
    composeTestRule.runOnUiThread { owner.registry.currentState = Lifecycle.State.RESUMED }
    val callbacks = setScreen(chats, lifecycleOwner = owner)

    waitForTag(RetryButtonTestTags.BUTTON)
    chats.fails = false
    tap(RetryButtonTestTags.BUTTON)
    waitForChatName("Bar crew")
    composeTestRule.onNode(inRow("noah", "Noah Favre")).assertIsDisplayed()
    assertEquals(0, callbacks.backs)
    tap(tags.BACK_BUTTON)
    assertEquals(1, callbacks.backs)

    composeTestRule.runOnUiThread { owner.registry.currentState = Lifecycle.State.CREATED }
    runBlocking { chats.editChat("bar", bar.copy(name = "Bar team")) }
    composeTestRule.runOnUiThread { owner.registry.currentState = Lifecycle.State.RESUMED }
    waitForChatName("Bar team")
  }

  /**
   * Breaks if Chat details does not load the chat again when the connection comes back, or loads it
   * when it drops.
   */
  @Test
  fun theChatIsLoadedAgainWhenTheConnectionComesBack() {
    val chats = FlakyChatRepository(listOf(bar))
    val online = mutableStateOf(true)
    setScreen(chats, online = online)
    waitForChatName("Bar crew")
    assertEquals(1, chats.loads)

    online.value = false
    composeTestRule.waitForIdle()
    assertEquals(1, chats.loads)

    runBlocking { chats.editChat("bar", bar.copy(name = "Bar team")) }
    online.value = true
    waitForChatName("Bar team")
    assertEquals(2, chats.loads)
  }

  /**
   * Breaks if confirming does not reach the ViewModel, the screen leaves after a failed deletion,
   * Dismiss does not clear the notice, or a successful deletion does not call `onChatDeleted` (or
   * leaves through back instead).
   */
  @Test
  fun confirmingDeletesTheChatThenLeavesAndAFailureStays() {
    val chats = FlakyChatRepository(listOf(bar))
    val callbacks = setScreen(chats)
    waitForChatName("Bar crew")

    // The deletion reads the chat first, so it fails before anything is deleted.
    chats.fails = true
    deleteThroughTheMenu()
    waitForTag(tags.ACTION_ERROR)
    assertEquals(0, callbacks.deletes)
    tap(tags.ACTION_ERROR_DISMISS)
    assertAbsent(tags.ACTION_ERROR)

    chats.fails = false
    deleteThroughTheMenu()
    composeTestRule.waitUntil { callbacks.deletes > 0 }
    composeTestRule.waitForIdle()
    assertEquals(1, callbacks.deletes)
    assertEquals(0, callbacks.backs)
  }

  /**
   * Breaks if the effect that leaves is removed, so a user outside the chat stays on an empty
   * screen.
   */
  @Test
  fun aUserWhoMayNotSeeTheChatLeaves() {
    val callbacks = setScreen(ChatRepositoryLocal(listOf(bar)), userId = "stranger")

    composeTestRule.waitUntil { callbacks.backs > 0 }
    composeTestRule.waitForIdle()

    assertEquals(1, callbacks.backs)
  }

  /** Breaks if a chat that no longer exists shows a blank screen, or leaves no way back. */
  @Test
  fun aGoneChatSaysSoAndBackStillLeaves() {
    val (callbacks, _) = setContent(ChatDetailsUIState(isLoading = false, isGone = true))

    composeTestRule.onNodeWithTag(tags.GONE).assertIsDisplayed()
    composeTestRule.onNodeWithTag(EmptyStateTestTags.TITLE).assertTextEquals("Chat not found")
    composeTestRule
        .onNodeWithText("This chat no longer exists. It may have been deleted.")
        .assertIsDisplayed()

    tap(tags.BACK_BUTTON)
    assertEquals(1, callbacks.backs)
  }

  /**
   * Breaks if a very long chat name or event title can again push the members out of a rotated
   * screen, because the header no longer limits its lines or ellipsizes.
   */
  @Test
  fun theHeaderLimitsTheLinesOfTheChatNameAndTheEventTitle() {
    setContent(loaded)

    for ((tag, lines) in listOf(tags.CHAT_NAME to 2, tags.EVENT_NAME to 1)) {
      val input = layoutInputOf(tag)
      assertEquals(tag, lines, input.maxLines)
      assertEquals(tag, TextOverflow.Ellipsis, input.overflow)
    }
  }

  private val bar = Chat("bar", "event-1", name = "Bar crew", members = listOf("me", "noah"))

  private fun openDeleteDialog() {
    tap(tags.MORE_BUTTON)
    tap(tags.DELETE_CHAT)
  }

  private fun deleteThroughTheMenu() {
    openDeleteDialog()
    tap(tags.DELETE_CONFIRM_BUTTON)
  }

  private fun waitForTag(tag: String) = composeTestRule.waitUntil {
    composeTestRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
  }

  private fun waitForChatName(text: String) = composeTestRule.waitUntil {
    composeTestRule
        .onAllNodes(hasTestTag(tags.CHAT_NAME) and hasText(text))
        .fetchSemanticsNodes()
        .isNotEmpty()
  }

  /** Fails its fetch while [fails] is set, and counts the fetches. */
  private class FlakyChatRepository(
      chats: List<Chat>,
      @Volatile var fails: Boolean = false,
      private val local: ChatRepository = ChatRepositoryLocal(chats),
  ) : ChatRepository by local {
    /** How many times the chat was fetched. */
    @Volatile var loads = 0

    override suspend fun getChat(chatId: String): Chat {
      loads++
      check(!fails) { "fetch failed" }
      return local.getChat(chatId)
    }
  }

  /** A [LifecycleOwner] whose state the test moves itself. */
  private class TestLifecycleOwner : LifecycleOwner {
    val registry = LifecycleRegistry.createUnsafe(this)
    override val lifecycle: Lifecycle
      get() = registry
  }

  /**
   * Shows [ChatDetailsScreen] of a ViewModel reading [chats] as [userId], in an event where `me` is
   * an admin and `noah` a team lead, with [online] as the connectivity. `deletes` of the result
   * counts `onChatDeleted`. The ViewModel is built outside the composition, so that a change of
   * [online] does not build another one.
   */
  private fun setScreen(
      chats: ChatRepository,
      userId: String = "me",
      lifecycleOwner: LifecycleOwner? = null,
      online: State<Boolean> = mutableStateOf(true),
  ): Callbacks {
    val roles = mapOf("owner" to Role.OWNER, "me" to Role.ADMIN, "noah" to Role.TEAM_LEAD)
    val event =
        Event(
            "event-1",
            "owner",
            "Festival",
            members = roles.keys.map { User(it) },
            roles = roles,
            startDate = ZonedDateTime.of(2026, 10, 17, 8, 0, 0, 0, ZoneOffset.UTC),
            endDate = ZonedDateTime.of(2026, 10, 17, 18, 0, 0, 0, ZoneOffset.UTC),
            chatIds = listOf("event-1", "bar"),
        )
    val data =
        DataRepositoryLocal(
            FakeAuthRepository(),
            eventsRepository = EventsRepositoryLocal(listOf(event)),
            usersRepository = UsersRepositoryLocal(listOf(me, noah)),
            chatRepository = chats,
        )
    val viewModel = ChatDetailsViewModel("bar", data, userId)
    val callbacks = Callbacks()
    composeTestRule.setContent {
      CompositionLocalProvider(
          LocalLifecycleOwner provides (lifecycleOwner ?: LocalLifecycleOwner.current),
          LocalIsOnline provides online.value,
      ) {
        AppTheme {
          ChatDetailsScreen(
              viewModel = viewModel,
              onBack = { callbacks.backs++ },
              onEditChat = { callbacks.edited += it },
              onChatDeleted = { callbacks.deletes++ },
          )
        }
      }
    }
    return callbacks
  }
}
