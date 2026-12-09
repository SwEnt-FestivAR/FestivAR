---
co-authored-by: Claude Fable 5.2 <noreply@anthropic.com>
co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
tags: [festivar, shared-components]
area: Shared components
---
# Refreshable state list

`RefreshableStateList` (in `ui/components/states/RefreshableStateList.kt`) is the shared pull-to-refresh list of the overview screens. It wraps a `LazyColumn` in a Material 3 `PullToRefreshBox` and decides, from the inputs given by the screen, whether to show a spinner, an error with a retry, the screen's empty state, a "nothing for this filter" message, or the items. Every state is drawn as an item of the list, so the user can pull down to refresh in all of them. The component holds no data: the screen passes the flags and the error text.

## RefreshableStateList

### What it shows

The layout is a `Column` with 16dp between an optional inline error and the pull-to-refresh box, which fills the remaining space.

The list content is chosen by the first matching case:

| Order | Condition | Content |
|---|---|---|
| 1 | `isLoading && hasNoItems` | A `CircularProgressIndicator` in `onSurface`, centred in the list (`fillParentMaxSize`). This is the first load. |
| 2 | `errorMessage != null && hasNoItems` | The error state: `errorMessage` in `bodyMedium` and the `error` colour, centred, with a `RetryButton` under it. |
| 3 | `hasNoItems` | The caller's `emptyState()` centred in the list. |
| 4 | `filterEmptyState != null` | The caller's `filterEmptyState`, at the top of the list. |
| 5 | otherwise | The caller's `content()` items, `itemSpacing` apart. |

Around that:

- Inline error: when `errorMessage != null && !hasNoItems`, a row is added above the list (20dp of horizontal padding) with the message in `bodyMedium` and the `error` colour and a compact `RetryButton` beside it (the error state keeps the default one). The items stay visible under it. The condition does not look at `filterEmptyState`, so the inline error also appears above the filter empty state.
- Pull-to-refresh indicator: `isRefreshing = isLoading && !hasNoItems`. On the first load only the centred spinner is shown; on a later refresh the current list stays and only the pull indicator is shown.
- Refresh: pulling the list down and tapping either Retry button both call `onRefresh`.
- Scroll state: `key(listKey) { rememberLazyListState() }`. A new `listKey` gives a new scroll state, so the list starts at the top again (for example after a new filter is selected).
- Padding: `contentPadding` is applied in full only when items are shown (`!hasNoItems && filterEmptyState == null`). In the other states only its start and end are kept, so the centred states are centred in the whole list.
- List test tag: `listTestTag` is applied to the `LazyColumn` only when items are shown and the tag is not null. The loading, error and empty states do not carry it.

### Parameters

- `isLoading: Boolean`: whether the items are being loaded.
- `hasNoItems: Boolean`: whether there is no item at all, whatever the filter.
- `errorMessage: String?`: the error to show, already worded by the screen; `null` for none.
- `onRefresh: () -> Unit`: called when the user pulls the list down or taps "Retry".
- `modifier: Modifier = Modifier`: applied to the column that holds the inline error and the list.
- `filterEmptyState: (@Composable LazyItemScope.() -> Unit)? = null`: the state shown instead of the items when the selected filter shows none; `null` when it shows some or there is no filter. Ignored when `hasNoItems` is true.
- `emptyState: @Composable () -> Unit = {}`: the state shown when there is no item at all.
- `listKey: Any? = null`: a new scroll state is used for each key.
- `listTestTag: String? = null`: the test tag of the list, applied only when it shows items.
- `contentPadding: PaddingValues`, by default 20dp on both sides and 88dp at the bottom: the padding around the items. The default bottom leaves room for the last item to scroll above a floating button.
- `itemSpacing: Dp`, 16dp by default: the space between the items. `TouchingRowsSpacing` is for rows that touch each other.
- `content: LazyListScope.() -> Unit`: the items of the list.

### Helpers

- `LazyListScope.page(value, content)`: the whole page of a screen as the only item of the list; nothing while `value` is `null`. The list scrolls the page, so the page must not have its own vertical scroll.
- `FilterEmptyMessage(message)`: the usual filter empty state, one line in `bodySmall` and `onSurfaceVariant`.

### Test tags

`RefreshableListTestTags` (the object is named `RefreshableList...`, without "State"):

| Constant | Value | On |
|---|---|---|
| `PULL_TO_REFRESH` | `"refreshableListPullToRefresh"` | the `PullToRefreshBox` |
| `LOADING` | `"refreshableListLoading"` | the first-load spinner |
| `ERROR_STATE` | `"refreshableListErrorState"` | the full error state |
| `ERROR_MESSAGE` | `"refreshableListErrorMessage"` | the message inside the full error state |
| `INLINE_ERROR` | `"refreshableListInlineError"` | the error row above the items |
| `RETRY` | `RetryButtonTestTags.BUTTON` = `"retryButton"` | both Retry buttons |
| `FILTER_EMPTY` | `"refreshableListFilterEmpty"` | `FilterEmptyMessage` |

`RETRY` is the tag of the shared `RetryButton` ([[Status pill and retry button]]). Only one Retry is shown at a time, because the error state needs `hasNoItems` and the inline error needs `!hasNoItems`.

### Where it is used

- `ui/announcement/feed/AnnouncementFeedScreen.kt` ([[Announcements]])
- `ui/chat/details/ChatDetailsScreen.kt` ([[Chat details]]): its page is one item sized with `fillParentMaxSize`, because the page holds a `UserList` that scrolls itself.
- `ui/chat/overview/ChatsOverviewScreen.kt` ([[Chat]])
- `ui/event/details/EventDetailsScreen.kt` ([[Event details]]), with `page`
- `ui/event/overview/EventsOverviewScreen.kt` ([[Events]])
- `ui/task/overview/TaskOverviewScreen.kt` ([[Tasks overview]])

The announcement feed, the chats overview and the events overview use `EmptyState` from [[State components]] as their empty state; the task overview uses its own centred line. Chat details has no empty state, and Event details shows a single page, so it gives none.

## Files

- `app/src/main/java/com/android/festivar/ui/components/states/RefreshableStateList.kt`: `RefreshableListTestTags`, `RefreshableStateList`, `page`, `FilterEmptyMessage`, the private `CenteredState`, `InlineError` and `ErrorState`, one preview per state.

## Related

- [[Shared components]]
- [[State components]] (`EmptyState`, `FilterChip`)
- [[Status pill and retry button]] (`RetryButton`)
