---
co-authored-by: Claude Fable 5.2 <noreply@anthropic.com>
co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
tags: [festivar, map-and-ar]
area: Map and AR
---
<!-- Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com> -->
# Event and task maps

Any signed-in user who can open the details of an event or of a task sees a small Google map centred on its location, with a pin on it, when the event or task has a stored location with coordinates. The small maps are read-only: they cannot be moved or zoomed. The map card of an event opens its full-screen, movable map (`EventMapScreen`). Both maps of an event also show a pin for each of its tasks that has a location, only to a member who has `CAN_SEE_TASK`. Task pins that would overlap are drawn as one; they can cover the event pin. On the full-screen map, chips filter the task pins.

## Behaviour

1. Event details: when `event.location` is not `null`, `EventDetailsScreen` draws `EventLocationCard(location, taskPins, onClick)` after the links block. The card is 156 dp high (`DetailMapCardHeight`), full width, with the rounded corners of `MaterialTheme.shapes.large`, and shows the event pin (red flag, 56 dp) and the task pins without their titles. When the event has no location, a member with `CAN_EDIT_EVENT` sees the invitation to set it (see [[Event details]]) and the others see nothing. Tapping the card opens the full-screen map, where a task pin alone has its title at its right, on one line, cut with an ellipsis when long. Task pins that would overlap at the zoom of the map are one pin, labelled with their count on the full map; a task pin can cover the event pin, as the task pins are drawn above it (`zIndex`). Only the drawing changes, not the stored locations.
2. Task details: when `task.location` is not `null`, `TaskDetailsScreen` draws `TaskMapCard(it.position, it.name)` after the voice note section. The card is a column with a 123 dp high map (task pin, lime flag, 40 dp) and, when the address is not blank, the name of the place under the map (`titleSmall`).
3. Chips: under the back button of the full-screen map, `Open`, `My tasks` and `All` (selected at first), each with its number of tasks that have a location. `Open` keeps the tasks neither completed nor full, `My tasks` those assigned to the user. The event pin is always shown. There are no chips when the user cannot see the tasks or none has a location.
4. Camera: the map looks at the `cameraCenter` it is given (here the location of the event or of the task, so the pin itself) at zoom level 16 (`MAP_ZOOM = 16f`). When `cameraCenter` changes (for example the event loads after the screen is shown), a `LaunchedEffect` moves the camera to the new center.
5. Theme: on a dark colour scheme (`background.luminance() < 0.5f`) the map uses the style `res/raw/map_style_dark.json` (the night mode sample of the Google Maps documentation, Apache 2.0); otherwise the default Google Maps style.
6. Controls: compass, map toolbar, my-location button and zoom controls are always off. Scroll, zoom, rotate and tilt gestures follow `gesturesEnabled` (off in `MapCard`, on in `FullScreenMap`).
7. Touches on a card: gestures are off, and a transparent `TouchBlocker` layer (`pointerInput(Unit) {}`) sits above the map so a tap on a marker does not move the camera or open an info window. The blocker does not consume the touches, so a screen could still make the whole card clickable.
8. The pin is anchored on the ring at the foot of its pole, not on its bottom edge: anchor = (13.3333/32, 26.6667/32) of the pin's width and height (`MapPinAnchor`), following the ring drawn in `ic_map_pin_event.xml` and `ic_map_pin_task.xml`.
9. No location permission is requested and the user's own position is never drawn (`FestivarMap` KDoc: "The map does not ask for the location permission"). No sensor is used.
10. No loading, empty or error state is handled in these composables. The Google Maps SDK draws the tiles itself; the API key comes from the manifest meta-data `com.google.android.geo.API_KEY` = `${MAPS_API_KEY}` (filled by the secrets Gradle plugin from `local.properties`, with `local.defaults.properties` as fallback).

Only a place picked in the suggestions of an event or task form, or set on the position screen of an event or of a task, has coordinates (see [[Location search]]). The one of a task is opened by "Pin it" on the details of a task without a location; the one of an event by the "Set position" button of the event details (see [[Event details]]). A location stored without a pick has no map card.

## Screen

`app/src/main/java/com/android/festivar/ui/components/map/FestivarMap.kt`
- `FestivarMap(cameraCenter: GeoPosition, modifier, gesturesEnabled: Boolean = false, contentPadding, onMapClick: (GeoPosition) -> Unit = {}, content: @Composable () -> Unit = {})`: a `GoogleMap` (maps-compose) with test tag `FestivarMapTestTags.MAP` (`"festivar_map"`). It draws nothing by itself; markers and polygons are passed as `content`. It takes the size of its modifier. `onMapClick` receives a tap on the map, and also a tap on the name of a Google Maps place. `contentPadding` is the covered part of the map, where the Google credit is not drawn.
- Helpers (internal): `mapPropertiesFor(darkTheme, context)`, `mapUiSettingsFor(gesturesEnabled)`, `rememberFestivarCameraState(cameraCenter)` (builds the camera target from the center and zoom 16). `mapPropertiesFor` gets its `darkTheme` from `ColorScheme.isDark()`, which is defined in `ui/theme/Theme.kt` (see [[Theme]]).
- State held: the `CameraPositionState`; `MapProperties` remembered per `darkTheme`; `MapUiSettings` remembered per `gesturesEnabled`.

`app/src/main/java/com/android/festivar/ui/components/map/MapCard.kt`
- `MapCard(cameraCenter, modifier, shape: Shape? = null, onClick: (() -> Unit)? = null, content)`: a `Box` clipped to `shape ?: MaterialTheme.shapes.large`, tag `MapCardTestTags.CARD` (`"map_card"`), holding a `FestivarMap` with `gesturesEnabled = false` and a `TouchBlocker` tagged `MapCardTestTags.TOUCH_BLOCKER` (`"map_card_touch_blocker"`).
- `DetailMapCardHeight = 156.dp` (internal).

`app/src/main/java/com/android/festivar/ui/components/map/MapPin.kt`
- `enum class MapPinKind(drawable, size, testTag)`: `EVENT` (`R.drawable.ic_map_pin_event`, 56 dp, `"map_pin_event"`), `TASK` (`R.drawable.ic_map_pin_task`, 40 dp, `"map_pin_task"`). The two tags are the constants `MapPinTestTags.EVENT` and `MapPinTestTags.TASK`.
- `MapPinImage(kind, modifier)`: the image alone, no content description.
- `TitledMapPinImage(kind, title, modifier)` (internal): the pin with its title at its right, tag `MapPinTestTags.TITLE` (`"map_pin_title"`).
- `MapPin(location: GeoPosition, kind: MapPinKind, modifier: Modifier = Modifier, title: String? = null, centersOnTap: Boolean = true)` (`modifier` goes around the image inside the marker, to tag it): a `MarkerComposable` at `location.toLatLng()` anchored on the ring of the pin. With a title it draws `TitledMapPinImage` and takes its anchor from `titledMapPinAnchor(kind, title)`, since the title widens the image; the pin stays at the left in right-to-left layouts too, and the title is the content description of the marker. The kind of a pin must not change after it is first drawn: the marker draws it again only when the title changes. With `centersOnTap = false`, a tap on the pin does not move the camera.
- `GeoPosition.toLatLng()` (internal): `LatLng(latitude, longitude)`, and `LatLng.toGeoPosition()` the other way.
- Each of these files also holds internal previews: `FestivarMapPreview`, `MapCardPreview`, `MapPinImagePreview`, `MapPinPreview`, `FullScreenMapPreview` (and `TaskMapCardPreview` in `TaskMapCard.kt`).

`app/src/main/java/com/android/festivar/ui/components/map/FullScreenMap.kt`
- `FullScreenMap(cameraCenter, onBack: () -> Unit, modifier, contentPadding, onMapClick, content)`: a `FestivarMap` filling the box with `gesturesEnabled = true`, and a 48 dp round `OutlinedIconButton` at the top left (padding start 12 dp, top 8 dp), tag `FullScreenMapTestTags.BACK_BUTTON` (`"full_screen_map_back_button"`), content description "Navigate back" (`R.string.full_screen_map_back`). It adds no padding for system bars. The full-screen map of an event and `PlaceLocationScreen` use it.

`app/src/main/java/com/android/festivar/ui/components/map/LocationScreen.kt`
- `PlaceLocationScreen(state, cameraCenter, kind, onBack, onMapClick, onNameChange, onSave, modifier)`: the stateless map of the position screens: a `FullScreenMap` with the pin of `state.choice`, and a `FestivarSheet` at the bottom. Without a position the sheet shows the title and the hint of `kind`; with one, the title, the name field (tag `PlaceLocationScreenTestTags.NAME_FIELD`) and the `FormSaveBar`, which shows a spinner while saving and the error of a failed save above the button. The map is padded by the height of the sheet on top and bottom, so the Google credit stays visible and the camera center does not move.

- `LocationScreen(viewModel: LocationViewModel, kind, onBack, onSaved, modifier)`: the screen of the places chosen on the map. A spinner, then an error with a retry if it cannot be loaded, otherwise `PlaceLocationScreen`. While saving, back does nothing, from the arrow or the system (`FormBackHandling`, see [[Form back handling]]). A `LocationScreenKind` holds what differs from one screen to another: title, hint, button text, pin and test tags. Each feature declares its own next to its screen.

`app/src/main/java/com/android/festivar/ui/components/map/LocationViewModel.kt`
- `LocationViewModel`: the abstract ViewModel of `LocationScreen`. It holds `uiState` and writes `placeAt` and `rename`, which are ignored while saving and once saved. `load` and `save` are its own too: `load` runs once, a failure leaving it free to run again, and `save` does nothing unless `canSave`. A subclass only reads where the map starts (`loadCameraCenter`, null when the user cannot set the place) and writes the place (`saveLocation`, which ends the save through the protected `_uiState`). `LocationUiState` is its state, whose `canSave` needs the permission, a pin and a name.

`app/src/main/java/com/android/festivar/ui/task/location/TaskLocationScreen.kt`
- `TaskLocationScreen(viewModel, onBack, onSaved, modifier)`: the screen where a member who can edit a task pins it: `LocationScreen` with `TaskLocationKind`, declared in the same file: the task title and hint, the task pin, the "Place here" button and the tags of `TaskLocationScreenTestTags`.

`app/src/main/java/com/android/festivar/ui/event/location/EventLocationScreen.kt`
- `EventLocationScreen(viewModel, onBack, onSaved, modifier)`: the screen where a member with `CAN_EDIT_EVENT` places the event: `LocationScreen` with `EventLocationKind`, declared in the same file: the title "Where is the event?", the event pin, the "Save position" button and the tags of `EventLocationScreenTestTags`.

`app/src/main/java/com/android/festivar/ui/components/map/MapSheet.kt`
- `MapSheet(title, modifier, text: String? = null, content)`: the bottom sheet of the map screens, with a drag handle that is only drawn, a title, an optional line and a slot. It is not modal, and a touch on it does not reach the map. Tags `MapSheetTestTags.SHEET`, `TITLE` and `TEXT`.

`app/src/main/java/com/android/festivar/ui/event/map/TaskSheet.kt`
- `TaskSheet(heading, tasks, onTaskClick: (taskId) -> Unit, onOpenTask: (taskId) -> Unit, modifier)`: a `MapSheet` listing tasks, each with its pin, title (two lines at most), start time in the phone's time zone and who is on it. A tap on a row and on its "Open" button are reported apart. The list scrolls past 280 dp and returns to the top when the task ids or their order change. Tags `TaskSheetTestTags.ROW` and `OPEN_TASK`. No production screen shows it yet.
- Who is on a task (`taskCrew`, internal): "nobody yet"; "with Sami K." for a task of one person; otherwise "N of M people". A person without a name (blank or `UNKNOWN_NAME`) is counted.

Callers outside this area (owned by other notes):
- `app/src/main/java/com/android/festivar/ui/event/details/EventLocationCard.kt`: `EventLocationCard(location, taskPins, onClick)`, with the pure helper `eventMapPin(location)` returning `EventMapPin(MapPinKind.EVENT, location)`.
- `app/src/main/java/com/android/festivar/ui/event/map/EventTaskPins.kt`: `eventTaskPins(tasks, canSeeTasks)` returns one `EventTaskPin(taskId, title, position)` per task with a location, and none without the permission; `EventTaskPinMarkers(pins, event, showTitles)` draws them on both maps of an event, grouped by `groupTaskPins` from the zoom and bearing of the camera; the image of a group has the tag `EventMapTestTags.TASK_GROUP`.
- `app/src/main/java/com/android/festivar/ui/event/map/EventMapFilterChips.kt`: `EventMapFilterChips(state, onSelectFilter)`, the chips of the full-screen map, with the tags `EventMapTestTags.CHIP_OPEN`, `CHIP_MINE` and `CHIP_ALL`. The rule of `Open` is `Task.isOpen` (`ui/task/TaskAvailability.kt`), shared with the task overview.
- `app/src/main/java/com/android/festivar/ui/event/map/EventTaskPinGrouping.kt`: `groupTaskPins(pins, event, zoom, bearing, pinFootprint)`, pure Kotlin, which places each pin in dp on the screen (one dp covers `156543 * cos(latitude) / 2^zoom` metres, turned by the bearing; the tilt is ignored). Each pin joins the first group whose drawn pin it overlaps, from the width and height of its `PinFootprint` (in `MapPin.kt`). A group stands on the location of its first pin. The event pin is not taken into account.
- `app/src/main/java/com/android/festivar/ui/event/map/EventMapScreen.kt`: the full-screen map of an event, built on `FullScreenMap`.
- `app/src/main/java/com/android/festivar/ui/task/details/TaskMapCard.kt`: `TaskMapCard(location, address, modifier)`, with `taskMapPin(location)` returning the `TaskMapPin(MapPinKind.TASK, location)`, whose position is the camera center and where the pin stands; the map is passed `shape = RectangleShape` because the outer column is clipped; address tag `TaskMapCardTestTags.ADDRESS` (`"task_map_card_address"`).

## ViewModel

The shared composables are stateless and receive `GeoPosition` values. The full-screen map of an event has `EventMapViewModel(dataRepository, eventId, currentUserId)`: its state holds the location, the tasks, whether the user can see them, which are theirs and the selected chip (`EventMapFilter`), which survives a configuration change and a reload. It reloads on each resume, and a failed reload keeps what is shown.

`TaskLocationViewModel(taskId, userId, dataRepository)` starts the map on the location of the event, or on EPFL when it has none, and does not prefill a location the task already has. It checks `Event.canEditTask` when loading and again when saving; saving reads the latest task, changes only its location, and reads the task back when the write fails or takes more than 15 seconds.

`EventLocationViewModel(eventId, userId, dataRepository)` starts the map on EPFL, even when the event already has a location, and does not prefill it. It checks `Permission.CAN_EDIT_EVENT` when loading and again when saving; saving reads the latest event, changes only its location, and reads the event back (`checkStoredEventOnSaveFailed`) when the save fails or a step takes more than 15 seconds.

`LocationChoice(position, name)` (`LocationChoice.kt`) is the place being chosen, for a position screen to keep in its UI state: `placeAt` moves the pin, `rename` cuts the name at `PLACE_NAME_MAX_LENGTH` (200), and `location` is `null` until there is a position and a name which is not blank, then holds the trimmed name.

## Model

- `GeoPosition(latitude, longitude)` from [[Map geometry]].
- `Location(name, position)` from [[Map and AR model]], read from the `location` field of the event and task documents.

## Navigation

The shared composables have no route. The full-screen map of an event is the route `"EventMap/{eventId}"` of the event graph, whose ViewModel is keyed by event and user. The position screen of a task is the route `"TaskLocation/{taskId}"` (`AppScreens.taskLocation`) of the task graph, opened by the "Pin it" card of the task details. The one of an event is `"EventLocation/{eventId}"` (`AppScreens.eventLocation`) of the event graph, opened by `EventDetailsNavigator.onSetPositionClicked`. Both are keyed by user.

## Files

- `app/src/main/java/com/android/festivar/ui/components/map/FestivarMap.kt`
- `app/src/main/java/com/android/festivar/ui/components/map/MapCard.kt`
- `app/src/main/java/com/android/festivar/ui/components/map/MapPin.kt`
- `app/src/main/java/com/android/festivar/ui/components/map/FullScreenMap.kt`
- `app/src/main/java/com/android/festivar/ui/components/map/MapSheet.kt`
- `app/src/main/java/com/android/festivar/ui/event/map/TaskSheet.kt`
- `app/src/main/java/com/android/festivar/ui/components/map/LocationScreen.kt`, `LocationViewModel.kt`, `LocationChoice.kt`
- `app/src/main/java/com/android/festivar/ui/task/location/TaskLocationScreen.kt`, `TaskLocationViewModel.kt`
- `app/src/main/java/com/android/festivar/ui/event/location/EventLocationScreen.kt`, `EventLocationViewModel.kt`
- `app/src/main/res/raw/map_style_dark.json`
- `app/src/main/res/drawable/ic_map_pin_event.xml`, `app/src/main/res/drawable/ic_map_pin_task.xml`
- `app/src/main/res/values/strings_map.xml`, `app/src/main/res/values-fr/strings_map.xml`
- `app/src/main/java/com/android/festivar/ui/event/map/EventMapScreen.kt`, `EventMapViewModel.kt`, `EventTaskPins.kt`
- `app/src/main/java/com/android/festivar/ui/event/map/EventTaskPinGrouping.kt`, `EventMapFilterChips.kt`
- Callers: `app/src/main/java/com/android/festivar/ui/event/details/EventLocationCard.kt`, `app/src/main/java/com/android/festivar/ui/task/details/TaskMapCard.kt`

## Related

- [[Map and AR]]
- [[Map geometry]]
- [[Map and AR model]]
- [[Location search]]
- [[Events]]
- [[Tasks]]
