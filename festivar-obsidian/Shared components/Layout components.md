---
co-authored-by: Claude Fable 5.2 <noreply@anthropic.com>
co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
tags: [festivar, shared-components]
area: Shared components
---
# Layout components

The `ui/components/layout` package holds the pieces that structure a screen rather than show data: the app's `BottomNavigationBar` with its tab and sub-screen enums, the `FixedBottomBar` that pins content above the system navigation bar, the `EditDeleteMenu` overflow menu, the `SectionLabel` and `Hairline` used between groups of rows, the `OrSeparator` of the sign-in screens, and the `floatingShadow` modifier of the floating buttons.

## BottomNavigationBar

- An 80dp high bar with rounded top corners (20dp), on the `surface` colour, with a 6dp shadow in `onSurface` at 6% and a 1dp hairline in `outlineVariant` drawn along its top edge and corners. It shows one item per `NavigationTab` entry, in enum order, each taking an equal share of the width.
- Each item is a column: a 96x40dp icon slot above the tab label (`labelMedium`). The whole column is the tap target, with the `Tab` role and a `selected` state.
- Selected tab on its start screen (`subScreen == null`): the icon is `onPrimary` on a 64x32dp pill in `primary`, and the label is semi-bold in `onSurface`. Other tabs: the icon and the label are `onSurfaceVariant`, with no pill, and the label is medium weight.
- Selected tab on a sub-screen (`subScreen` set): the label stays semi-bold; the tab icon is drawn at 20dp and 60% alpha on a 36dp `surfaceContainerHigh` disc, and a 40dp `primary` disc with a 3dp `surface` border and the sub-screen icon (22dp, `onPrimary`) overlaps its right side by 6dp. `subScreen` is applied only to the selected tab.
- Tapping any tab, selected or not, calls `onTabSelected(tab)`. The caller decides whether to open the tab or to go back to its start.
- Accessibility: the content description of an item is the tab label, or "tab label, sub-screen label" on a sub-screen (e.g. "Events, Event tasks").
- Parameters:
  - `selectedTab: NavigationTab`: the tab of the screen currently shown.
  - `onTabSelected: (NavigationTab) -> Unit`: called with the tab the user tapped.
  - `modifier: Modifier = Modifier`: applied to the bar.
  - `subScreen: NavigationSubScreen? = null`: the sub-screen of `selectedTab` currently shown, or `null` on the start screen of the tab.
- Test tags: `BottomNavigationBarTestTags`: `BOTTOM_NAVIGATION_BAR = "bottomNavigationBar"` on the bar; `getTestTagForTab(tab) = "navigationTab${tab.name}"` on each item (`navigationTabEVENTS`, `navigationTabMY_TASKS`, `navigationTabMY_CHATS`, `navigationTabPROFILE`); `getTestTagForSubScreen(subScreen) = "navigationSubScreen${subScreen.name}"` on the sub-screen disc.
- Used in: `MainActivity.kt`, as the `bottomBar` of the app's `Scaffold`, shown only when the bar state is not null ([[Navigation and app shell]]).

### NavigationTab

Enum of the top-level destinations: `label` is a string resource and `icon` a drawable.

| Value | Label | Icon |
|---|---|---|
| `EVENTS` | "Events" (`R.string.nav_events`) | `R.drawable.ic_event` |
| `MY_TASKS` | "My tasks" (`R.string.nav_my_tasks`) | `R.drawable.ic_pennant` |
| `MY_CHATS` | "My chats" (`R.string.nav_my_chats`) | `R.drawable.ic_forum` |
| `PROFILE` | "Profile" (`R.string.nav_profile`) | `R.drawable.ic_person` |

Used in: `navigation/BottomBarNavigator.kt` and `navigation/BottomBarState.kt` ([[Navigation and app shell]]).

### NavigationSubScreen

Enum of the screens reached from a tab that the bar shows as nested. `label` is read by accessibility services after the tab name; `icon` is drawn on the disc. The KDoc states that My chats and Profile have no sub-screen.

| Value | Label | Icon | KDoc |
|---|---|---|---|
| `EVENT_DETAILS` | "Event details" (`R.string.nav_event_details`) | `R.drawable.ic_info` | the details of an event, under Events |
| `EVENT_TASKS` | "Event tasks" (`R.string.nav_event_tasks`) | `R.drawable.ic_task_alt` | the task board of an event, under Events |
| `TASK_DETAILS` | "Task details" (`R.string.nav_task_details`) | `R.drawable.ic_task_details` | the details of a task, under Events or under My tasks |

Used in: `navigation/BottomBarState.kt` ([[Navigation and app shell]]).

## FixedBottomBar

- A full-width `Surface` in the `background` colour (the colour of the page) holding `content` in a `Column`. The column first leaves the space of `windowInsets` free, then pads 20dp on the sides, 8dp above and 24dp below, and stacks its items 8dp apart.
- It only draws the bar. The caller places it at the bottom of the screen, for example as the `bottomBar` of a `Scaffold`.
- Parameters:
  - `modifier: Modifier = Modifier`: applied to the surface.
  - `windowInsets: WindowInsets = WindowInsets.navigationBars`: the space kept free below the content.
  - `content: @Composable ColumnScope.() -> Unit`: the content of the bar.
- Test tags: none.
- Used in: `ui/ar/ArEntryScreen.kt` ([[Map and AR]]); `ui/task/details/TaskDetailsScreen.kt` ([[Tasks]]); `ui/voicenote/VoiceNoteNotices.kt`, `ui/voicenote/VoiceNoteRecordBar.kt`, `ui/voicenote/VoiceNoteSection.kt` ([[Voice notes and audio]]); and `FestivarDateRangePickerDialog` in [[Date and time components]].

## EditDeleteMenu

- An `IconButton` with the `MoreVert` icon that opens a Material 3 `DropdownMenu`. The menu has an edit item (the `Edit` icon and `editLabel`) and, only when `delete` is not null, a red item (`delete.icon`, the `Delete` icon by default, and `delete.label`, both in the `error` colour). The edit item is drawn only when `showEdit` is true.
- Whether the menu is open is kept in `remember` inside the component. Picking an item first closes the menu, then calls its callback. Tapping outside closes the menu.
- While the app is offline (`LocalIsOnline`), the red item is greyed out, does nothing and shows the message of its `DeleteMenuItem.offlineReason` under its label (`OfflineReason.DELETE` by default; Event details passes `OfflineReason.LEAVE` for "Leave event").
- With `enabled = false` the button stays composed but is greyed out and a tap does nothing; a menu that was open is closed and stays closed when `enabled` becomes true again (the open state is `remember`ed with `enabled` as key). Task details uses it while a load or a save runs, so the top bar keeps its layout.
- Parameters:
  - `moreActionsDescription: String`: content description of the button.
  - `moreActionsTag: String`: test tag of the button.
  - `editLabel: String`: text of the edit item.
  - `editTag: String`: test tag of the edit item.
  - `onEdit: () -> Unit`: called when the edit item is picked.
  - `delete: DeleteMenuItem? = null`: the red item, or `null` for a menu without one.
  - `showEdit: Boolean = true`: whether the edit item is drawn.
  - `enabled: Boolean = true`: `false` while the menu must not be used (button greyed out, open menu closed).
- `DeleteMenuItem` is a plain class: `label: String`, `testTag: String`, `icon: ImageVector = Icons.Filled.Delete`, `offlineReason: OfflineReason = OfflineReason.DELETE`, `onClick: () -> Unit`. The red item is a deletion by default, or another action that takes something away, with its own icon.
- Test tags: none of its own. All three tags are given by the caller (`moreActionsTag`, `editTag`, `delete.testTag`). The component takes no `modifier`.
- Used in: `ui/chat/details/ChatDetailsScreen.kt` ([[Chat details]]); `ui/event/details/EventDetailsScreen.kt` ([[Events]]) and `ui/task/details/TaskDetailsScreen.kt` ([[Tasks]]).

## SectionLabel

- A full-width text in `labelSmall` and `onSurfaceVariant`, with 16dp above and 8dp below. The text is always shown in capitals (`text.uppercase()`).
- Parameters: `text: String`, `modifier: Modifier = Modifier`.
- Test tags: none.
- Used in: `ui/announcement/details/AnnouncementDetailsScreen.kt`, `ui/announcement/feed/AnnouncementFeedScreen.kt` ([[Announcements]]); `ui/chat/overview/ChatsOverviewScreen.kt` ([[Chat]]); `ui/task/details/TaskDetailsScreen.kt`, `ui/task/mytasks/MyTasksScreen.kt`, `ui/task/overview/TaskOverviewScreen.kt` ([[Tasks]]); `ui/voicenote/VoiceNoteSection.kt` ([[Voice notes and audio]]); and, inside this area, `FestivarChipSelector` ([[Form components]]) and the category headers of `UserList` ([[People components]]).

## Hairline

- A full-width, 1dp high box in `outlineVariant`.
- Parameters: `modifier: Modifier = Modifier`.
- Test tags: none.
- Used in: `ui/announcement/feed/AnnouncementFeedScreen.kt` ([[Announcements]]); `ui/event/details/EventDetailsScreen.kt` ([[Events]]); `ui/task/mytasks/MyTasksScreen.kt`, `ui/task/overview/TaskOverviewScreen.kt` ([[Tasks]]); and under each row of `UserList` ([[People components]]).

## OrSeparator

- A full-width row: a 1dp `HorizontalDivider` in `outlineVariant`, the word "or" (`R.string.login_or`, defined in `strings_login.xml`) in `bodySmall` and `onSurfaceVariant` with 10dp on each side, then a second divider. The two dividers share the remaining width.
- Parameters: `modifier: Modifier = Modifier`.
- Test tags: none.
- Used in: `ui/authentication/login/LoginScreen.kt` ([[Authentication]]) and `ui/profile/ProfileAccountUpgrader.kt` ([[Profile and users]]).

## Modifier.floatingShadow

- An extension `fun Modifier.floatingShadow(color: Color, shape: Shape = CircleShape): Modifier` that draws a `dropShadow` of the given shape: radius 24dp, offset 8dp downwards, alpha 0.14, in `color`.
- The KDoc says it replaces the Material elevation of a floating button, and that the button must be given a zero elevation so that the two shadows do not add up. The modifier does not set that elevation itself.
- Parameters:
  - `color: Color`: the colour of the shadow (the theme's `onSurface` in the design, according to the KDoc).
  - `shape: Shape = CircleShape`: the shape of the button casting the shadow.
- Used in: `ui/announcement/feed/AnnouncementFeedScreen.kt` ([[Announcements]]); `ui/chat/overview/ChatsOverviewScreen.kt` ([[Chat]]); `ui/event/overview/EventsOverviewScreen.kt` ([[Events]]); `ui/task/overview/TaskOverviewScreen.kt` ([[Tasks]]).

## Files

- `app/src/main/java/com/android/festivar/ui/components/layout/BottomNavigationBar.kt`: `BottomNavigationBarTestTags`, `NavigationTab`, `NavigationSubScreen`, `BottomNavigationBar`, its private parts (`BarItem`, `RootIcon`, `NestedIcons`, `drawTopEdge`), three previews.
- `app/src/main/java/com/android/festivar/ui/components/layout/FixedBottomBar.kt`: `FixedBottomBar`, one preview.
- `app/src/main/java/com/android/festivar/ui/components/layout/EditDeleteMenu.kt`: `DeleteMenuItem`, `EditDeleteMenu`.
- `app/src/main/java/com/android/festivar/ui/components/layout/Sections.kt`: `SectionLabel`, `Hairline`.
- `app/src/main/java/com/android/festivar/ui/components/layout/OrSeparator.kt`: `OrSeparator`.
- `app/src/main/java/com/android/festivar/ui/components/layout/FloatingShadow.kt`: `Modifier.floatingShadow`.

## Related

- [[Shared components]]
- [[Navigation and app shell]] (owns the state that drives `BottomNavigationBar`)
- [[Form components]], [[People components]], [[Date and time components]] (users of `SectionLabel`, `Hairline` and `FixedBottomBar` inside this area)
