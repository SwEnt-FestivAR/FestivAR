---
co-authored-by: Claude Fable 5.2 <noreply@anthropic.com>
co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
tags: [festivar, shared-components]
area: Shared components
---
# Status pill and retry button

These are the two files that sit directly in `ui/components` (package `com.android.festivar.ui.components`), outside any subfolder: the status pill used to label the state of an item, and the "Retry" button shown next to a failed load. Both are stateless: the caller gives the text or the callback and the component only draws.

## StatusPill

- Shows `label` on one line (`maxLines = 1`) in `labelMedium`, centred in a 24dp high pill (`CircleShape`) with 8dp of horizontal padding. It is not clickable and holds no state.
- The colours come from `style`, a `PillStyle`. Only `PillStyle.OUTLINED` adds a 1dp border in `outlineVariant`.
- Parameters:
  - `label: String`: the text of the pill.
  - `style: PillStyle`: the look, see below.
  - `modifier: Modifier = Modifier`: applied to the pill before its height.
- Test tags: none. A screen that needs one passes it through `modifier`.
- Used in: `ui/announcement/details/AnnouncementDetailsScreen.kt` and `ui/announcement/feed/AnnouncementFeedScreen.kt` ([[Announcements]]), `ui/event/details/EventDetailsScreen.kt` and `ui/event/details/RoleDisplay.kt` ([[Events]]), `ui/task/details/TaskDetailsScreen.kt` ([[Tasks]]).

## PillStyle

Enum that picks the container and content colours of a `StatusPill` from `MaterialTheme.colorScheme`. The example labels in the KDoc are only suggestions: each screen chooses the style for its own statuses.

| Value | Container | Content | KDoc example |
|---|---|---|---|
| `OUTLINED` | `surfaceContainerLowest`, plus a 1dp `outlineVariant` border | `onSurface` | "Closed" |
| `LIME` | `primaryContainer` | `onPrimaryContainer` | "7 tasks open" |
| `INK` | `secondaryContainer` | `onSecondaryContainer` | "Ongoing" |
| `MUTED` | `surfaceContainerHigh` | `onSurface` | "Open" |
| `AMBER` | `tertiaryContainer` | `onTertiaryContainer` | "Taken" |
| `ERROR` | `errorContainer` | `onErrorContainer` | "Urgent" |

Used in: `ui/announcement/AnnouncementPriorityUi.kt` ([[Announcements]]), `ui/event/details/EventDetailsScreen.kt` and `ui/event/details/RoleDisplay.kt` ([[Events]]), `ui/task/details/TaskDetailsScreen.kt` ([[Tasks]]).

The tag pill of the user list (`UserTagPill` in [[People components]]) draws the same 24dp pill itself and does not call `StatusPill`.

## RetryButton

- A filled Material `Button` with a 12dp rounded shape and the text "Retry" (`R.string.action_retry`). Tapping it calls `onClick`. It has no disabled or loading state.
- Parameters:
  - `onClick: () -> Unit`: called when the user taps the button.
  - `modifier: Modifier = Modifier`: applied to the button, before the test tag.
  - `compact: Boolean = false`: draws a smaller button, 32dp high with 12dp of horizontal padding instead of the default content padding. The colours, 12dp corners, text and test tag stay the same and it keeps the minimum touch target. Use it for a Retry beside an error message on one line; keep the default under a message.
- Test tags: `RetryButtonTestTags.BUTTON = "retryButton"`, set on the button itself. `RefreshableListTestTags.RETRY` in [[Refreshable state list]] is an alias of this value.
- Used in: `ui/announcement/edit/EditAnnouncementScreen.kt` ([[Announcements]]), `ui/chat/details/ChatDetailsScreen.kt` ([[Chat details]]) and inside `RefreshableStateList` ([[Refreshable state list]]), which puts the default button in its error state and the compact one in its inline error. Default button also on the profile screen, Edit task, Edit event and the chat form. Compact button also on the chat screen.

## Files

- `app/src/main/java/com/android/festivar/ui/components/StatusPill.kt`: `PillStyle`, `StatusPill`, a private preview.
- `app/src/main/java/com/android/festivar/ui/components/RetryButton.kt`: `RetryButtonTestTags`, `RetryButton`.

## Related

- [[Shared components]]
- [[Refreshable state list]]
- [[People components]]
- [[State components]]
