// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.components.states

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasProgressBarRangeInfo
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.festivar.ui.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RefreshableStateListTest {
  @get:Rule val composeTestRule = createComposeRule()

  private companion object {
    const val LIST = "testList"
    const val EMPTY_STATE = "testEmptyState"
    const val FILTER_EMPTY_MESSAGE = "Nothing in this filter."
    const val ERROR = "Failed to load: Network down"
    /** Several screens high, so that its end can only be reached by scrolling. */
    val TALL_PAGE_HEIGHT = 3000.dp
    const val SWIPES_TO_THE_END = 6

    fun itemTag(item: String) = "item_$item"

    /** The filter empty state of the list if [isShown], null otherwise. */
    fun filterEmptyState(isShown: Boolean): (@Composable LazyItemScope.() -> Unit)? =
        if (isShown) {
          { FilterEmptyMessage(FILTER_EMPTY_MESSAGE) }
        } else null
  }

  /** The arguments of the list, which a test can change after the list is shown. */
  private class ListState(
      isLoading: Boolean = false,
      hasNoItems: Boolean = false,
      hasNoShownItems: Boolean = false,
      errorMessage: String? = null,
      listKey: Any? = null,
      items: List<String> = listOf("First", "Second"),
  ) {
    var isLoading by mutableStateOf(isLoading)
    var hasNoItems by mutableStateOf(hasNoItems)
    var hasNoShownItems by mutableStateOf(hasNoShownItems)
    var errorMessage by mutableStateOf(errorMessage)
    var listKey by mutableStateOf(listKey)
    var items by mutableStateOf(items)
    @Volatile var refreshes = 0
  }

  /**
   * Shows a [com.android.festivar.ui.components.states.RefreshableStateList] following [state],
   * each item being a tagged text.
   */
  private fun setContent(state: ListState): ListState {
    composeTestRule.setContent {
      AppTheme {
        RefreshableStateList(
            isLoading = state.isLoading,
            hasNoItems = state.hasNoItems,
            errorMessage = state.errorMessage,
            onRefresh = { state.refreshes++ },
            filterEmptyState = filterEmptyState(state.hasNoShownItems),
            emptyState = {
              Text(
                  text = "No items yet",
                  modifier = Modifier.testTag(EMPTY_STATE),
              )
            },
            listKey = state.listKey,
            listTestTag = LIST,
        ) {
          items(state.items) { Text(text = it, modifier = Modifier.testTag(itemTag(it))) }
        }
      }
    }
    return state
  }

  private fun assertDoesNotExist(vararg tags: String) {
    tags.forEach { composeTestRule.onNodeWithTag(it).assertDoesNotExist() }
  }

  /** The number of spinning progress indicators, the first-load one or the pull-to-refresh one. */
  private fun assertSpinners(count: Int) {
    composeTestRule
        .onAllNodes(hasProgressBarRangeInfo(ProgressBarRangeInfo.Indeterminate))
        .assertCountEquals(count)
  }

  /**
   * Breaks if the first load does not show a single centered spinner alone, or a refresh with items
   * hides them instead of spinning the pull indicator.
   */
  @Test
  fun loadingShowsTheSpinnerOnlyOnTheFirstLoad() {
    val state = setContent(ListState(isLoading = true, hasNoItems = true, hasNoShownItems = true))

    val spinner =
        composeTestRule
            .onNodeWithTag(RefreshableListTestTags.LOADING)
            .assertIsDisplayed()
            .getUnclippedBoundsInRoot()
    val listArea =
        composeTestRule
            .onNodeWithTag(RefreshableListTestTags.PULL_TO_REFRESH)
            .getUnclippedBoundsInRoot()
    assertEquals(
        ((listArea.top + listArea.bottom) / 2).value,
        ((spinner.top + spinner.bottom) / 2).value,
        1f,
    )
    // The pull-to-refresh indicator does not spin on top of the first-load spinner
    assertSpinners(1)
    assertDoesNotExist(
        EMPTY_STATE,
        RefreshableListTestTags.FILTER_EMPTY,
        RefreshableListTestTags.ERROR_STATE,
        LIST,
    )

    // Items are shown while a refresh is still running
    state.hasNoItems = false
    state.hasNoShownItems = false
    composeTestRule.onNodeWithTag(itemTag("First")).assertIsDisplayed()
    assertDoesNotExist(RefreshableListTestTags.LOADING)
    assertSpinners(1)

    state.isLoading = false
    composeTestRule.onNodeWithTag(itemTag("First")).assertIsDisplayed()
    assertSpinners(0)
  }

  /**
   * Breaks if an error without items does not show the error state with a retry, or one with items
   * hides them instead of showing the message above.
   */
  @Test
  fun errorShowsTheErrorStateOrAnInlineErrorAboveTheItems() {
    val state =
        setContent(ListState(hasNoItems = true, hasNoShownItems = true, errorMessage = ERROR))

    composeTestRule.onNodeWithTag(RefreshableListTestTags.ERROR_STATE).assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(RefreshableListTestTags.ERROR_MESSAGE)
        .assertIsDisplayed()
        .assertTextEquals(ERROR)
    assertDoesNotExist(RefreshableListTestTags.INLINE_ERROR, EMPTY_STATE, LIST)
    composeTestRule.onNodeWithTag(RefreshableListTestTags.RETRY).performClick()
    assertEquals(1, state.refreshes)

    // While retrying, the spinner replaces the error state, even if the error is still set
    state.isLoading = true
    composeTestRule.onNodeWithTag(RefreshableListTestTags.LOADING).assertIsDisplayed()
    assertDoesNotExist(RefreshableListTestTags.ERROR_STATE)

    // A failed refresh with items keeps them
    state.isLoading = false
    state.hasNoItems = false
    state.hasNoShownItems = false
    composeTestRule
        .onNode(
            hasTestTag(RefreshableListTestTags.INLINE_ERROR).and(hasAnyDescendant(hasText(ERROR))),
            useUnmergedTree = true,
        )
        .assertIsDisplayed()
    val inlineError =
        composeTestRule
            .onNodeWithTag(RefreshableListTestTags.INLINE_ERROR)
            .getUnclippedBoundsInRoot()
    val list = composeTestRule.onNodeWithTag(LIST).getUnclippedBoundsInRoot()
    assertTrue(inlineError.bottom <= list.top)
    composeTestRule.onNodeWithTag(itemTag("First")).assertIsDisplayed()
    assertDoesNotExist(RefreshableListTestTags.ERROR_STATE)
    composeTestRule.onNodeWithTag(RefreshableListTestTags.RETRY).performClick()
    assertEquals(2, state.refreshes)

    state.errorMessage = null
    assertDoesNotExist(RefreshableListTestTags.INLINE_ERROR, RefreshableListTestTags.RETRY)
  }

  /**
   * Breaks if no items do not show the empty state, an empty filter does not show its message, or a
   * state cannot be pulled to refresh.
   */
  @Test
  fun emptyAndFilterEmptyStatesCanBePulledToRefresh() {
    val state = setContent(ListState(hasNoItems = true, hasNoShownItems = true))
    val pullToRefresh = composeTestRule.onNodeWithTag(RefreshableListTestTags.PULL_TO_REFRESH)

    composeTestRule.onNodeWithTag(EMPTY_STATE).assertIsDisplayed()
    assertDoesNotExist(RefreshableListTestTags.FILTER_EMPTY, RefreshableListTestTags.LOADING, LIST)
    pullToRefresh.performTouchInput { swipeDown() }
    composeTestRule.waitUntil { state.refreshes == 1 }

    state.hasNoItems = false
    composeTestRule
        .onNodeWithTag(RefreshableListTestTags.FILTER_EMPTY)
        .assertIsDisplayed()
        .assertTextEquals(FILTER_EMPTY_MESSAGE)
    assertDoesNotExist(EMPTY_STATE, itemTag("First"), LIST)

    state.hasNoShownItems = false
    composeTestRule.onNodeWithTag(LIST).assertIsDisplayed()
    pullToRefresh.performTouchInput { swipeDown() }
    composeTestRule.waitUntil { state.refreshes == 2 }
  }

  /**
   * Breaks if the list is not lazy, loses its scroll while the key stays the same, or does not go
   * back to the top on a new key.
   */
  @Test
  fun lazyListKeepsItsScrollUntilANewListKey() {
    val items = (1..100).map { "Item $it" }
    val state = setContent(ListState(listKey = "a", items = items))
    val firstTag = itemTag(items.first())
    val lastTag = itemTag(items.last())

    composeTestRule.onNodeWithTag(lastTag, useUnmergedTree = true).assertDoesNotExist()
    composeTestRule.onNodeWithTag(LIST).performScrollToNode(hasTestTag(lastTag))
    composeTestRule.onNodeWithTag(lastTag).assertIsDisplayed()

    state.isLoading = true
    composeTestRule.onNodeWithTag(lastTag).assertIsDisplayed()

    state.listKey = "b"
    composeTestRule.onNodeWithTag(firstTag).assertIsDisplayed()
    composeTestRule.onNodeWithTag(lastTag).assertDoesNotExist()
  }

  /**
   * Breaks if the items ignore the content padding, or the states without items do not stay
   * centered with only its start and end.
   */
  @Test
  fun contentPaddingAppliesToTheItemsOnly() {
    var showsItems by mutableStateOf(true)
    composeTestRule.setContent {
      AppTheme {
        RefreshableStateList(
            isLoading = false,
            hasNoItems = !showsItems,
            errorMessage = null,
            onRefresh = {},
            filterEmptyState = filterEmptyState(!showsItems),
            emptyState = {
              Text(
                  text = "No items yet",
                  modifier = Modifier.testTag(EMPTY_STATE),
              )
            },
            listTestTag = LIST,
            contentPadding = PaddingValues(start = 40.dp, top = 30.dp, bottom = 200.dp),
        ) {
          items(listOf("First")) { Text(text = it, modifier = Modifier.testTag(itemTag(it))) }
        }
      }
    }

    val list = composeTestRule.onNodeWithTag(LIST).getUnclippedBoundsInRoot()
    val item = composeTestRule.onNodeWithTag(itemTag("First")).getUnclippedBoundsInRoot()
    assertEquals(40f, (item.left - list.left).value, 1f)
    assertEquals(30f, (item.top - list.top).value, 1f)

    showsItems = false
    val listArea =
        composeTestRule
            .onNodeWithTag(RefreshableListTestTags.PULL_TO_REFRESH)
            .getUnclippedBoundsInRoot()
    val emptyState = composeTestRule.onNodeWithTag(EMPTY_STATE).getUnclippedBoundsInRoot()
    assertEquals(
        ((listArea.left + 40.dp + listArea.right) / 2).value,
        ((emptyState.left + emptyState.right) / 2).value,
        1f,
    )
    assertEquals(
        ((listArea.top + listArea.bottom) / 2).value,
        ((emptyState.top + emptyState.bottom) / 2).value,
        1f,
    )
  }

  /** Breaks if the items stop following the given spacing, e.g. rows meant to touch drift apart. */
  @Test
  fun itemsFollowTheGivenSpacing() {
    composeTestRule.setContent {
      AppTheme {
        RefreshableStateList(
            isLoading = false,
            hasNoItems = false,
            errorMessage = null,
            onRefresh = {},
            itemSpacing = 0.dp,
        ) {
          items(listOf("First", "Second")) {
            Text(text = it, modifier = Modifier.testTag(itemTag(it)))
          }
        }
      }
    }

    val first = composeTestRule.onNodeWithTag(itemTag("First")).getUnclippedBoundsInRoot()
    val second = composeTestRule.onNodeWithTag(itemTag("Second")).getUnclippedBoundsInRoot()
    assertEquals(first.bottom.value, second.top.value, 1f)
  }

  /** Breaks if a page is drawn before it is loaded, or not drawn once it is. */
  @Test
  fun aPageIsDrawnOnlyOnceLoaded() {
    var value by mutableStateOf<String?>(null)
    composeTestRule.setContent {
      AppTheme {
        RefreshableStateList(
            // The list calls its content while the page is still null
            isLoading = false,
            hasNoItems = false,
            errorMessage = null,
            onRefresh = {},
        ) {
          page(value) { Text(text = it, modifier = Modifier.testTag(itemTag(it))) }
        }
      }
    }

    assertDoesNotExist(itemTag("Page"))

    value = "Page"
    composeTestRule.onNodeWithTag(itemTag("Page")).assertIsDisplayed()
  }

  /** Breaks if a page taller than the list cannot be scrolled to its end. */
  @Test
  fun aTallPageScrolls() {
    composeTestRule.setContent {
      AppTheme {
        RefreshableStateList(
            isLoading = false,
            hasNoItems = false,
            errorMessage = null,
            onRefresh = {},
        ) {
          page("Page") {
            Column {
              Text(text = it)
              Spacer(modifier = Modifier.height(TALL_PAGE_HEIGHT))
              Text(text = "End", modifier = Modifier.testTag(itemTag("End")))
            }
          }
        }
      }
    }

    repeat(SWIPES_TO_THE_END) {
      composeTestRule.onNodeWithTag(RefreshableListTestTags.PULL_TO_REFRESH).performTouchInput {
        swipeUp()
      }
    }

    composeTestRule.onNodeWithTag(itemTag("End")).assertIsDisplayed()
  }
}
