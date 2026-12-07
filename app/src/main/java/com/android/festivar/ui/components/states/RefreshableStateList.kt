// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.components.states

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.android.festivar.R
import com.android.festivar.ui.components.RetryButton
import com.android.festivar.ui.components.RetryButtonTestTags
import com.android.festivar.ui.theme.AppTheme

/** The space between the error line and the list, and by default between the items. */
private val DefaultSpacing = 16.dp
/** The space on both sides of the items and of the error line above them. */
private val SidePadding = 20.dp
/** The room below the last item, so that it can scroll above a floating button. */
private val FloatingButtonClearance = 88.dp
/** The space between an error message and its retry. */
private val RetrySpacing = 12.dp
/** The space on both sides of the error state. */
private val ErrorSidePadding = 24.dp

/** The item spacing of a list whose rows touch each other. */
val TouchingRowsSpacing = 0.dp

private val DefaultContentPadding =
    PaddingValues(start = SidePadding, end = SidePadding, bottom = FloatingButtonClearance)

object RefreshableListTestTags {
  const val PULL_TO_REFRESH = "refreshableListPullToRefresh"
  const val LOADING = "refreshableListLoading"
  const val ERROR_STATE = "refreshableListErrorState"
  const val ERROR_MESSAGE = "refreshableListErrorMessage"
  const val INLINE_ERROR = "refreshableListInlineError"
  // The list's Retry is the shared RetryButton, so it keeps that button's tag. Only one Retry is
  // shown at a time: the error state needs no items, the inline error needs some
  const val RETRY = RetryButtonTestTags.BUTTON
  const val FILTER_EMPTY = "refreshableListFilterEmpty"
}

/**
 * List that the user can pull down to refresh, showing the loading, error and empty states of its
 * items. Every state is in the list, so that the user can always pull it down to refresh.
 *
 * In order, it shows a spinner on the first load, an error state with a retry when nothing could be
 * loaded, the [emptyState] when there is no item at all, the [filterEmptyState] if there is one,
 * and the [content] otherwise. With items shown, a failed refresh keeps them and only adds an error
 * line with a retry above the list.
 *
 * A screen showing one page instead of a list puts it in the list with [page].
 *
 * @param isLoading Whether the items are being loaded.
 * @param hasNoItems Whether there is no item at all, whatever the filter.
 * @param errorMessage The error to show, worded by the screen; null if there is none.
 * @param onRefresh Called when the user pulls the list down or clicks on "Retry".
 * @param modifier The modifier of the error line and the list together.
 * @param filterEmptyState The state shown instead of the items when the selected filter shows none,
 *   e.g. a [FilterEmptyMessage]; null when it shows some, or when there is no filter. Ignored when
 *   [hasNoItems] is true.
 * @param emptyState The state shown when there is no item at all, filling the list.
 * @param listKey A new scroll state is used for each key, e.g. so that a new filter starts at the
 *   top.
 * @param listTestTag The test tag of the list, applied only when it shows items.
 * @param contentPadding The padding around the items. By default, the bottom leaves room for the
 *   last item to scroll above a floating button. The states without items keep only its start and
 *   end, so that they stay centered in the list.
 * @param itemSpacing The space between the items; [TouchingRowsSpacing] for rows that touch each
 *   other.
 * @param content The items of the list.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RefreshableStateList(
    isLoading: Boolean,
    hasNoItems: Boolean,
    errorMessage: String?,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    filterEmptyState: (@Composable LazyItemScope.() -> Unit)? = null,
    emptyState: @Composable () -> Unit = {},
    listKey: Any? = null,
    listTestTag: String? = null,
    contentPadding: PaddingValues = DefaultContentPadding,
    itemSpacing: Dp = DefaultSpacing,
    content: LazyListScope.() -> Unit,
) {
  Column(verticalArrangement = Arrangement.spacedBy(DefaultSpacing), modifier = modifier) {
    // With items shown, a failed refresh keeps them and only adds a line above them
    if (errorMessage != null && !hasNoItems) {
      InlineError(message = errorMessage, onRetry = onRefresh)
    }

    PullToRefreshBox(
        // With no items, the loading state below already shows a progress indicator
        isRefreshing = isLoading && !hasNoItems,
        onRefresh = onRefresh,
        modifier = Modifier.fillMaxSize().testTag(RefreshableListTestTags.PULL_TO_REFRESH),
    ) {
      val listState = key(listKey) { rememberLazyListState() }
      val showsItems = !hasNoItems && filterEmptyState == null
      val layoutDirection = LocalLayoutDirection.current
      // Only a list of items gets the tag: the loading, error and empty states are not a list for
      // the user
      LazyColumn(
          state = listState,
          verticalArrangement = Arrangement.spacedBy(itemSpacing),
          contentPadding =
              if (showsItems) contentPadding
              else
                  PaddingValues(
                      start = contentPadding.calculateStartPadding(layoutDirection),
                      end = contentPadding.calculateEndPadding(layoutDirection),
                  ),
          modifier =
              Modifier.fillMaxSize()
                  .then(
                      if (showsItems && listTestTag != null) Modifier.testTag(listTestTag)
                      else Modifier
                  ),
      ) {
        when {
          // Only on the first load: a later refresh keeps the current list instead of a spinner
          isLoading && hasNoItems ->
              item {
                CenteredState {
                  CircularProgressIndicator(
                      color = MaterialTheme.colorScheme.onSurface,
                      modifier = Modifier.testTag(RefreshableListTestTags.LOADING),
                  )
                }
              }
          errorMessage != null && hasNoItems ->
              item { ErrorState(message = errorMessage, onRetry = onRefresh) }
          hasNoItems -> item { CenteredState(emptyState) }
          filterEmptyState != null -> item { filterEmptyState() }
          else -> content()
        }
      }
    }
  }
}

/**
 * Adds the whole page of a screen as the only item of a [RefreshableStateList]. Nothing is added
 * while [value] is null, i.e. not loaded yet.
 *
 * The page is an item of the list, which scrolls it: it must not have its own vertical scroll,
 * which would crash with an infinite height.
 */
fun <T : Any> LazyListScope.page(value: T?, content: @Composable (T) -> Unit) {
  if (value != null) item { content(value) }
}

/** A state filling the list, with [content] in its middle. */
@Composable
private fun LazyItemScope.CenteredState(content: @Composable () -> Unit) {
  Box(contentAlignment = Alignment.Center, modifier = Modifier.fillParentMaxSize()) { content() }
}

/** The usual filter empty state: one line saying that the selected filter shows nothing. */
@Composable
fun FilterEmptyMessage(message: String) {
  Text(
      text = message,
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier.testTag(RefreshableListTestTags.FILTER_EMPTY),
  )
}

/**
 * The error in the theme's error colour, with a [com.android.festivar.ui.components.RetryButton]
 * beside it, shown above the items.
 */
@Composable
private fun InlineError(message: String, onRetry: () -> Unit) {
  Row(
      verticalAlignment = Alignment.CenterVertically,
      modifier =
          Modifier.fillMaxWidth()
              .padding(horizontal = SidePadding)
              .testTag(RefreshableListTestTags.INLINE_ERROR),
  ) {
    Text(
        text = message,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.error,
        modifier = Modifier.weight(1f),
    )
    Spacer(modifier = Modifier.width(RetrySpacing))
    RetryButton(onClick = onRetry, compact = true)
  }
}

/**
 * Error state shown instead of the empty state when nothing could be loaded, with a [RetryButton]
 * under the error.
 */
@Composable
private fun LazyItemScope.ErrorState(message: String, onRetry: () -> Unit) {
  Column(
      verticalArrangement = Arrangement.spacedBy(RetrySpacing, Alignment.CenterVertically),
      horizontalAlignment = Alignment.CenterHorizontally,
      modifier =
          Modifier.fillParentMaxSize()
              .padding(horizontal = ErrorSidePadding)
              .testTag(RefreshableListTestTags.ERROR_STATE),
  ) {
    Text(
        text = message,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.error,
        textAlign = TextAlign.Center,
        modifier = Modifier.testTag(RefreshableListTestTags.ERROR_MESSAGE),
    )
    RetryButton(onClick = onRetry)
  }
}

private const val PREVIEW_ERROR = "Failed to load: no connection"

/** The list in the state given by its arguments, with sample items and a sample empty state. */
@Composable
private fun SampleList(
    isLoading: Boolean = false,
    hasNoItems: Boolean = false,
    errorMessage: String? = null,
    filterEmptyState: (@Composable LazyItemScope.() -> Unit)? = null,
) {
  AppTheme {
    RefreshableStateList(
        isLoading = isLoading,
        hasNoItems = hasNoItems,
        errorMessage = errorMessage,
        onRefresh = {},
        filterEmptyState = filterEmptyState,
        emptyState = {
          EmptyState(
              icon = R.drawable.ic_forum,
              title = "No items yet",
              subtitle = "They will show here.",
          )
        },
    ) {
      items(listOf("First item", "Second item", "Third item")) { Text(text = it) }
    }
  }
}

@Preview(showBackground = true, widthDp = 412, heightDp = 600)
@Composable
internal fun RefreshableStateListLoadingPreview() {
  SampleList(isLoading = true, hasNoItems = true)
}

@Preview(showBackground = true, widthDp = 412, heightDp = 600)
@Composable
internal fun RefreshableStateListErrorPreview() {
  SampleList(hasNoItems = true, errorMessage = PREVIEW_ERROR)
}

@Preview(showBackground = true, widthDp = 412, heightDp = 600)
@Composable
internal fun RefreshableStateListEmptyPreview() {
  SampleList(hasNoItems = true)
}

@Preview(showBackground = true, widthDp = 412, heightDp = 600)
@Composable
internal fun RefreshableStateListFilterEmptyPreview() {
  SampleList(filterEmptyState = { FilterEmptyMessage("Nothing matches this filter.") })
}

@Preview(showBackground = true, widthDp = 412, heightDp = 600)
@Composable
internal fun RefreshableStateListItemsPreview() {
  SampleList()
}

/** A failed refresh: the items stay, under the error. */
@Preview(showBackground = true, widthDp = 412, heightDp = 600)
@Composable
internal fun RefreshableStateListPreview() {
  SampleList(errorMessage = PREVIEW_ERROR)
}
