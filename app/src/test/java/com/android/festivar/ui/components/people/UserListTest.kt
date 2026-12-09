// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.components.people

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.android.festivar.R
import com.android.festivar.model.user.User
import com.android.festivar.ui.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class UserListTest {

  @get:Rule val composeTestRule = createComposeRule()

  private val sami = User("u0", name = "Sami", surname = "Kabbaj")
  private val lea = User("u1", name = "Léa", surname = "Martin", tasksAssigned = listOf("t1"))
  private val sara = User("u2", name = "Sara")
  private val users = listOf(sami, lea, sara)

  private fun categoryOf(user: User): String? =
      when (user) {
        sami -> "Organizer"
        lea -> "Volunteers"
        else -> null
      }

  private fun setList(
      users: List<User> = this.users,
      title: String? = null,
      subtitle: String? = null,
      categoryOf: ((User) -> String?)? = null,
      displayName: (User) -> String = ::defaultUserListName,
      supportingText: (User) -> String? = { null },
      tags: (User) -> List<UserTag> = { emptyList() },
      onUserClick: ((User) -> Unit)? = null,
  ) {
    composeTestRule.setContent {
      AppTheme {
        UserList(
            users = users,
            title = title,
            subtitle = subtitle,
            categoryOf = categoryOf,
            displayName = displayName,
            supportingText = supportingText,
            tags = tags,
            onUserClick = onUserClick,
        )
      }
    }
  }

  /** Breaks if the title, the subtitle or a category header with its count is not shown. */
  @Test
  fun showsTitleSubtitleAndCategoryHeaders() {
    setList(title = "Members", subtitle = "3 members", categoryOf = ::categoryOf)

    composeTestRule.onNodeWithTag(UserListTestTags.TITLE).assertIsDisplayed()
    composeTestRule.onNodeWithText("3 members").assertIsDisplayed()
    composeTestRule.onNodeWithText("ORGANIZER, 1").assertIsDisplayed()
    composeTestRule.onNodeWithText("VOLUNTEERS, 1").assertIsDisplayed()
    // The users without category are under the default label of the shared strings file.
    val unknown =
        InstrumentationRegistry.getInstrumentation()
            .targetContext
            .getString(R.string.user_list_uncategorized)
    composeTestRule.onNodeWithText("${unknown.uppercase()}, 1").assertIsDisplayed()
  }

  /**
   * Breaks if the list with its default values shows more than the names, or its rows can be
   * clicked.
   */
  @Test
  fun byDefaultShowsOnlyTheNames() {
    composeTestRule.setContent { AppTheme { UserList(users = users) } }

    composeTestRule.onNodeWithText("Sami Kabbaj").assertIsDisplayed()
    // A user without surname has no trailing space after its name.
    composeTestRule.onNodeWithText("Sara").assertIsDisplayed()
    composeTestRule.onNodeWithTag(UserListTestTags.TITLE).assertDoesNotExist()
    composeTestRule.onNodeWithTag(UserListTestTags.SUBTITLE).assertDoesNotExist()
    composeTestRule.onNodeWithTag(UserListTestTags.header("")).assertDoesNotExist()
    composeTestRule.onNodeWithTag(UserListTestTags.row(lea.uid)).assertHasNoClickAction()
  }

  /**
   * Breaks if `displayName` is ignored or applied to every user, or a user's supporting text or one
   * of their tags, up to the maximum, is not shown.
   */
  @Test
  fun showsTheNameSupportingTextAndTagsOfEachUser() {
    setList(
        displayName = { if (it == lea) "Léa Martin (you)" else defaultUserListName(it) },
        supportingText = { if (it == lea) "Volunteer · 1 task" else null },
        tags = {
          if (it == sami) List(MAX_TAGS_PER_USER) { i -> UserTag("Tag $i") } else emptyList()
        },
    )

    composeTestRule.onNodeWithText("Léa Martin (you)").assertIsDisplayed()
    composeTestRule.onNodeWithText("Sami Kabbaj").assertIsDisplayed()
    composeTestRule.onNodeWithText("Volunteer · 1 task").assertIsDisplayed()
    repeat(MAX_TAGS_PER_USER) { composeTestRule.onNodeWithText("Tag $it").assertIsDisplayed() }
  }

  /** Breaks if a user with more tags than the maximum is accepted. */
  @Test
  fun moreTagsThanTheMaximumThrows() {
    assertThrows(IllegalArgumentException::class.java) {
      setList(tags = { List(MAX_TAGS_PER_USER + 1) { i -> UserTag("Tag $i") } })
    }
  }

  /** Breaks if clicking a row does not give its user to onUserClick. */
  @Test
  fun clickingARowGivesItsUser() {
    val clicked = mutableListOf<User>()
    setList(onUserClick = { clicked += it })

    composeTestRule.onNodeWithTag(UserListTestTags.row(lea.uid)).performClick()

    assertEquals(listOf(lea), clicked)
  }

  /** Breaks if the list cannot scroll down to a user far below the screen. */
  @Test
  fun scrollsToTheLastUser() {
    setList(users = List(50) { User("u$it", name = "User $it") })

    composeTestRule
        .onNodeWithTag(UserListTestTags.LIST)
        .performScrollToNode(hasTestTag(UserListTestTags.row("u49")))
    composeTestRule.onNodeWithText("User 49").assertIsDisplayed()
  }

  /**
   * Breaks if the list ignores the given scroll state or modifier, or scrolling does not update the
   * state.
   */
  @Test
  fun listStartsAtTheGivenScrollStateAndUpdatesIt() {
    lateinit var listState: LazyListState
    composeTestRule.setContent {
      listState = rememberLazyListState(initialFirstVisibleItemIndex = 40)
      AppTheme {
        UserList(
            users = List(50) { User("u$it", name = "User $it") },
            modifier = Modifier.testTag("screenList"),
            listState = listState,
        )
      }
    }

    // Without title nor categories, item 40 is the 41st user: the first ones are not composed.
    assertEquals(40, listState.firstVisibleItemIndex)
    composeTestRule.onNodeWithText("User 40").assertIsDisplayed()
    composeTestRule.onNodeWithTag(UserListTestTags.row("u0")).assertDoesNotExist()
    // The modifier of the caller is applied to the list.
    composeTestRule
        .onNodeWithTag("screenList")
        .performScrollToNode(hasTestTag(UserListTestTags.row("u2")))
    composeTestRule.onNodeWithText("User 2").assertIsDisplayed()
    assertTrue(listState.firstVisibleItemIndex <= 2)
  }

  /**
   * Breaks if the sheet does not pass one of its options to the list, a custom last category
   * included.
   */
  @OptIn(ExperimentalMaterial3Api::class)
  @Test
  fun bottomSheetPassesEveryOptionToTheList() {
    composeTestRule.setContent {
      AppTheme {
        UserListBottomSheet(
            users = users,
            onDismissRequest = {},
            modifier = Modifier.testTag("sheet"),
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            listState = rememberLazyListState(),
            title = "Members",
            subtitle = "3 members",
            categoryOf = ::categoryOf,
            uncategorizedLabel = "Others",
            displayName = { if (it == sara) "Sara (you)" else defaultUserListName(it) },
            supportingText = { if (it == lea) "Volunteer · 1 task" else null },
            tags = { if (it == sami) listOf(UserTag("Organizer")) else emptyList() },
        )
      }
    }

    composeTestRule.onNodeWithTag("sheet").assertIsDisplayed()
    composeTestRule.onNodeWithText("Sara (you)").assertIsDisplayed()
    composeTestRule.onNodeWithText("Members").assertIsDisplayed()
    composeTestRule.onNodeWithText("3 members").assertIsDisplayed()
    composeTestRule.onNodeWithText("ORGANIZER, 1").assertIsDisplayed()
    composeTestRule.onNodeWithText("OTHERS, 1").assertIsDisplayed()
    composeTestRule.onNodeWithText("Volunteer · 1 task").assertIsDisplayed()
    composeTestRule.onNodeWithText("Organizer").assertIsDisplayed()
  }

  /**
   * Breaks if the sheet does not show the list, with a subtitle and no title, or does not forward
   * clicks.
   */
  @OptIn(ExperimentalMaterial3Api::class)
  @Test
  fun bottomSheetShowsTheListAndForwardsClicks() {
    val clicked = mutableListOf<User>()
    composeTestRule.setContent {
      AppTheme {
        UserListBottomSheet(
            users = users,
            onDismissRequest = {},
            subtitle = "3 members",
            onUserClick = { clicked += it },
        )
      }
    }

    composeTestRule.onNodeWithText("3 members").assertIsDisplayed()
    composeTestRule.onNodeWithTag(UserListTestTags.TITLE).assertDoesNotExist()
    composeTestRule.onNodeWithText("Léa Martin").performClick()
    assertEquals(listOf(lea), clicked)
  }

  /**
   * Breaks if back does not call onDismissRequest once, or the rows of the sheet can be clicked by
   * default.
   */
  @OptIn(ExperimentalMaterial3Api::class)
  @Test
  fun bottomSheetReportsItsDismissalOnBack() {
    var dismissals = 0
    composeTestRule.setContent {
      AppTheme { UserListBottomSheet(users = users, onDismissRequest = { dismissals++ }) }
    }

    composeTestRule.onNodeWithTag(UserListTestTags.row(lea.uid)).assertHasNoClickAction()
    Espresso.pressBack()
    composeTestRule.waitForIdle()
    assertEquals(1, dismissals)
  }
}
