---
co-authored-by: Claude Fable 5.2 <noreply@anthropic.com>
tags: [festivar, profile-and-users]
area: Profile and users
---
# Settings

Any user who can open the profile screen can choose the app theme (system, light or dark) and the app language (system, French or English). The settings are stored on the device, not in the user's account, so they apply to whoever uses the app on that device.

## Behaviour

- The screen is opened with the gear icon in the top bar of the [[Profile screen]]. It is a separate Android activity, locked to portrait, with a toolbar titled "Settings" (`title_activity_settings`, taken from the manifest label) and a back arrow that closes the activity and returns to the profile screen.
- It shows one category, "App settings" (`settings_cat_app`), with two drop-down preferences. Each shows its current value as its summary.
  - **"Theme"** (`settings_theme`), key `theme`, default `system`. Entries: "System default" (`system`), "Light" (`light`), "Dark" (`dark`). Choosing a value applies it at once with `AppCompatDelegate.setDefaultNightMode` and, on Android 12 (API 31) and later, also with `UiModeManager.setApplicationNightMode` (`light` → `MODE_NIGHT_NO`, `dark` → `MODE_NIGHT_YES`, anything else → `MODE_NIGHT_AUTO`). The preference framework saves the value in the default `SharedPreferences`.
  - **"Language"** (`settings_language`), key `language`, default `system`. Entries: "System default" (`system`), "Français" (`fr`), "English" (`en`). Choosing a value calls `AppCompatDelegate.setApplicationLocales` (an empty locale list for `system`) and writes the value to the default `SharedPreferences` under `language`.
- **Two-way sync with the Android per-app language setting.** When the screen opens, the drop-down is set from `AppCompatDelegate.getApplicationLocales()`: `system` if the list is empty, otherwise the language code of the first locale. So a language chosen in the Android system settings is shown here. The app declares `en` and `fr` in `res/xml/locale_config.xml`.
- **At app start.** `MainActivity.onCreate` calls `applySavedSettings(this)`, and the settings fragment calls it again when it is created. It:
  1. applies the saved theme (`system` if none is saved);
  2. if the app has application locales set and the first is `fr` or `en`, saves that code under `language` and applies it;
  3. if the app has application locales set to another language, applies the saved `language` preference if one exists, otherwise does nothing;
  4. if no application locale is set, replaces a saved `fr` or `en` by `system` and applies `system`, so a stale saved value does not override the system setting.
- The preferences XML contains a commented-out "Account settings" category with a "Delete account" entry and an example switch, marked "Those are just examples". They are not shown and no code implements them. The strings `settings_cat_acc`, `settings_delete_acc` and `settings_switch_example` exist only for that block.
- There are no loading or error states and no network access.

## Screen

This screen is not written in Compose. It uses AndroidX Preference.

- `SettingsActivity` (`AppCompatActivity`, `app/src/main/java/com/android/festivar/SettingsActivity.kt`): sets the orientation to portrait, inflates `R.layout.activity_settings` (an `AppBarLayout` with the `Toolbar` `settings_toolbar`, and the `FragmentContainerView` `settings_container`), installs the toolbar as the action bar with the up arrow enabled, and puts a `SettingsFragment` in the container. `onSupportNavigateUp()` calls `finish()`.
- `SettingsFragment` (`PreferenceFragmentCompat`, open class, `ui/settings/SettingsFragment.kt`): `onCreatePreferences` loads `R.xml.preferences`, attaches the change listeners of the `theme` and `language` `DropDownPreference`s, sets the language value from the current application locales and calls `applySavedSettings`.
- Top-level functions in `SettingsFragment.kt`:
  - `applySavedSettings(context)` (internal): described above.
  - `applyThemePreference(context, theme)` (private) and `applyLanguagePreference(language)` (private).
  - `nightModeForTheme(theme): Int` (internal): `light` → `MODE_NIGHT_NO`, `dark` → `MODE_NIGHT_YES`, anything else → `MODE_NIGHT_FOLLOW_SYSTEM`.
  - `localeFromString(s): LocaleListCompat` (internal): `fr` and `en` → that language tag, anything else → the empty list.

In `res/values/arrays.xml` the language entries use the string names `settings_language_light` ("Français") and `settings_language_dark` ("English"); the names say light/dark but the values are the two language names. Both are marked `translatable="false"`, so they are the same in French. The other settings strings have French versions in `res/values-fr/strings_settings.xml` (for example "Paramètres", "Thème", "Langue", "Système", "Clair", "Sombre").

## ViewModel

There is no ViewModel. The fragment reads and writes the preferences directly.

## Model

No data class and no repository. The state lives in:

- the default `SharedPreferences` of the app (`PreferenceManager.getDefaultSharedPreferences`), keys `theme` (`system` / `light` / `dark`) and `language` (`system` / `fr` / `en`);
- the AppCompat application locales (`AppCompatDelegate.getApplicationLocales` / `setApplicationLocales`), which Android shares with its per-app language setting.

Nothing is stored in Firestore.

## Navigation

- `SettingsActivity` is declared in `AndroidManifest.xml` with `android:exported="true"`, the theme `Theme.App.Settings` and the label `title_activity_settings`. It has no intent filter. `Theme.App.Settings` is defined in `res/values/themes.xml` (parent `Theme.AppCompat.Light.NoActionBar`) and `res/values-night/themes.xml` (parent `Theme.AppCompat.NoActionBar`). The string `title_activity_settings` is also the content description of the gear icon on the profile screen.
- It is started by `ProfileNavigator.onSettingsClick` with `Intent(navController.context, SettingsActivity::class.java)`. It is not a destination of the Compose nav graph.
- The toolbar up arrow finishes the activity, which returns to the profile screen.

## Files

- `app/src/main/java/com/android/festivar/SettingsActivity.kt`
- `app/src/main/java/com/android/festivar/ui/settings/SettingsFragment.kt`
- `app/src/main/res/xml/preferences.xml`
- `app/src/main/res/xml/locale_config.xml`
- `app/src/main/res/layout/activity_settings.xml`
- `app/src/main/res/values/arrays.xml`
- `app/src/main/res/values/strings_settings.xml`
- `app/src/main/res/values-fr/strings_settings.xml`
- `app/src/main/res/values/themes.xml`
- `app/src/main/res/values-night/themes.xml`
- `app/src/main/AndroidManifest.xml`

## Related

- [[Profile screen]]
- [[Profile and users]]
- [[Navigation and app shell]]
