---
co-authored-by: Claude Fable 5.2 <noreply@anthropic.com>
co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
tags: [festivar, map-and-ar]
area: Map and AR
---
# Event and task maps

Any signed-in user who can open the details of an event or of a task sees a small Google map centred on its location, with a pin on it, when the event or task has a stored location with coordinates. The map is read-only: it cannot be moved, zoomed or tapped. A full-screen, movable map component (`FullScreenMap`) also exists but no production screen opens it yet. There are no role checks in this code; the surrounding screens decide who sees them.

## Behaviour

1. Event details: when `event.location` is not `null`, `EventDetailsScreen` draws `EventLocationCard(it.position)` after the links block. The card is 156 dp high (`DetailMapCardHeight`), full width, with the rounded corners of `MaterialTheme.shapes.large`, and shows the event pin (red flag, 56 dp). When the event has no location, nothing is drawn. The KDoc states the card is not clickable: "there is no full-screen map from this screen".
2. Task details: when `task.location` is not `null`, `TaskDetailsScreen` draws `TaskMapCard(it.position, it.name)` after the voice note section. The card is a column with a 123 dp high map (task pin, lime flag, 40 dp) and, when the address is not blank, the name of the place under the map (`titleSmall`).
3. Camera: the map looks at the `cameraCenter` it is given (here the location of the event or of the task, so the pin itself) at zoom level 16 (`MAP_ZOOM = 16f`). When `cameraCenter` changes (for example the event loads after the screen is shown), a `LaunchedEffect` moves the camera to the new center.
4. Theme: on a dark colour scheme (`background.luminance() < 0.5f`) the map uses the style `res/raw/map_style_dark.json` (the night mode sample of the Google Maps documentation, Apache 2.0); otherwise the default Google Maps style.
5. Controls: compass, map toolbar, my-location button and zoom controls are always off. Scroll, zoom, rotate and tilt gestures follow `gesturesEnabled` (off in `MapCard`, on in `FullScreenMap`).
6. Touches on a card: gestures are off, and a transparent `TouchBlocker` layer (`pointerInput(Unit) {}`) sits above the map so a tap on a marker does not move the camera or open an info window. The blocker does not consume the touches, so a screen could still make the whole card clickable.
7. The pin is anchored on the ring at the foot of its pole, not on its bottom edge: anchor = (13.3333/32, 26.6667/32) of the pin's width and height (`MapPinAnchor`), following the ring drawn in `ic_map_pin_event.xml` and `ic_map_pin_task.xml`.
8. No location permission is requested and the user's own position is never drawn (`FestivarMap` KDoc: "The map does not ask for the location permission"). No sensor is used.
9. No loading, empty or error state is handled in these composables. The Google Maps SDK draws the tiles itself; the API key comes from the manifest meta-data `com.google.android.geo.API_KEY` = `${MAPS_API_KEY}` (filled by the secrets Gradle plugin from `local.properties`, with `local.defaults.properties` as fallback).

Limit in the current code: no production form saves a location with coordinates (`CreateEventViewModel` and `CreateTaskViewModel` save `location = null`; the edit ViewModels keep the stored location only while the text is unchanged). The cards therefore only appear for documents that already hold a location map in Firestore. See [[Location search]].

## Screen

`app/src/main/java/com/android/festivar/ui/components/map/FestivarMap.kt`
- `FestivarMap(cameraCenter: GeoPosition, modifier, gesturesEnabled: Boolean = false, content: @Composable () -> Unit = {})`: a `GoogleMap` (maps-compose) with test tag `FestivarMapTestTags.MAP` (`"festivar_map"`). It draws nothing by itself; markers and polygons are passed as `content`. It takes the size of its modifier.
- Helpers (internal): `mapPropertiesFor(darkTheme, context)`, `mapUiSettingsFor(gesturesEnabled)`, `rememberFestivarCameraState(cameraCenter)` (builds the camera target from the center and zoom 16). `mapPropertiesFor` gets its `darkTheme` from `ColorScheme.isDark()`, which is defined in `ui/theme/Theme.kt` (see [[Theme]]).
- State held: the `CameraPositionState`; `MapProperties` remembered per `darkTheme`; `MapUiSettings` remembered per `gesturesEnabled`.

`app/src/main/java/com/android/festivar/ui/components/map/MapCard.kt`
- `MapCard(cameraCenter, modifier, shape: Shape? = null, content)`: a `Box` clipped to `shape ?: MaterialTheme.shapes.large`, tag `MapCardTestTags.CARD` (`"map_card"`), holding a `FestivarMap` with `gesturesEnabled = false` and a `TouchBlocker` tagged `MapCardTestTags.TOUCH_BLOCKER` (`"map_card_touch_blocker"`).
- `DetailMapCardHeight = 156.dp` (internal).

`app/src/main/java/com/android/festivar/ui/components/map/MapPin.kt`
- `enum class MapPinKind(drawable, size, testTag)`: `EVENT` (`R.drawable.ic_map_pin_event`, 56 dp, `"map_pin_event"`), `TASK` (`R.drawable.ic_map_pin_task`, 40 dp, `"map_pin_task"`). The two tags are the constants `MapPinTestTags.EVENT` and `MapPinTestTags.TASK`.
- `MapPinImage(kind, modifier)`: the image alone, no content description.
- `MapPin(location: GeoPosition, kind: MapPinKind)`: a `MarkerComposable` at `location.toLatLng()` anchored on `MapPinAnchor`. The kind of a pin must not change after it is first drawn: the marker draws it once.
- `GeoPosition.toLatLng()` (internal): `LatLng(latitude, longitude)`.
- Each of these files also holds internal previews: `FestivarMapPreview`, `MapCardPreview`, `MapPinImagePreview`, `MapPinPreview`, `FullScreenMapPreview` (and `TaskMapCardPreview` in `TaskMapCard.kt`).

`app/src/main/java/com/android/festivar/ui/components/map/FullScreenMap.kt`
- `FullScreenMap(cameraCenter, onBack: () -> Unit, modifier, content)`: a `FestivarMap` filling the box with `gesturesEnabled = true`, and a 48 dp round `OutlinedIconButton` at the top left (padding start 12 dp, top 8 dp), tag `FullScreenMapTestTags.BACK_BUTTON` (`"full_screen_map_back_button"`), content description "Navigate back" (`R.string.full_screen_map_back`). It adds no padding for system bars. It has no production caller: only its preview uses it.

`app/src/main/java/com/android/festivar/ui/components/map/MapSheet.kt`
- `MapSheet(title, modifier, text: String? = null, content)`: the bottom sheet of the map screens, with a drag handle that is only drawn, a title, an optional line and a slot. It is not modal, and a touch on it does not reach the map. Tags `MapSheetTestTags.SHEET`, `TITLE` and `TEXT`.

`app/src/main/java/com/android/festivar/ui/event/map/TaskSheet.kt`
- `TaskSheet(heading, tasks, onTaskClick: (taskId) -> Unit, onOpenTask: (taskId) -> Unit, modifier)`: a `MapSheet` listing tasks, each with its pin, title (two lines at most), start time in the phone's time zone and who is on it. A tap on a row and on its "Open" button are reported apart. The list scrolls past 280 dp and returns to the top when the task ids or their order change. Tags `TaskSheetTestTags.ROW` and `OPEN_TASK`. No production screen shows it yet.
- Who is on a task (`taskCrew`, internal): "nobody yet"; "with Sami K." for a task of one person; otherwise "N of M people". A person without a name (blank or `UNKNOWN_NAME`) is counted.

Callers outside this area (owned by other notes):
- `app/src/main/java/com/android/festivar/ui/event/details/EventLocationCard.kt`: `EventLocationCard(location: GeoPosition)`, with the pure helper `eventMapPin(location)` returning `EventMapPin(MapPinKind.EVENT, location)`.
- `app/src/main/java/com/android/festivar/ui/task/details/TaskMapCard.kt`: `TaskMapCard(location, address, modifier)`, with `taskMapPin(location)` returning the `TaskMapPin(MapPinKind.TASK, location)`, whose position is the camera center and where the pin stands; the map is passed `shape = RectangleShape` because the outer column is clipped; address tag `TaskMapCardTestTags.ADDRESS` (`"task_map_card_address"`).

## ViewModel

None. These composables are stateless and receive `GeoPosition` values from the event and task details screens, which read them from `Event.location` and `Task.location`.

## Model

- `GeoPosition(latitude, longitude)` from [[Map geometry]].
- `Location(name, position)` from [[Map and AR model]], read from the `location` field of the event and task documents.

## Navigation

No route of its own. `FullScreenMap` takes an `onBack` callback but is not registered in any nav graph.

## Files

- `app/src/main/java/com/android/festivar/ui/components/map/FestivarMap.kt`
- `app/src/main/java/com/android/festivar/ui/components/map/MapCard.kt`
- `app/src/main/java/com/android/festivar/ui/components/map/MapPin.kt`
- `app/src/main/java/com/android/festivar/ui/components/map/FullScreenMap.kt`
- `app/src/main/java/com/android/festivar/ui/components/map/MapSheet.kt`
- `app/src/main/java/com/android/festivar/ui/event/map/TaskSheet.kt`
- `app/src/main/res/raw/map_style_dark.json`
- `app/src/main/res/drawable/ic_map_pin_event.xml`, `app/src/main/res/drawable/ic_map_pin_task.xml`
- `app/src/main/res/values/strings_map.xml`, `app/src/main/res/values-fr/strings_map.xml`
- Callers: `app/src/main/java/com/android/festivar/ui/event/details/EventLocationCard.kt`, `app/src/main/java/com/android/festivar/ui/task/details/TaskMapCard.kt`

## Related

- [[Map and AR]]
- [[Map geometry]]
- [[Map and AR model]]
- [[Location search]]
- [[Events]]
- [[Tasks]]
