---
co-authored-by: Claude Fable 5.2 <noreply@anthropic.com>
co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
tags: [festivar, shared-components]
area: Shared components
---
# State components

The `ui/components/states` package holds the components that show the state of a screen or of a filter: the full-screen `EmptyState`, the dashed `EmptyStateCard`, the `FilterChip`, the `InfoNote` with its `InfoNoteButton`, and the `NoticeSnackbar`. The pull-to-refresh list that combines loading, error and empty states, `RefreshableStateList`, is in the same package and has its own note: [[Refreshable state list]]. None of the components here keeps state.

## EmptyState

- A full-width column, centred horizontally and vertically, with 24dp of horizontal padding and 12dp between its items: a 56dp icon in `onSurface`, the `title` in `headlineSmall` (centred), the `subtitle` in `bodyMedium` and `onSurfaceVariant` (centred), and, when `actions` is not null, an 8dp spacer followed by a full-width `Row` holding the actions 12dp apart.
- The actions are drawn by the caller in a `RowScope`, so buttons can share the width with `Modifier.weight`.
- Parameters:
  - `@DrawableRes icon: Int`: the drawable shown above the title.
  - `title: String`: the headline, e.g. "No events yet".
  - `subtitle: String`: the explanation below the title.
  - `modifier: Modifier = Modifier`: applied to the whole state.
  - `actions: (@Composable RowScope.() -> Unit)? = null`: the buttons below the texts; none if `null`.
- Test tags: `EmptyStateTestTags.TITLE = "emptyStateTitle"` on the title.
- Used in: `ui/announcement/feed/AnnouncementFeedScreen.kt` ([[Announcements]]), `ui/chat/overview/ChatsOverviewScreen.kt` ([[Chat]]), `ui/event/overview/EventsOverviewScreen.kt` ([[Events]]).

## EmptyStateCard

- A row on `surfaceContainerLow`, clipped to the theme's `large` shape, with a dashed outline in `outlineVariant` (dashes of 6dp, gaps of 4dp; drawn 2dp thick so that the 1dp inside the clip shows). Inside: a column with `title` (`titleSmall`, `onSurface`) and `subtitle` (`bodySmall`, `onSurfaceVariant`), then a 52dp high button with `actionLabel` (`labelLarge`) in `secondaryContainer` / `onSecondaryContainer`. Tapping the button calls `onAction`.
- It takes the size of its `modifier`; by default it is as tall as its content.
- Parameters:
  - `title: String`: what is missing, e.g. "Not on the map yet".
  - `subtitle: String`: why it is worth adding.
  - `actionLabel: String`: the label of the button, e.g. "Pin it".
  - `onAction: () -> Unit`: called when the button is tapped.
  - `modifier: Modifier = Modifier`: applied to the card, before its test tag.
- Test tags: `EmptyStateCardTestTags`: `CARD = "empty_state_card"`, `TITLE = "empty_state_card_title"`, `SUBTITLE = "empty_state_card_subtitle"`, `ACTION = "empty_state_card_action"`.
- Used in: `ui/task/details/TaskDetailsScreen.kt` ([[Task details]]) and `ui/event/details/EventDetailsScreen.kt` ([[Event details]]), to invite a member who can edit a task or an event without a location to place it.

## FilterChip

- A 32dp high pill (`CircleShape`) with 12dp of horizontal padding. Selected: filled with `secondaryContainer`, text in `onSecondaryContainer`, no border. Not selected: transparent with a 1dp `outline` border, text in `onSurface`.
- When `count` is not null, the number is shown after the label, 6dp away, in semi-bold `labelMedium` (`onSecondaryContainer` when selected, `onSurfaceVariant` otherwise).
- Tapping the chip calls `onClick`; the chip does not change `selected` itself. A disabled chip is drawn at 0.38 alpha and ignores taps.
- Its semantics carry the `selected` state.
- This is the app's own `FilterChip` in `com.android.festivar.ui.components.states`, not Material's `androidx.compose.material3.FilterChip`.
- Parameters:
  - `label: String`: the text of the chip.
  - `selected: Boolean`: whether the chip is drawn as selected.
  - `onClick: () -> Unit`: called when the chip is tapped.
  - `modifier: Modifier = Modifier`: applied to the chip.
  - `enabled: Boolean = true`: whether the chip can be tapped.
  - `count: Int? = null`: the number shown after the label.
- Test tags: none; callers pass one through `modifier`.
- Used in: `ui/announcement/feed/AnnouncementFeedScreen.kt` ([[Announcements]]); `ui/event/overview/EventsOverviewScreen.kt` ([[Events]]); `ui/task/mytasks/MyTasksScreen.kt`, `ui/task/overview/TaskOverviewScreen.kt` ([[Tasks]]); and `FestivarChipSelector` in [[Form components]].

## InfoNote

- A full-width column with 8dp between its items: a card (`surfaceContainerLow`, theme `medium` shape) holding a 20dp outlined info icon and `message` in `bodySmall`, both in `onSurfaceVariant`; then the optional `action` composable under the card.
- Parameters:
  - `message: String`: the text of the note.
  - `modifier: Modifier = Modifier`: applied to the column.
  - `action: (@Composable () -> Unit)? = null`: content shown under the card; the caller decides what it looks like.
- Test tags: none.
- Used in: `ui/voicenote/VoiceNoteNotices.kt` ([[Voice notes and audio]]).

## InfoNoteButton

- The button meant to be passed as the `action` of an `InfoNote`: a full-width, 52dp high `OutlinedButton` with the theme's `medium` shape, a 1dp `outline` border and its text in `onSurface`.
- Parameters: `text: String`, `onClick: () -> Unit`, `modifier: Modifier = Modifier`.
- Test tags: none.
- Used in: `ui/voicenote/VoiceNoteNotices.kt` ([[Voice notes and audio]]).

## NoticeSnackbar

- A full-width dark surface (`inverseSurface`, content in `inverseOnSurface`, theme `medium` shape) showing a 20dp pennant icon (`R.drawable.ic_pennant`), `message` in `bodyMedium`, and a `TextButton` with `actionLabel` in `inversePrimary`.
- It is not a Material snackbar and does not go through a snackbar host: the caller places it in its layout and it stays visible as long as the caller composes it. There is no timeout and no dismiss gesture.
- It is a polite live region (`LiveRegionMode.Polite`), so a screen reader announces it when it appears.
- Parameters:
  - `message: String`: the text of the notice.
  - `actionLabel: String`: the text of the action button.
  - `onAction: () -> Unit`: called when the user taps the action button.
  - `modifier: Modifier = Modifier`: applied to the notice.
  - `actionModifier: Modifier = Modifier`: applied to the action button only, so that a screen can tag it.
- Test tags: none of its own.
- Used in: `ui/authentication/login/LoginScreen.kt`, `ui/authentication/signup/SignUpScreen.kt` ([[Authentication]]); `ui/chat/details/ChatDetailsScreen.kt` ([[Chat details]]); `ui/event/details/EventDetailsScreen.kt` ([[Events]]); `ui/profile/ProfileScreen.kt` ([[Profile and users]]); `ui/task/mytasks/MyTasksScreen.kt` ([[Tasks]]); `ui/voicenote/VoiceNoteNotices.kt` ([[Voice notes and audio]]).

## Files

- `app/src/main/java/com/android/festivar/ui/components/states/EmptyState.kt`: `EmptyStateTestTags`, `EmptyState`, one preview.
- `app/src/main/java/com/android/festivar/ui/components/states/EmptyStateCard.kt`: `EmptyStateCardTestTags`, `EmptyStateCard`, one preview.
- `app/src/main/java/com/android/festivar/ui/components/states/FilterChip.kt`: `FilterChip`, a private preview.
- `app/src/main/java/com/android/festivar/ui/components/states/InfoNote.kt`: `InfoNote`, `InfoNoteButton`, one preview (uses `R.string.info_note_sample_message` and `R.string.action_open_settings`).
- `app/src/main/java/com/android/festivar/ui/components/states/NoticeSnackbar.kt`: `NoticeSnackbar`, one preview (uses `R.string.notice_snackbar_sample_message`).
- `app/src/main/java/com/android/festivar/ui/components/states/RefreshableStateList.kt`: see [[Refreshable state list]].

## Related

- [[Shared components]]
- [[Refreshable state list]] (takes an `EmptyState` as its `emptyState` slot in the screens that use it)
- [[Form components]] (`FestivarChipSelector` is a row of `FilterChip`s)
- [[Status pill and retry button]]
