---
co-authored-by: Claude Fable 5.2 <noreply@anthropic.com>
tags: [festivar, shared-components]
area: Shared components
---
# Refreshable state list

`RefreshableStateList` (in `ui/components/states/RefreshableStateList.kt`) is the shared pull-to-refresh list of the overview screens. It wraps a `LazyColumn` in a Material 3 `PullToRefreshBox` and decides, from four inputs given by the screen, whether to show a spinner, an error with a retry, the screen's empty state, a "nothing for this filter" message, or the items. Every state is drawn as an item of the list, so the user can pull down to refresh in all of them. The component holds no data: the screen passes the flags and the error text.

## RefreshableStateList

### What it shows

The layout is a `Column` with 16dp between an optional inline error and the pull-to-refresh box, which fills the remaining space.

The list content is chosen by the first matching case:

| Order | Condition | Content |
|---|---|---|
| 1 | `isLoading && hasNoItems` | A `CircularProgressIndicator` in `onSurface`, centred in the list (`fillParentMaxSize`). This is the first load. |
| 2 | `errorMessage != null && hasNoItems` | The error state: `errorMessage` in `bodyMedium` and the `error` colour, centred, with a `RetryButton` under it. |
| 3 | `hasNoItems` | The caller's `emptyState()` centred in the list. |
| 4 | `hasNoShownItems` | `filterEmptyMessage` in `bodySmall` and `onSurfaceVariant`, at the top of the list. |
| 5 | otherwise | The caller's `content()` items, 16dp apart. |

Around that:

- Inline error: when `errorMessage != null && !hasNoItems`, a row is added above the list (20dp of horizontal padding) with the message in `bodyMedium` and the `error` colour and a `RetryButton` beside it. The items stay visible under it. The condition does not look at `hasNoShownItems`, so the inline error also appears above the filter-empty message.
- Pull-to-refresh indicator: `isRefreshing = isLoading && !hasNoItems`. On the first load only the centred spinner is shown; on a later refresh the current list stays and only the pull indicator is shown.
- Refresh: pulling the list down and tapping either Retry button both call `onRefresh`.
- Scroll state: `key(listKey) { rememberLazyListState() }`. A new `listKey` gives a new scroll state, so the list starts at the top again (for example after a new filter is selected).
- Padding: `contentPadding` is applied in full only when items are shown (`!hasNoItems && !hasNoShownItems`). In the other states only its start and end are kept, so the centred states are centred in the whole list.
- List test tag: `listTestTag` is applied to the `LazyColumn` only when items are shown and the tag is not null. The loading, error and empty states do not carry it.

### Parameters

- `isLoading: Boolean`: whether the items are being loaded.
- `hasNoItems: Boolean`: whether there is no item at all, whatever the filter.
- `hasNoShownItems: Boolean`: whether the selected filter shows no item. It is only reached when `hasNoItems` is false.
- `errorMessage: String?`: the error to show, already worded by the screen; `null` for none.
- `onRefresh: () -> Unit`: called when the user pulls the list down or taps "Retry".
- `filterEmptyMessage: String`: the text shown when the selected filter shows no item.
- `emptyState: @Composable () -> Unit`: the state shown when there is no item at all.
- `modifier: Modifier = Modifier`: applied to the column that holds the inline error and the list.
- `listKey: Any? = null`: a new scroll state is used for each key.
- `listTestTag: String? = null`: the test tag of the list, applied only when it shows items.
- `contentPadding: PaddingValues = PaddingValues(start = 20.dp, end = 20.dp, bottom = 88.dp)`: the padding around the items. The default bottom leaves room for the last item to scroll above a floating button.
- `content: LazyListScope.() -> Unit`: the items of the list.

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
| `FILTER_EMPTY` | `"refreshableListFilterEmpty"` | the filter-empty message |

`RETRY` is the tag of the shared `RetryButton` ([[Status pill and retry button]]). Only one Retry is shown at a time, because the error state needs `hasNoItems` and the inline error needs `!hasNoItems`.

### Where it is used

- `ui/announcement/feed/AnnouncementFeedScreen.kt` ([[Announcements]])
- `ui/chat/overview/ChatsOverviewScreen.kt` ([[Chat]])
- `ui/event/overview/EventsOverviewScreen.kt` ([[Events]])

All three also import `EmptyState` from [[State components]].

## Files

- `app/src/main/java/com/android/festivar/ui/components/states/RefreshableStateList.kt`: `RefreshableListTestTags`, `RefreshableStateList`, the private `InlineError` and `ErrorState`, one preview.

## Related

- [[Shared components]]
- [[State components]] (`EmptyState`, `FilterChip`)
- [[Status pill and retry button]] (`RetryButton`)
