---
co-authored-by: Claude Fable 5.2 <noreply@anthropic.com>
co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
tags: [festivar, navigation-and-app-shell]
area: Navigation and app shell
---
# Bottom bar

The bottom bar has four tabs: Events, My tasks, My chats and Profile. It is drawn once, by the root `Scaffold` in `FestivAR`, not by the screens. What it shows is not stored anywhere: it is computed on every recomposition from the current back stack entry by the pure function `bottomBarStateFor`. Taps are handled by `BottomBarNavigator`. The composable itself, `BottomNavigationBar`, and the enums `NavigationTab` and `NavigationSubScreen` live in `ui/components/layout` and belong to [[Shared components]].

## Tabs

`NavigationTab` has four entries. `BottomBarNavigator.startRoute` maps each one to its start route:

| Tab | Label (`strings.xml`) | Start route |
|---|---|---|
| `EVENTS` | `nav_events`, "Events" | `AppScreens.EventsOverview.name` |
| `MY_TASKS` | `nav_my_tasks`, "My tasks" | `AppScreens.MyTasks.name` |
| `MY_CHATS` | `nav_my_chats`, "My chats" | `AppScreens.MyChats.name` |
| `PROFILE` | `nav_profile`, "Profile" | `AppScreens.Profile.name` |

`NavigationSubScreen` names the screens that are shown "nested" under a tab: `EVENT_DETAILS`, `EVENT_TASKS`, `TASK_DETAILS`. When a sub-screen is set, the bar greys out the icon of the selected tab and shows a `primary` disc (ink in the light theme, lime in the dark one) with the sub-screen icon on top of it.

## State: `BottomBarState` and `bottomBarStateFor`

`BottomBarState(selectedTab: NavigationTab, subScreen: NavigationSubScreen? = null)` is what the bar shows for one destination.

`bottomBarStateFor(route: String?, from: String?): BottomBarState?` receives the route pattern of the current destination (as `NavDestination.route` gives it, for example `"TaskDetails/{taskId}?from={from}"`) and the value of the `from` argument. It keeps the part of the route before the first `/` and before the first `?`, looks up the `AppScreens` entry with that name, and returns:

| Destination | `selectedTab` | `subScreen` |
|---|---|---|
| `EventsOverview` | `EVENTS` | none |
| `EventDetails` | `EVENTS` | `EVENT_DETAILS` |
| `TaskOverview` | `EVENTS` | `EVENT_TASKS` |
| `TaskDetails` | `MY_TASKS` if `from == TaskOrigin.MY_TASKS.name`, otherwise `EVENTS` | `TASK_DETAILS` |
| `MyTasks` | `MY_TASKS` | none |
| `MyChats` | `MY_CHATS` | none |
| `Profile` | `PROFILE` | none |
| any other route, or `null` | returns `null` | |

`FestivAR` calls it like this:

```
val entry by navController.currentBackStackEntryAsState()
val bar = bottomBarStateFor(entry?.destination?.route, entry?.arguments?.getString("from"))
```

The `from` argument only exists on the `TaskDetails` route. `MyTasksNavigator.onOpenTask` passes `TaskOrigin.MY_TASKS`; `TaskOverviewNavigator.onOpenTask` uses the default `TaskOrigin.EVENT`. This is how the details of a task keep the tab they were opened from.

## When the bar is shown

The scaffold's `bottomBar` slot is `bar?.let { BottomNavigationBar(...) }`, so the bar is drawn exactly when `bottomBarStateFor` returns a non-null state: on `EventsOverview`, `EventDetails`, `TaskOverview`, `TaskDetails`, `MyTasks`, `MyChats` and `Profile`.

It is hidden on every other destination: `Login`, `SignUp`, `ForgotPassword`, `CreateEvent`, `EditEvent`, `JoinEvent`, `Ar`, `CreateTask`, `EditTask`, all four announcement routes and the three chat routes other than `MyChats` (`ChatsOverview`, `Chat`, `CreateChat`). So the chats overview opened from a row of My chats has no bar either; back returns to My chats.

The `NavHost` is padded with the scaffold's padding, so screens are laid out above the bar when it is shown.

## Tapping a tab: `BottomBarNavigator`

`FestivAR` remembers one `BottomBarNavigator(navController)` and passes `onTabSelected = { tab -> bottomBarNavigator.onTabSelected(tab, it) }`, where `it` is the current `BottomBarState`.

`onTabSelected(tab, current)` does this:

1. It computes the start route of `tab`.
2. If the tapped tab is the one already selected and a sub-screen is shown (`current?.selectedTab == tab && current.subScreen != null`), it calls `navController.popBackStack(route, inclusive = false)`. If that succeeds, the user is back on the start screen of the tab and the function returns.
3. Otherwise (a different tab, the selected tab on its start screen, or the pop found no such entry) it navigates to the start route with:
   - `popUpTo(AppScreens.EventsOverview.name) { saveState = true }`,
   - `launchSingleTop = true`,
   - `restoreState = true`.

Consequences of these options, as coded: `EventsOverview` stays at the bottom of the back stack, so system back from the My tasks, My chats or Profile start screen returns to the events overview. The state of the entries popped above `EventsOverview` is saved, and restored when the user comes back to that tab.

A case that follows from the pop in step 2: for task details opened from My tasks, tapping My tasks pops back to `MyTasks`. For task details opened from an event, tapping Events pops back to `EventsOverview`, past the event details and the task overview.

## Files

- `app/src/main/java/com/android/festivar/navigation/BottomBarState.kt`
- `app/src/main/java/com/android/festivar/navigation/BottomBarNavigator.kt`
- `app/src/main/java/com/android/festivar/navigation/AppScreens.kt` (`TaskOrigin`)
- `app/src/main/java/com/android/festivar/MainActivity.kt`
- `app/src/main/java/com/android/festivar/ui/components/layout/BottomNavigationBar.kt`

## Related

- [[Navigation and app shell]]
- [[Navigation graph]]
- [[App startup]]
- [[Shared components]]
- [[Events]]
- [[Tasks]]
- [[Profile and users]]
