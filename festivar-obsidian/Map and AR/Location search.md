---
co-authored-by: Claude Fable 5.2 <noreply@anthropic.com>
tags: [festivar, map-and-ar]
area: Map and AR
---

<!-- Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com> -->
# Location search

A location field for forms: the user types the name of a place, the app searches it on Nominatim (the OpenStreetMap geocoder) and lists the matches in a menu under the field; tapping one stores the place with its coordinates. The event and task ViewModels extend `LocationFormViewModel`, which owns a `FormLocationSearch`. The event forms are fully wired; the task forms draw the field but do not list the matches yet.

## Behaviour

What the component does when it is fully wired (a ViewModel owns a `LocationSearch` or `FormLocationSearch` and passes its state to `LocationSearchField`):

1. Typing calls `onQueryChange`. The chosen place is forgotten, the running search is cancelled, the state becomes `Searching`, and a search starts after the user has stopped typing for 400 ms (`DEBOUNCE_MILLIS`).
2. A blank text sets the state to `Idle`: no menu.
3. A text that differs from the current one only by spaces at its start or end starts no new search and keeps the chosen place, the results and the search in progress; only the stored text follows. Exception: while the state is `Error`, such a text searches again, so the user can retry by adding a space.
4. Result of a search: a non-empty list gives `Results(locations)`, an empty list gives `NoResult`, an `IOException` gives `Error` (logged with tag `LocationSearch`). Other exceptions are not caught.
5. The menu (`ExposedDropdownMenu`) is open only while the field has the focus, is enabled and the state has something to show (`hasSuggestions()`: `Results`, `NoResult`, `Error`; not `Idle` or `Searching`). A tap on the field does not toggle it (`onExpandedChange = {}`, `onDismissRequest = {}`). While a new search runs the menu is closed.
6. Menu content:
   - `Results`: one `DropdownMenuItem` per place (name, leading `LocationOn` icon), then the credit "© OpenStreetMap contributors" (`location_search_attribution`), which the Nominatim usage policy requires.
   - `NoResult`: "No place found" / "Check the spelling, or try the name of the town."
   - `Error`: "Search is not available" / "Check your connection and try again."
7. Tapping a place calls `select(location)`: the running search is cancelled, the text becomes the name of the place, `selected` holds the place, the state returns to `Idle` (menu closes).
8. Losing the focus calls `onFocusLost`: when no place is chosen, the search is cancelled, the text is blanked and the state becomes `Idle`. A chosen place stays. So the field holds a chosen place or nothing.
9. `retry()` searches again at once (no debounce) for the current text, only when the state is `Error`. No composable of this area draws a "Try again" button for it, and `retry()` has no production caller.
10. Text typed or pasted is cut at `LOCATION_FIELD_MAX_LENGTH` = 1000 characters. A chosen place with a longer name is shown whole, is not drawn as invalid and cannot grow (a typed character is refused and the place stays chosen); it is saved with its whole name. `Location` has no length rule.
11. The search needs the network (`android.permission.INTERNET`); offline it ends in `Error`. Requests are throttled to one per second by the repository (see [[Map and AR model]]).

`FormLocationSearch` adds the rules for a form that edits stored data:
- `seed(location)` starts from the stored place: a non-null place is selected, `null` clears the search; `typed` is reset to `false`. It does not call `setText` (the form sets its own text when it loads).
- `onQueryChange(text)` marks the field as typed, forwards to the search and calls `setText(text)`.
- `select(location)` selects and calls `setText(location.name)`.
- `onFocusLost()` does nothing when the user never typed (stored text is never erased by focusing the field). Otherwise, when nothing is selected but the text equals the seeded place's name (ignoring spaces at the ends), the seeded place is selected again; then `LocationSearch.onFocusLost()` runs and `setText` receives the resulting text (blank when no place is chosen).
- `locationFor(text)` gives the place to save: the selected one, else the seeded one while `text.trim() == seeded.name.trim()`, else `null`.

What happens in the app today:
- `EventFields` (create and edit event forms) draws `LocationSearchField` with the label of `R.string.create_event_field_location`. `CreateEventScreen` and `EditEventScreen` pass `locationSuggestions` from their ViewModel, and `onLocationSelect` and `onLocationFocusLost` to `selectLocation` and `onLocationFocusLost`: the menu opens and a text never picked is blanked when the field loses the focus.
- `CreateEventViewModel` and `EditEventViewModel` hold `query` (the text of the field) and `selectedPlace` (the place to save, from `FormLocationSearch.locationFor`) and save `selectedPlace` as the event's `location`. `EditEventViewModel` seeds the stored place when it loads the event: on the first load, after a discard and after a save.
- `TaskFields` (create and edit task forms, see [[Task form]]) draws `LocationSearchField` labelled "Location" (`create_task_field_location`), with `TaskFormTags.LOCATION_*` for the suggestions. `CreateTaskScreen` and `EditTaskScreen` do not pass `locationSuggestions` or `onLocationFocusLost` yet: no place is listed and a typed text stays, although typing already starts a search.
- `CreateTaskViewModel` and `EditTaskViewModel` extend `TaskFormViewModel`, which holds `query` and `selectedPlace` in `TaskFormState` and saves `selectedPlace` as the task's `location`. `EditTaskViewModel` seeds the stored place when it loads the task.

## Screen

`app/src/main/java/com/android/festivar/ui/components/map/LocationSearchField.kt`
- Constant `LOCATION_FIELD_MAX_LENGTH = 1000`; the field passes `maxLength = maxOf(LOCATION_FIELD_MAX_LENGTH, query.length)`.
- `LocationSearchField(query, state: LocationSearchState, onQueryChange, onSelect: (Location) -> Unit, label, modifier, enabled = true, tags: LocationSearchTags = LocationSearchTags(), onFocusLost = {})`.
- Layout: an `ExposedDropdownMenuBox` holding a `FestivarTextField` (from [[Shared components]]) as the menu anchor (`ExposedDropdownMenuAnchorType.PrimaryEditable`) and an `ExposedDropdownMenu` tagged `tags.list`, with shape `MaterialTheme.shapes.medium` and colour `surfaceContainerLowest`. The menu places itself above the field when there is no room under it.
- State held in the composable: `focused` (set from `onFocusChanged`; `onFocusLost()` is called on the change from focused to not focused).
- The `modifier` is applied to the text field: the caller passes the field's test tag there.

`app/src/main/java/com/android/festivar/ui/components/map/LocationSuggestions.kt`
- `LocationSuggestions(state, onSelect, tags)` (internal): the content of the menu described above.
- `LocationSearchTags(list = "locationSearchList", result = "locationSearchResult", attribution = "locationSearchAttribution", noResult = "locationSearchNoResult", error = "locationSearchError")`: the component owns its default tags; a screen can pass its own.
- `LocationSearchState.hasSuggestions()`, `locationMenuShape`, `locationMenuColor` (internal).

`app/src/main/java/com/android/festivar/ui/components/map/LocationSearchPreviews.kt`: previews only (`LocationSearchFieldPreview`, `LocationSuggestionsPreview`) and the sample `PreviewPlace`.

## ViewModel

`LocationFormViewModel(locationRepository: LocationRepository)` in `LocationFormViewModel.kt` (abstract, extends `ViewModel`): the base of the form ViewModels with a location field. `EventFormViewModel`, the base of the create and edit event ViewModels, and `TaskFormViewModel`, the base of the create and edit task ViewModels, extend it.
- Owns one `FormLocationSearch` in `viewModelScope`.
- Public: `locationSuggestions: StateFlow<LocationSearchState>`, `updateLocation(text)`, `selectLocation(place)`, `onLocationFocusLost()`.
- Protected: `seedLocation(place)` (forwards to `seed`) and the abstract `setLocation(query, selectedPlace)`, called on every text change with `locationFor(text)`: the subclass stores the two in its state.

It wraps two plain state holders:

`LocationSearch(scope: CoroutineScope, repository: LocationRepository = LocationRepositoryProvider.repository, debounceMillis: Long = 400)` in `LocationSearch.kt`
- `state: StateFlow<LocationSearchState>`: `Idle` (nothing typed), `Searching`, `Results(locations)` (never empty; an empty list throws `IllegalArgumentException` "Use NoResult when no place is found."), `NoResult`, `Error`.
- `selected: StateFlow<Location?>`: the chosen place, `null` until one is chosen or after the text is edited.
- `query: StateFlow<String>`: the text of the field.
- `onQueryChange(query)`, `retry()`, `select(location)`, `onFocusLost()`: as described in Behaviour.
- Coroutines: one `searchJob` launched in `scope`; `delay(waitMillis)` then `repository.search(query)`. A new query, a selection or a focus loss cancels it.

`FormLocationSearch(scope, repository = LocationRepositoryProvider.repository, setText: (String) -> Unit)` in `FormLocationSearch.kt` (internal)
- Wraps a `LocationSearch`; exposes `state`, `selected`, `locationFor(text)`, `onQueryChange(text)`, `select(location)`, `onFocusLost()`, `seed(location)`.
- Private state: `seededLocation`, `typed`.

## Model

- `Location(name, position: GeoPosition)` and `LocationRepository.search(query)`: see [[Map and AR model]].
- Default repository: `LocationRepositoryProvider.repository`, the shared `NominatimLocationRepository`.

## Navigation

None. The field lives inside the forms of other areas.

## Files

- `app/src/main/java/com/android/festivar/ui/components/map/LocationSearch.kt`
- `app/src/main/java/com/android/festivar/ui/components/map/FormLocationSearch.kt`
- `app/src/main/java/com/android/festivar/ui/components/map/LocationSearchField.kt`
- `app/src/main/java/com/android/festivar/ui/components/map/LocationSuggestions.kt`
- `app/src/main/java/com/android/festivar/ui/components/map/LocationSearchPreviews.kt`
- `app/src/main/res/values/strings_location_search.xml`, `app/src/main/res/values-fr/strings_location_search.xml` (`location_search_attribution` is marked `translatable="false"`)
- `app/src/main/java/com/android/festivar/ui/components/map/LocationFormViewModel.kt`
- Callers: `app/src/main/java/com/android/festivar/ui/event/EventFields.kt`, `ui/event/EventFormHelpers.kt` (`EventFormViewModel`), `ui/event/create/CreateEventScreen.kt`, `ui/event/edit/EditEventScreen.kt`

## Related

- [[Map and AR]]
- [[Map and AR model]]
- [[Event and task maps]]
- [[Events]]
- [[Tasks]]
- [[Shared components]]
