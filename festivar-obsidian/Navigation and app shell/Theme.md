---
co-authored-by: Claude Fable 5.2 <noreply@anthropic.com>
co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
tags: [festivar, navigation-and-app-shell]
area: Navigation and app shell
---
# Theme

The Compose theme is `AppTheme` in `ui/theme/Theme.kt`. It wraps `MaterialTheme` with one of two Material 3 colour schemes (light or dark) and the typography `AppTypography`. It defines no shapes, so the Material defaults apply. The window around Compose (background, status bar, navigation bar, splash screen) is styled separately by XML themes that copy a few of the same colours.

## `AppTheme`

```
@Composable
fun AppTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit)
```

- `darkTheme` true selects `darkScheme`, false selects `lightScheme`.
- There is no dynamic colour (Material You): the scheme never depends on the wallpaper.
- `MainActivity` calls `AppTheme` once around `FestivAR`. Previews call it too, and so does the unreachable `SecondActivity` (see [[Leftover template files]]).

## Dark mode

`AppTheme` follows `isSystemInDarkTheme()`. The user's choice reaches it through the night mode of the activity:

1. The settings screen stores the `"theme"` preference: `"system"`, `"light"` or `"dark"` (default `"system"`).
2. `applySavedSettings(context)`, called in `MainActivity.onCreate` and by `SettingsFragment`, calls `AppCompatDelegate.setDefaultNightMode(nightModeForTheme(theme))`: `MODE_NIGHT_NO`, `MODE_NIGHT_YES` or `MODE_NIGHT_FOLLOW_SYSTEM`. On API 31 and above it also calls `UiModeManager.setApplicationNightMode`.
3. `MainActivity` is an `AppCompatActivity`, so this night mode changes its configuration, which is what `isSystemInDarkTheme()` reads, and which also selects `res/values-night`.

## Colours

`Color.kt` holds only top-level `Color` constants. `Theme.kt` builds the schemes from them.

Main roles of the two schemes in use:

| Role | Light | Dark |
|---|---|---|
| `primary` | `0xFF17180F` (ink) | `0xFFD9FF3D` (lime) |
| `onPrimary` | `0xFFD9FF3D` (lime) | `0xFF17180F` (ink) |
| `primaryContainer` / `onPrimaryContainer` | `0xFFECFFB3` / `0xFF4A6600` | `0xFF2A3310` / `0xFFD9FF3D` |
| `secondary` / `onSecondary` | `0xFF5B5E4F` / `0xFFFFFFFF` | `0xFFC2C6B4` / `0xFF17180F` |
| `secondaryContainer` / `onSecondaryContainer` | `0xFF17180F` / `0xFFFBFBF7` | `0xFFF2F4EC` / `0xFF121410` |
| `tertiary` / `onTertiary` | `0xFF8A5A00` / `0xFFFFFFFF` | `0xFFFFB955` / `0xFF33280F` |
| `tertiaryContainer` / `onTertiaryContainer` | `0xFFFFF1D6` / `0xFF8A5A00` | `0xFF33280F` / `0xFFFFB955` |
| `error` / `onError` | `0xFFB3261E` / `0xFFFFFFFF` | `0xFFFF7A6E` / `0xFF3A1A17` |
| `errorContainer` / `onErrorContainer` | `0xFFFDE7E5` / `0xFFB3261E` | `0xFF3A1A17` / `0xFFFF7A6E` |
| `background`, `surface` | `0xFFFBFBF7` | `0xFF121410` |
| `onBackground`, `onSurface` | `0xFF17180F` | `0xFFF2F4EC` |
| `surfaceVariant` / `onSurfaceVariant` | `0xFFF1F3EA` / `0xFF5B5E4F` | `0xFF242822` / `0xFFC2C6B4` |
| `outline` / `outlineVariant` | `0xFFC5C9B8` / `0xFFE1E4D6` | `0xFF434A3C` / `0xFF2E3329` |
| `scrim` | `0xFF17180F` | `0xFF000000` |
| `inverseSurface` / `inverseOnSurface` / `inversePrimary` | `0xFF17180F` / `0xFFF2F4EC` / `0xFFD9FF3D` | `0xFFF2F4EC` / `0xFF17180F` / `0xFF4A6600` |
| `surfaceContainerLowest` to `surfaceContainerHighest` | `0xFFFFFFFF`, `0xFFF7F8F2`, `0xFFF1F3EA`, `0xFFEBEEE2`, `0xFFE1E4D6` | `0xFF0C0E0A`, `0xFF171A14`, `0xFF1B1E18`, `0xFF242822`, `0xFF2E3329` |

Both schemes also set `surfaceTint`, `surfaceDim` and `surfaceBright`.

Lime always sits on ink: in the light scheme `primary` is ink and `onPrimary` is lime, so a primary button is an ink button with lime content and the lime never lies on the off-white surface. The logo is the launcher icon look in both themes, an ink burst on a lime tile, so where lime lies on the off-white surface it is the tile with ink on it (start screen and Sign in). The dark scheme keeps lime as `primary`. `Color.kt` also has `brandLime` (`0xFFD9FF3D`), a constant outside the schemes for a mark drawn over the camera, where no theme surface is behind it (the AR marker).

Some colours live outside the schemes and follow the theme through `ColorScheme` extension properties (`if (isDark()) …Dark else …Light`; `ColorScheme.isDark()` is defined in `Theme.kt`, internal: a scheme is dark when the luminance of its background is under 0.5), with their constants in `Color.kt`:

- The task priority pills: `ui/theme/PriorityColors.kt` (`priorityLowContainer`, `onPriorityLowContainer`, and the same for medium, high and urgent).
- The task pin chips: `ui/theme/PinColors.kt`. `pinTakenContainer` is `0xFFFFAA1F` in light and `0xFFFFB955` in dark, `pinDoneContainer` is `0xFF2FC46B` in light and `0xFF4ADE80` in dark. The mark on both chips is the fixed `onPinContainer` (`0xFF17180F`, ink), a plain constant because it does not depend on the theme. See [[Task components]].

### Defined but not used

The following exist in the theme files and nothing in `app/src/main` reads them:

- Four more schemes in `Theme.kt`: `mediumContrastLightColorScheme`, `highContrastLightColorScheme`, `mediumContrastDarkColorScheme`, `highContrastDarkColorScheme`. They are `private` and `AppTheme` never selects them, so the app has no contrast variants in practice. Their colour constants (`...MediumContrast`, `...HighContrast`) are used only by these schemes.
- `ColorFamily` and `unspecified_scheme` in `Theme.kt`.
- In `Color.kt`: the custom `onSurfaceMuted*` colours, `shadowLight` / `shadowDark`, and all the `...Fixed...` colours.

## Typography

`Type.kt` defines two font families from variable font files:

- `BricolageGrotesque` (`R.font.bricolage_grotesque`), weights `SemiBold` and `Bold`, with the optical size axis `opsz` fixed at 14. Used for the display, headline and title styles.
- `Figtree` (`R.font.figtree`), weights `Normal`, `Medium` and `SemiBold`. Used for the body, label and numeral styles.

The private helper `variableFonts` creates one `Font` per weight with `FontVariation.Settings`. The lists `BricolageGrotesqueFonts` and `FigtreeFonts` are `internal`. Letter spacing is given in `em` because the Figma file expresses it as a percentage of the font size.

`AppTypography`:

| Style | Family | Weight | Size / line height | Letter spacing |
|---|---|---|---|---|
| `displayLarge` | Bricolage Grotesque | Bold | 44 / 48 sp | -0.02 em |
| `displayMedium` | Bricolage Grotesque | Bold | 36 / 40 sp | -0.02 em |
| `displaySmall` | Bricolage Grotesque | Bold | 32 / 36 sp | -0.02 em |
| `headlineLarge` | Bricolage Grotesque | SemiBold | 28 / 32 sp | -0.01 em |
| `headlineMedium` | Bricolage Grotesque | SemiBold | 24 / 28 sp | -0.01 em |
| `headlineSmall` | Bricolage Grotesque | SemiBold | 22 / 28 sp | -0.01 em |
| `titleLarge` | Bricolage Grotesque | SemiBold | 22 / 28 sp | -0.01 em |
| `titleMedium` | Bricolage Grotesque | SemiBold | 18 / 24 sp | 0 |
| `titleSmall` | Figtree | SemiBold | 16 / 24 sp | 0 |
| `bodyLarge` | Figtree | Normal | 16 / 24 sp | 0 |
| `bodyMedium` | Figtree | Normal | 14 / 20 sp | 0 |
| `bodySmall` | Figtree | Normal | 13 / 16 sp | 0 |
| `labelLarge` | Figtree | SemiBold | 16 / 24 sp | 0 |
| `labelMedium` | Figtree | Medium | 13 / 16 sp | 0.01 em |
| `labelSmall` | Figtree | SemiBold | 13 / 16 sp | 0.04 em |

Three numeral styles have no Material slot and are top-level values: `NumeralLarge` (Figtree SemiBold 32 / 36 sp, -0.01 em), `NumeralMedium` (16 / 24 sp) and `NumeralSmall` (13 / 16 sp). In `app/src/main` only `NumeralLarge` is used, in `ui/event/details/EventDetailsScreen.kt`.

## XML themes around Compose

`res/values/themes.xml` and `res/values-night/themes.xml` define three styles with the same names in both files:

- `Theme.AppTheme` (application theme): `Theme.AppCompat.Light.NoActionBar` or `Theme.AppCompat.NoActionBar`. It sets the window background, status bar and navigation bar to `@color/background_light` or `@color/background_dark`, and light or dark system bar icons.
- `Theme.App.Starting` (`MainActivity`): parent `Theme.SplashScreen`, with the same background colour, as icon `@drawable/splash_icon` in `values` and `@drawable/splash_icon_night` in `values-night`, and `Theme.AppTheme` as `postSplashScreenTheme`.
- `Theme.App.Settings` (`SettingsActivity`): like `Theme.AppTheme` plus `colorPrimary`, `colorAccent` and the text colours from the `settings_*` colours.

`res/values/colors.xml` holds colours that copy `Color.kt`, because the system draws the splash before Compose starts. The copies are kept in sync by hand:

- `background_light` and `background_dark` copy `backgroundLight` and `backgroundDark`.
- The logo colours exist only in `values`; none has a night value. `logo_burst` is the burst, ink (copy of `primaryLight`), and `logo_tile` the tile, lime (copy of `brandLime`), both without night values. The wordmark has a `_light` and a `_dark` colour each: `splash_festiv_*` ("Festiv") copies `onBackgroundLight` and `onBackgroundDark`, `splash_ar_box_*` (the box behind "AR") copies `primaryLight` and `primaryDark`, `splash_ar_*` (the letters "AR") copies `onPrimaryLight` and `onPrimaryDark`. `splash_icon` takes the `_light` colours and `splash_icon_night` the `_dark` ones, and `Theme.App.Starting` names the drawable like it names the background. The drawing is chosen by the theme, not by night colours, so the icon and the background cannot disagree when the system is in dark mode and the app is set to light. See [[App startup]] for where they are drawn.
- `settings_primary_light` copies `primaryLight` (ink), so the category titles of the settings screen are not lime on off-white. The other `settings_*` colours are the text colours of `Theme.App.Settings`; the `_dark` ones live only in `values`, which `values-night/themes.xml` reads.

`splash_accent` no longer exists. `ic_launcher_background` (`values/ic_launcher_background.xml`, lime `#D9FF3D`) is the background of the launcher icon; `background_light` is not.

## Files

- `app/src/main/java/com/android/festivar/ui/theme/Theme.kt`
- `app/src/main/java/com/android/festivar/ui/theme/Color.kt`
- `app/src/main/java/com/android/festivar/ui/theme/PriorityColors.kt`
- `app/src/main/java/com/android/festivar/ui/theme/PinColors.kt`
- `app/src/main/java/com/android/festivar/ui/theme/Type.kt`
- `app/src/main/java/com/android/festivar/ui/settings/SettingsFragment.kt`
- `app/src/main/res/values/themes.xml`, `app/src/main/res/values-night/themes.xml`
- `app/src/main/res/values/colors.xml`, `app/src/main/res/values/ic_launcher_background.xml`
- `app/src/main/res/font/bricolage_grotesque.ttf`, `app/src/main/res/font/figtree.ttf`

## Related

- [[Navigation and app shell]]
- [[App startup]]
- [[Leftover template files]]
- [[Shared components]]
- [[Profile and users]]
