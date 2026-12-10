---
co-authored-by: Claude Fable 5.2 <noreply@anthropic.com>
tags: [festivar, navigation-and-app-shell]
area: Navigation and app shell
---
# Leftover template files

Three files in the production source set come from the course's project template and are not part of the app's user flow: `SecondActivity.kt`, `SimpleData.kt` and `resources/C.kt`. Nothing in `app/src/main` starts, calls or imports them, apart from each other and the manifest entry of `SecondActivity`. One function in `MainActivity.kt` and one comment in `AppScreens.kt` are leftovers of the same kind. None of the three template files has a `Co-authored-by` header; `MainActivity.kt` and `AppScreens.kt` have one.

## `SecondActivity`

- A `ComponentActivity` that shows `GreetingRobo("Robolectric")`, a `Text` saying "Hello Robolectric!", inside `AppTheme` and a `Surface`.
- It uses the test tags `C.Tag.second_screen_container` and `C.Tag.greeting_robo`.
- The file also contains the preview `GreetingPreview2`.
- It is declared in `AndroidManifest.xml` with `android:exported="false"` and the label `@string/title_activity_second`.
- No code in `app/src/main` creates an `Intent` for it, so the user cannot reach it.

## `SimpleData.kt`

- Declares `data class Point(val x: Double, val y: Double)` in the package `com.android.festivar`, with `distanceTo(p: Point): Double`, the Euclidean distance.
- No production code uses `Point`. The map code has its own geometry types (see [[Map and AR]]).

## `resources/C.kt`

- `object C { object Tag { ... } }` with four string constants: `greeting` (`"main_screen_greeting"`), `greeting_robo` (`"second_screen_greeting"`), `main_screen_container` and `second_screen_container`.
- Only `SecondActivity.kt` uses it, and only the two `second_screen` / `greeting_robo` tags. `greeting` and `main_screen_container` are not used in `app/src/main`.
- The real screens and components define their own test tag objects (see [[Shared components]]).

## Other leftovers in the shell

- `ScreenName(name: String, modifier: Modifier)` at the bottom of `MainActivity.kt` shows the text "Hello $name!". Nothing in `app/src/main` calls it.
- The comment above `enum class AppScreens` says that screens without a real implementation show a placeholder in the navigation graph. All 23 entries now have a real screen (see [[Navigation graph]]).
- Unused theme definitions (contrast colour schemes, `ColorFamily`, `unspecified_scheme`, several colour constants) are listed in [[Theme]].
- `DataRepositoryProvider` is defined but not used in `app/src/main` (see [[Data repository]]).
- `res/xml/backup_rules.xml` and `res/xml/data_extraction_rules.xml` are the sample files of the template: they contain only comments and empty elements. The manifest refers to both (`fullBackupContent`, `dataExtractionRules`).

## Files

- `app/src/main/java/com/android/festivar/SecondActivity.kt`
- `app/src/main/java/com/android/festivar/SimpleData.kt`
- `app/src/main/java/com/android/festivar/resources/C.kt`
- `app/src/main/java/com/android/festivar/MainActivity.kt`
- `app/src/main/java/com/android/festivar/navigation/AppScreens.kt`
- `app/src/main/AndroidManifest.xml`

## Related

- [[Navigation and app shell]]
- [[App startup]]
- [[Navigation graph]]
- [[Theme]]
- [[Data repository]]
