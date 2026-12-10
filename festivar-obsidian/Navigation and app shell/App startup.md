---
co-authored-by: Claude Fable 5.2 <noreply@anthropic.com>
co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
tags: [festivar, navigation-and-app-shell]
area: Navigation and app shell
---
# App startup

`MainActivity` is the launcher activity. It shows the system splash screen, applies the saved theme and language, forces portrait orientation and hands over to the composable `FestivAR`, which creates the navigation controller, the `DataRepository`, the voice note services factory, the bottom bar and the `NavHost`. There is no custom `Application` class and no Firebase initialisation code in `app/src/main`: Firebase objects are created lazily by the repositories that use them.

## Logo and launcher icon

One burst is drawn everywhere: `res/values/logo_path.xml` holds its path as the string `logo_burst_path` and the path of the tile as `logo_tile_path` (40 x 40, corner radius 22/96 of the side), and `app_logo` (inside the app), `splash_icon` and `splash_icon_night` (the system start screen, light and dark) and `ic_launcher_foreground` (the launcher icon) all use the burst with `android:pathData="@string/logo_burst_path"`. `app_logo`, `splash_icon` and `splash_icon_night` draw the lime tile (`logo_tile`) with the ink burst (`logo_burst`) at 0.99, centred on the hub, in both modes: the launcher's proportions (0.66 x 108/72). The launcher icon keeps its own description: it is the ink burst, fixed (a literal colour, so it stays ink in dark mode), at scale 0.66, centred on the hub of its rays rather than on its bounding box (the rays are not equally long), on the lime `@color/ic_launcher_background`; `ic_launcher_foreground` is also the monochrome layer of both adaptive icons, so the themed icon is drawn at 0.66 too. There are no raster fallbacks: `minSdk` is 28, so `mipmap-anydpi-v26` always applies.

## `MainActivity.onCreate`

`MainActivity` extends `AppCompatActivity`. In order, `onCreate` does this:

1. `installSplashScreen()`. The manifest gives the activity the theme `Theme.App.Starting` (parent `Theme.SplashScreen`), which shows `@drawable/splash_icon` (`values`) or `@drawable/splash_icon_night` (`values-night`), chosen by the theme: the logo tile with the wordmark, "AR" on a rounded box, drawn as outlines, in colours without night values (`logo_tile`, `logo_burst` and the `splash_*_light` or `splash_*_dark` ones), on the background colour and then switches to `Theme.AppTheme` (`postSplashScreenTheme`). A code comment states that this system start screen is the app's only splash; there is no splash route.
2. `super.onCreate(savedInstanceState)`.
3. `applySavedSettings(this)` (defined in `ui/settings/SettingsFragment.kt`). It reads the `"theme"` preference from the default `SharedPreferences` and sets the night mode with `AppCompatDelegate.setDefaultNightMode` (and `UiModeManager.setApplicationNightMode` on API 31+). It also synchronises the `"language"` preference with `AppCompatDelegate.getApplicationLocales()`; only `"en"` and `"fr"` are handled. When the application locale is `en` or `fr`, it is written to the preference and applied. When it is another language, the stored `"language"` preference is applied if there is one, and nothing changes otherwise. When the application locales are empty, a stored `"en"` or `"fr"` is replaced by `"system"` and the system language is applied (`localeFromString` returns the empty locale list for every value other than `"fr"` and `"en"`).
4. `setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT)`. The activity never rotates.
5. `setContent { AppTheme { Surface(Modifier.fillMaxSize()) { FestivAR() } } }`.

## The `FestivAR` composable

`FestivAR` is the root of the UI. All its parameters have defaults, so `MainActivity` calls it without arguments; the parameters exist so that a caller can replace each dependency.

| Parameter | Default | Purpose |
|---|---|---|
| `context` | `LocalContext.current` | Used to build the credential manager and the voice recorder and player. |
| `credentialManager` | `CredentialManager.create(context)` | Passed to `authGraph` for the Google sign-in on the login screen. |
| `dataRepository` | `remember { DataRepositoryFirebase() }` | The single [[Data repository]] instance, passed to every feature graph. |
| `startDestinationOverride` | `null` | When not null, used as the start destination instead of the computed one. |
| `voiceNoteServices` | a lambda that builds `VoiceNoteServices(AndroidVoiceRecorder(context), AudioStorageFirebase(), AndroidVoicePlayer(context))` | Passed to `taskGraph`, which calls it once for each task details ViewModel. |

Inside, `FestivAR`:

- creates the controller with `rememberNavController()`;
- computes the start destination (see below);
- observes `navController.currentBackStackEntryAsState()` and calls `bottomBarStateFor(entry?.destination?.route, entry?.arguments?.getString("from"))` to decide what the bottom bar shows (see [[Bottom bar]]);
- remembers one `BottomBarNavigator(navController)`;
- draws a `Scaffold` with `contentWindowInsets = WindowInsets(0, 0, 0, 0)`. The code comment explains that the screens' own `Scaffold`s handle the system bars and a second inset here would double the top padding;
- puts a `NavHost` in the scaffold content, padded with the scaffold padding, and registers the six feature graphs (see [[Navigation graph]]).

## Start destination

```
startDestinationOverride
    ?: if (dataRepository.authRepository.currentUser != null) AppScreens.EventsOverview.name
       else AppScreens.Login.name
```

A user who is already signed in when the app starts lands on `EventsOverview`; otherwise on `Login`. The value is not wrapped in `remember`; it is recomputed on each recomposition of `FestivAR`.

## Sign-in gate

`RequireSignedIn(navController, dataRepository, content)` wraps every destination except `Login`, `SignUp` and `ForgotPassword`.

- It collects `authRepository.currentUserFlow` as state, with `authRepository.currentUser` as the initial value. The flow object is remembered per `authRepository`.
- When the user is not null, it calls `content(firebaseUser)`. The feature graphs take the `uid` from this `FirebaseUser` to build their ViewModels, so routes never check for a null user themselves.
- When the user is null, it draws nothing and a `LaunchedEffect(Unit)` navigates to `AppScreens.Login.name` with `popUpTo(navController.graph.id) { inclusive = true }`, which clears the whole back stack.
- Because it follows the flow, a sign-out that happens while a gated route is open removes the route content from the composition and opens the login.

The explicit navigations after a successful sign-in or sign-up (`LoginNavigator.onSignedIn`, `SignUpNavigator.onSignUpSuccess`) and after sign-out (`ProfileNavigator.onSignedOut`) also clear the whole back stack in the same way.

## Firebase and the emulator

- `app/src/main` contains no call to `useEmulator`, `FirebaseApp.initializeApp` or any Firestore settings. `DataRepositoryFirebase()` gets its repositories from the per-feature providers, which create `Firebase.firestore`-backed repositories lazily (see [[Data repository]]).
- The only production-side emulator support is in the debug source set: `app/src/debug/AndroidManifest.xml` sets `android:networkSecurityConfig="@xml/firebase_emulator_network_security_config"`, and that file permits cleartext traffic to the host `10.0.2.2` only (the emulator's alias for the development machine) and forbids it everywhere else. The code that points Firebase at the emulators lives in the test source sets, which are not documented here.

## Manifest

`app/src/main/AndroidManifest.xml` declares:

| Entry | Value |
|---|---|
| `uses-feature android.hardware.microphone` | `required="false"` |
| `uses-feature android.hardware.camera` | `required="false"` |
| `uses-feature android.hardware.camera.ar` | `required="false"` (comment: the app installs on a phone without a camera or ARCore, minus the AR) |
| `uses-permission` | `RECORD_AUDIO`, `INTERNET`, `CAMERA` |
| `meta-data com.google.android.geo.API_KEY` | `${MAPS_API_KEY}`, a manifest placeholder; `app/build.gradle.kts` sets a default `"DEFAULT_API_KEY"` and applies the secrets Gradle plugin |
| `meta-data com.google.ar.core` | `optional` |
| `application` | `allowBackup="true"`, `dataExtractionRules="@xml/data_extraction_rules"`, `fullBackupContent="@xml/backup_rules"` (both files are the unedited samples and contain no rule), `icon="@mipmap/ic_launcher"`, `roundIcon="@mipmap/ic_launcher_round"`, `label="@string/app_name"` ("FestivAR"), `theme="@style/Theme.AppTheme"`, `localeConfig="@xml/locale_config"` (locales `en` and `fr`), `supportsRtl="true"`, `tools:targetApi="31"` |
| `activity .MainActivity` | `exported="true"`, launcher intent filter (`MAIN` / `LAUNCHER`), `label="@string/title_activity_main"`, `theme="@style/Theme.App.Starting"`, `windowSoftInputMode="adjustResize"` |
| `activity .SettingsActivity` | `exported="true"`, `theme="@style/Theme.App.Settings"`, `label="@string/title_activity_settings"` |
| `activity .SecondActivity` | `exported="false"`, `label="@string/title_activity_second"`; a template leftover, see [[Leftover template files]] |

The manifest declares no location permission.

## Runtime permissions

`MainActivity` and `FestivAR` request no permission. The two dangerous permissions are requested by the screens that need them:

- `CAMERA` in `ui/ar/ArEntryScreen.kt`, before the AR view (see [[Map and AR]]).
- `RECORD_AUDIO` in `ui/task/details/VoiceNoteMicrophone.kt`, before recording a voice note (see [[Voice notes and audio]]).

## `SettingsActivity`

The settings are not a navigation route. `ProfileNavigator.onSettingsClick` starts `SettingsActivity` with an `Intent`. It is an `AppCompatActivity` that also forces portrait, inflates `R.layout.activity_settings`, sets `R.id.settings_toolbar` as action bar with the up arrow, and shows a `SettingsFragment` in `R.id.settings_container`. `onSupportNavigateUp` calls `finish()`. The fragment offers two drop-down preferences, `"theme"` (`system`, `light`, `dark`) and `"language"` (`system`, `fr`, `en`).

## Files

- `app/src/main/java/com/android/festivar/MainActivity.kt`
- `app/src/main/java/com/android/festivar/SettingsActivity.kt`
- `app/src/main/java/com/android/festivar/ui/settings/SettingsFragment.kt`
- `app/src/main/java/com/android/festivar/navigation/RequireSignedIn.kt`
- `app/src/main/AndroidManifest.xml`
- `app/src/debug/AndroidManifest.xml`
- `app/src/debug/res/xml/firebase_emulator_network_security_config.xml`
- `app/src/main/res/values/themes.xml`, `app/src/main/res/values-night/themes.xml`
- `app/src/main/res/values/logo_path.xml`, `app/src/main/res/drawable/app_logo.xml`, `app/src/main/res/drawable/splash_icon.xml`, `app/src/main/res/drawable/splash_icon_night.xml`, `app/src/main/res/values/ic_launcher_background.xml`, `app/src/main/res/drawable/ic_launcher_foreground.xml`, `app/src/main/res/mipmap-anydpi-v26/`
- `app/src/main/res/xml/locale_config.xml`, `app/src/main/res/xml/preferences.xml`

## Related

- [[Navigation and app shell]]
- [[Navigation graph]]
- [[Bottom bar]]
- [[Theme]]
- [[Leftover template files]]
- [[Data repository]]
- [[Authentication]]
- [[Profile and users]]
- [[Map and AR]]
- [[Voice notes and audio]]
