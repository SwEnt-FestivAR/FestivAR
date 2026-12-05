---
co-authored-by: Claude Fable 5.2 <noreply@anthropic.com>
tags: [festivar, navigation-and-app-shell]
area: Navigation and app shell
---
# Navigation and app shell

The app shell is everything that surrounds the feature screens: the launcher activity `MainActivity`, the root composable `FestivAR` that builds the single `NavHost`, the route names in `AppScreens`, the sign-in gate `RequireSignedIn`, the bottom bar logic (`bottomBarStateFor`, `BottomBarNavigator`) and the Compose theme `AppTheme`. The app has one Compose activity with one flat navigation graph of 22 destinations; the settings screen is a second, View-based activity (`SettingsActivity`).

## Notes

- [[App startup]]: what `MainActivity` and `FestivAR` create, the start destination, the sign-in gate, the manifest and permissions.
- [[Navigation graph]]: every route with its arguments, its screen and who navigates to it, and how the feature graphs are registered.
- [[Bottom bar]]: the three tabs, how the selected tab is derived from the route, and when the bar is shown.
- [[Theme]]: colours, typography, dark mode.
- [[Leftover template files]]: `SecondActivity`, `SimpleData.kt`, `C.kt` and other unused shell code.

## How the pieces fit

1. `MainActivity.onCreate` installs the system splash screen, applies the saved theme and language, locks the orientation to portrait and sets `AppTheme { Surface { FestivAR() } }` as content.
2. `FestivAR` creates one `NavHostController` and one `DataRepository` (a `DataRepositoryFirebase`), and picks `EventsOverview` or `Login` as start destination.
3. Its `Scaffold` draws the `BottomNavigationBar` when `bottomBarStateFor` returns a state for the current route, and the `NavHost` as content.
4. The `NavHost` body calls six `NavGraphBuilder` extension functions, one per feature. Each registers its `composable` destinations directly in the root graph and receives the same `navController` and `dataRepository`.
5. Every destination outside authentication is wrapped in `RequireSignedIn`, which sends a signed-out user to `Login`.

## Files

- `app/src/main/java/com/android/festivar/MainActivity.kt`
- `app/src/main/java/com/android/festivar/SettingsActivity.kt`
- `app/src/main/java/com/android/festivar/SecondActivity.kt`
- `app/src/main/java/com/android/festivar/SimpleData.kt`
- `app/src/main/java/com/android/festivar/resources/C.kt`
- `app/src/main/java/com/android/festivar/navigation/AppScreens.kt`
- `app/src/main/java/com/android/festivar/navigation/BottomBarNavigator.kt`
- `app/src/main/java/com/android/festivar/navigation/BottomBarState.kt`
- `app/src/main/java/com/android/festivar/navigation/RequireSignedIn.kt`
- `app/src/main/java/com/android/festivar/navigation/<feature>/*NavGraph.kt` and `*Navigator.kt`
- `app/src/main/java/com/android/festivar/ui/theme/Color.kt`, `Theme.kt`, `Type.kt`
- `app/src/main/AndroidManifest.xml`
- `app/src/debug/AndroidManifest.xml`

## Related

- [[App startup]]
- [[Navigation graph]]
- [[Bottom bar]]
- [[Theme]]
- [[Leftover template files]]
- [[Data repository]]
- [[Authentication]]
- [[Events]]
- [[Tasks]]
- [[Announcements]]
- [[Chat]]
- [[Map and AR]]
- [[Voice notes and audio]]
- [[Profile and users]]
- [[Shared components]]
