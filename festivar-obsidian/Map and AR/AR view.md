---
co-authored-by: Claude Fable 5.2 <noreply@anthropic.com>
co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
tags: [festivar, map-and-ar]
area: Map and AR
---
# AR view

The AR view of an event shows the camera, draws the horizontal planes ARCore detects, tells the user what to do next, and lets the user place one anchor (a small ball) by tapping the ground; another tap moves it. Any signed-in user reaches it from the "AR view" row of the event details, after the [[AR entry checks]]. In the current code it does not show the event's map elements or layout: the event id is only validated, and only the event title is displayed.

## Behaviour

1. The screen stacks, bottom to top: the camera (`ArCamera`), the failure message when the session failed, and the overlay (`ArOverlay`).
2. **Scanning** (`ArPhase.SCANNING`, the start): top row with a round back button and a pill showing the event title (one line, ellipsis) and the step "Scanning"; a dark hint in the middle, "Move your phone slowly to scan the ground", with a `Sync` icon; a bottom sheet titled "Looking for the ground" with body "Point the camera at the ground and move the phone slowly from side to side."
3. **Ground found** (`PLANE_FOUND`): when a frame's updated planes contain one that is `TrackingState.TRACKING` and `Plane.Type.HORIZONTAL_UPWARD_FACING`, the camera reports it once per session. The pill reads "Ground found", the middle hint disappears, the sheet reads "Ground found" / "Tap the ground where the anchor should go."
4. **Anchor placed** (`ANCHOR_PLACED`): a single tap is stored and tested on the next frame (`frame.hitTest(x, y)`); the first hit that lies inside a tracked upward-facing horizontal plane (not a feature point, depth point or instant placement point) becomes an ARCore anchor. A ball of radius 0.05 m in `brandLime` (a fixed lime, not the theme's primary, which is ink in the light theme and would be lost over the camera feed) is drawn on it, raised by its radius so it rests on the ground. The pill reads "Anchor placed", the sheet "Anchor placed" / "Tap the ground again to move it." A later valid tap replaces the anchor (the previous node detaches the old anchor). A tap that meets no ground does nothing. A tap can place the anchor even while the overlay still says "Scanning", since the phase goes straight to `ANCHOR_PLACED`.
5. The sheet title is a polite live region, so a screen reader announces the step when it changes.
6. **Failure**: when the session cannot be created, fails, or ARCore reports an availability problem, a full-screen message on the plain background covers the camera: icon `ErrorOutline`, title "AR is not working", body "The AR view could not run. If another app is using the camera, close it, then try again.", button "Try again". The pill, hint and sheet are hidden; only the back arrow stays. Taps on the message do not reach the camera. The anchor, the pending tap and the "ground seen" flag are dropped.
7. **Try again** calls `viewModel.onRetry()` (state back to scanning) and `onCheckAgain()`. In `ArRoute` that increments a saved `attempt` counter and calls `entry.retry()`: the entry checks run again (so removed AR services or a withdrawn camera get their own screen), and `key(attempt)` rebuilds the `ArScreen` so a new AR view is created even when ARCore answers at once.
8. **Resume**: when SceneView resumes the same session by itself (for instance once another app released the camera), `onSessionResumed` clears the failure and scanning starts over.
9. **Pause**: a pending tap is dropped when the session pauses, so it is not placed when frames come back. It is also dropped on every `onARCoreAvailability` callback, with or without a problem.
10. Back arrow: calls `onBack` (pops the AR entry).

Sensors: the camera, through ARCore. ARCore's motion tracking uses the phone's inertial sensors internally; this code reads no gyroscope, accelerometer or GPS itself and uses no geospatial anchors. Plane finding mode is `Config.PlaneFindingMode.HORIZONTAL`. No coordinate conversion is done in this feature.

## Screen

`app/src/main/java/com/android/festivar/ui/ar/ArScreen.kt`
- `ArRoute(title, onBack, onOpenMap: (() -> Unit)?, modifier, entry: ArEntryViewModel = arEntryViewModel(), camera: @Composable (ArViewModel) -> Unit = { ArCamera(it) })`: `ArEntryRoute` with `onNotNow = onBack` and, as `ready`, `key(attempt) { ArScreen(...) }`. State held: `attempt` (`rememberSaveable` int).
- `ArScreen(title, onBack, onCheckAgain, modifier, viewModel: ArViewModel = viewModel(), camera)`: collects `uiState` and calls `ArScreenContent`; `onRetry` = `viewModel.onRetry()` then `onCheckAgain()`.
- `ArScreenContent(state: ArUiState, title, onBack, onRetry, modifier, camera: @Composable () -> Unit)`: the stateless stack.
- `ArOverlay(state, title, onBack)`: top row padded for the safe drawing insets (top and horizontal) with a 48 dp `FilledIconButton` (content description "Back") and, when `state.showsHint`, `ArTitlePill`; `ArScanningHint` in the centre while scanning; `ArSheet` at the bottom (top corners rounded 28 dp, drag-handle bar, title and body, padded for the bottom insets).
- `ArFailedMessage(onRetry)`: reuses `ArEntryMessage` from [[AR entry checks]] plus a "Try again" `Button`.
- Previews (internal): `ArOverlayScanningPreview`, `ArOverlayPlacedPreview`, `ArFailedPreview`.
- `ArScreenTestTags`: `BACK` `"arScreenBack"`, `TITLE_PILL` `"arScreenTitlePill"`, `STATE_PILL` `"arScreenStatePill"`, `HINT` `"arScreenHint"`, `SHEET_TITLE` `"arScreenSheetTitle"`, `SHEET_BODY` `"arScreenSheetBody"`, `FAILED_TITLE` `"arScreenFailedTitle"`, `TRY_AGAIN` `"arScreenTryAgain"`.
- No composable from `ui/components` is used on this screen.

`app/src/main/java/com/android/festivar/ui/ar/ArCamera.kt`
- `ArCamera(viewModel: ArViewModel)` (internal) forwards to a private `ArCamera(onSessionStarted, onSessionResumed, onPlaneFound, onAnchorPlaced, onSessionFailed)`.
- It is the only code that talks to ARCore: an `ARSceneView` (SceneView library `io.github.sceneview:arsceneview`) with `planeRenderer = true`, `arCoreAvailabilityOverlay = null` (the app draws its own failure message), an `onGestureListener` whose `onSingleTapUp` stores the tap, and an `AnchorNode` with a `SphereNode` child, wrapped in `key(anchor)` so the ball is rebuilt under the new node when the anchor moves.
- State held: `anchor: Anchor?` (compose state), `pendingTap: AtomicReference<Offset?>`, `groundSeen: AtomicBoolean`. `onSessionCreated` resets all three and calls `onSessionStarted`; `onSessionFailure` and a non-null `onARCoreAvailability` problem reset them and call `onSessionFailed`.
- The file cannot run without a real AR session and is excluded from Sonar coverage (`sonar.coverage.exclusions = **/ui/ar/ArCamera.kt` in `app/build.gradle.kts`).

## ViewModel

`ArViewModel()` in `app/src/main/java/com/android/festivar/ui/ar/ArViewModel.kt`: no dependencies, no ARCore import, no coroutines; a `MutableStateFlow<ArUiState>` exposed as `uiState`.

`ArUiState(phase: ArPhase = ArPhase.SCANNING, failed: Boolean = false)`:
- `phase`: `SCANNING`, `PLANE_FOUND` or `ANCHOR_PLACED`.
- `failed`: the session could not start or stopped.
- `showsHint` (computed): `!failed`.

Functions (each one a state update):
- `onSessionStarted()`: resets to `ArUiState()`. The ViewModel can outlive a session, for instance across a rotation.
- `onPlaneFound()`: `SCANNING` becomes `PLANE_FOUND`; ignored after a failure or when the phase is already past scanning.
- `onAnchorPlaced()`: phase becomes `ANCHOR_PLACED`; ignored after a failure.
- `onSessionFailed()`: `ArUiState(failed = true)` (phase back to scanning).
- `onSessionResumed()`: resets to `ArUiState()` only if `failed`.
- `onRetry()`: resets to `ArUiState()`.

## Model

No repository and no stored data. The anchor exists only in the running ARCore session and is lost with it. `ArAvailability` and `ArSupport` belong to the entry checks; see [[Map and AR model]].

## Navigation

- Destination: `composable` with route `"${AppScreens.Ar.name}/{eventId}?title={title}"` in `eventGraph` (`app/src/main/java/com/android/festivar/navigation/event/EventNavGraph.kt`). Arguments: `eventId` (string, checked by `requireEventId`), `title` (string, default `""`).
- Built by `AppScreens.ar(eventId, title)`, which URL-encodes the title (`URLEncoder.encode(title, "UTF-8")` with `+` replaced by `%20`).
- Reached from `EventDetailsNavigator.onArClicked(eventId, title)`, called by the "AR view" row of the event details with the event's title.
- Wrapped in `RequireSignedIn`. Content: `ArRoute(title = title, onBack = navigator.onBack, onOpenMap = null)`.
- `ArNavigator.onBack` pops the back stack only when the current entry is the AR entry itself, so a second tap during the exit transition does not also close the event details.

## Files

- `app/src/main/java/com/android/festivar/ui/ar/ArScreen.kt`
- `app/src/main/java/com/android/festivar/ui/ar/ArCamera.kt`
- `app/src/main/java/com/android/festivar/ui/ar/ArViewModel.kt`
- `app/src/main/res/values/strings_ar.xml`, `app/src/main/res/values-fr/strings_ar.xml`
- Navigation: `app/src/main/java/com/android/festivar/navigation/event/EventNavGraph.kt`, `app/src/main/java/com/android/festivar/navigation/event/ArNavigator.kt`, `app/src/main/java/com/android/festivar/navigation/AppScreens.kt`

## Related

- [[Map and AR]]
- [[AR entry checks]]
- [[Map and AR model]]
- [[Map geometry]]
- [[Events]]
- [[Navigation and app shell]]
