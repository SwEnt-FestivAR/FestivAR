---
co-authored-by: Claude Fable 5.2 <noreply@anthropic.com>
tags: [festivar, map-and-ar]
area: Map and AR
---
# AR entry checks

Before the AR camera opens, the app checks that the phone can run AR (ARCore), that Google Play Services for AR is installed and recent enough, and that the camera permission is granted. Each case that blocks AR has its own screen with the action that fixes it. Any signed-in user who opens the "AR view" row of an event goes through these checks; there is no role check.

## Behaviour

Entry: the "AR view" row (`R.string.event_details_ar`) of the event details screen navigates to the `Ar` route, which shows `ArRoute`. While the app is offline the row is greyed out and cannot be tapped (no message), so the checks are not reached. `ArRoute` wraps `ArEntryRoute`, which shows one of these states, each with a back arrow in a top bar (content description "Back"):

1. **Checking** (`ArEntryUiState.Checking`): a centred `CircularProgressIndicator` with content description "Checking whether this phone can show AR". Shown until both the ARCore answer and the camera permission state are known.
2. **Needs install** (`NeedsInstall`): icon `GetApp`, title "Google Play Services for AR is needed", body "AR runs on Google Play Services for AR, which is missing or out of date on this phone.", button "Install or update". The button calls `ArCoreApk.getInstance().requestInstall(activity, true)` (failures are caught and logged with tag `ArEntryScreen`) and then immediately `viewModel.retry()`, because the Play Store does not always open (for instance when the services turn out to be there). The check also runs again on `ON_RESUME` while the state is `NeedsInstall` (return from the Play Store). The camera is asked for only after this step.
3. **Needs camera** (`NeedsCamera(refusedForGood)`): icon `PhotoCamera`, title "Camera needed for AR".
   - Not refused for good: body "AR uses the camera to find the ground around you. FestivAR does not record or keep what the camera sees.", button "Allow camera", which launches the system dialog for `Manifest.permission.CAMERA` (`ActivityResultContracts.RequestPermission`).
   - Refused for good: body "Camera access is off for FestivAR. Turn it on in the settings of the app.", the same button reads "Open settings" and opens `Settings.ACTION_APPLICATION_DETAILS_SETTINGS` for the app's package.
   - A text button "Not now" calls `onNotNow`, which `ArRoute` maps to `onBack` (leaves AR).
4. **Unavailable** (`Unavailable(canRetry)`):
   - `canRetry = false` (the phone cannot do AR): icon `VisibilityOff`, title "AR is not available on this phone", body "This phone cannot run Google Play Services for AR."
   - `canRetry = true` (the check could not tell): icon `CloudOff`, title "Could not check for AR", body "The check could not be completed, maybe because the phone is offline.", button "Try again" which calls `viewModel.retry()`.
   - A button "Open the map" is shown only when `onOpenMap` is not `null`. The nav graph passes `onOpenMap = null` ("the event has no map screen to open yet"), so it never shows in the app. With neither button there is no bottom bar.
5. **Ready**: `ArEntryRoute` shows its `ready` content, the AR screen ([[AR view]]).

How "refused for good" is worked out (Android has no API for it). When "Allow camera" is tapped, the route saves `rationaleBefore = shouldShowRequestPermissionRationale(CAMERA)` and `askedAtMs = SystemClock.elapsedRealtime()` (both `rememberSaveable`, because the system dialog is another activity). When the answer comes back, it passes `rationaleAfter` and `answeredAtOnce = elapsed < 1000 ms` (`NO_DIALOG_ANSWER_MS`). The ViewModel sets:

`refusedForGood = !granted && !rationaleAfter && (rationaleBefore || answeredAtOnce)`

That is: a refusal after which the system no longer recommends a rationale, and either it recommended one before (this was the last refusal the system asks about) or the answer came in under a second (no dialog was shown). A dialog dismissed slowly without answering is not a refusal for good. A dialog dismissed in under a second is misread as one (stated in the code comment).

On every `ON_RESUME` the route calls `viewModel.onCameraChecked(context.hasCamera())` (`ContextCompat.checkSelfPermission`), so a permission granted in the settings is picked up; a grant clears `refusedForGood`.

Permissions and manifest: `android.permission.CAMERA`; `uses-feature android.hardware.camera` and `android.hardware.camera.ar` both `required="false"`; meta-data `com.google.ar.core` = `optional`. The app installs on phones without a camera or ARCore, minus the AR.

## Screen

`app/src/main/java/com/android/festivar/ui/ar/ArEntryScreen.kt`
- `ArEntryRoute(onNotNow, onOpenMap: (() -> Unit)?, onBack, ready: @Composable () -> Unit, modifier, onOpenSettings = { context.openAppSettings() }, onInstall = { activity?.installArCore() }, viewModel: ArEntryViewModel = arEntryViewModel())`: owns the permission launcher, the `LifecycleEventEffect(ON_RESUME)` and the two saved values `rationaleBefore`, `askedAtMs`.
- `arEntryViewModel()` (internal): `viewModel { ArEntryViewModel(ArCoreSupport(applicationContext)) }`.
- `ArEntryContent(state: ArEntryUiState, actions: ArEntryActions, modifier)`: stateless `Scaffold`. Top: `TopAppBar` with only the back `IconButton` (container `surfaceContainerLow`). Centre: the loader or an `ArEntryMessage`. Bottom: `FixedBottomBar` (from `ui/components/layout`, see [[Shared components]]) with the buttons of the state. All buttons are full width and 52 dp high.
- `ArEntryActions(onAllowCamera, onInstall, onNotNow, onOpenMap, onTryAgain, onBack)`: the callbacks, a plain class. All default to an empty lambda except `onOpenMap: (() -> Unit)?`, which defaults to `null`.
- `ArEntryMessage(icon, title, body, titleTag)` (internal): an 88 dp round icon background with a 36 dp icon, a `titleLarge` title marked as a heading, a `bodyMedium` body; also reused by `ArFailedMessage` in [[AR view]].
- Previews (internal): `ArEntryCheckingPreview`, `ArEntryInstallPreview`, `ArEntryCameraPreview`, `ArEntryUnavailableCannotRetryPreview`, `ArEntryUnavailableCanRetryPreview`, `ArEntryUnavailableCanOpenMapPreview`, `ArEntryUnavailableCanOpenMapAndRetryPreview`.
- `ArEntryTestTags`: `BACK` `"arEntryBack"`, `PERMISSION_TITLE` `"arEntryPermissionTitle"`, `ALLOW_CAMERA` `"arEntryAllowCamera"`, `NOT_NOW` `"arEntryNotNow"`, `INSTALL_TITLE` `"arEntryInstallTitle"`, `INSTALL` `"arEntryInstall"`, `UNAVAILABLE_TITLE` `"arEntryUnavailableTitle"`, `OPEN_MAP` `"arEntryOpenMap"`, `TRY_AGAIN` `"arEntryTryAgain"`, `CHECKING` `"arEntryChecking"`.

## ViewModel

`ArEntryViewModel(arSupport: ArSupport)` in `app/src/main/java/com/android/festivar/ui/ar/ArEntryViewModel.kt`.

State: `uiState: StateFlow<ArEntryUiState>`, initially `Checking`. `ArEntryUiState` is a sealed interface: `Checking`, `NeedsInstall`, `NeedsCamera(refusedForGood: Boolean)`, `Unavailable(canRetry: Boolean)`, `Ready`.

Private inputs: `availability: ArAvailability?`, `cameraGranted: Boolean?`, `refusedForGood`. `publish()` derives the state, in this order:
1. `availability == UNSUPPORTED` gives `Unavailable(canRetry = false)`.
2. `availability == UNKNOWN` gives `Unavailable(canRetry = true)`.
3. `availability == NEEDS_INSTALL` gives `NeedsInstall`.
4. `availability == null` or `cameraGranted == null` gives `Checking`.
5. `cameraGranted == true` gives `Ready`.
6. Otherwise `NeedsCamera(refusedForGood)`.

AR that cannot run therefore wins over the camera state.

Functions:
- `init`: runs the availability check.
- `retry()`: sets `availability = null`, publishes (back to `Checking`), runs the check again.
- `checkAvailability()` (private): cancels the previous `checkJob`, launches in `viewModelScope`, calls `arSupport.check()`. `CancellationException` is rethrown; any other exception is logged (tag `ArEntryViewModel`) and counted as `ArAvailability.UNKNOWN`.
- `onCameraChecked(granted)`: stores the permission state; a grant clears `refusedForGood`; an earlier refusal for good is kept while still not granted.
- `onCameraAnswered(granted, rationaleBefore, rationaleAfter, answeredAtOnce)`: stores the answer and computes `refusedForGood` with the formula above.

## Model

`ArSupport.check(): ArAvailability` with the implementation `ArCoreSupport` (polls `ArCoreApk.checkAvailability`, up to 10 times, 200 ms apart). See [[Map and AR model]].

## Navigation

Part of the `Ar` destination (route `"Ar/{eventId}?title={title}"`); see [[AR view]]. `onBack` and "Not now" pop the AR entry through `ArNavigator.onBack`. "Open settings" and "Install or update" leave the app to the system settings and the Play Store.

## Files

- `app/src/main/java/com/android/festivar/ui/ar/ArEntryScreen.kt`
- `app/src/main/java/com/android/festivar/ui/ar/ArEntryViewModel.kt`
- `app/src/main/java/com/android/festivar/model/ar/ArSupport.kt`
- `app/src/main/res/values/strings_ar.xml`, `app/src/main/res/values-fr/strings_ar.xml`
- `app/src/main/java/com/android/festivar/navigation/event/ArNavigator.kt`
- `app/src/main/AndroidManifest.xml` (camera permission, camera features, `com.google.ar.core`)

## Related

- [[Map and AR]]
- [[AR view]]
- [[Map and AR model]]
- [[Events]]
- [[Navigation and app shell]]
- [[Shared components]]
