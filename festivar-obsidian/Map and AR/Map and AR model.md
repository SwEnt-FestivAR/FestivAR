---
co-authored-by: Claude Fable 5.2 <noreply@anthropic.com>
tags: [festivar, map-and-ar]
area: Map and AR
---
# Map and AR model

The data layer of the area: a named place (`Location`), the search of places (`LocationRepository` over Nominatim), and the check of AR support (`ArSupport` over ARCore). The coordinate types and the geometry functions are in [[Map geometry]]. There is no Firestore collection of its own: a `Location` is stored inside the event and task documents. There is no model for map elements, site outlines or AR layouts yet.

## Data classes

`Location(name: String, position: GeoPosition)` in `model/map/Location.kt`
- A place with a name, as an address search returns it, for example "Parc de Vidy, Lausanne, Vaud".
- `init`: `name` must not be blank, else `IllegalArgumentException` ("The name of a location cannot be blank.").
- `toMap(): Map<String, Any>`: `{"name": name, "position": {"latitude": ..., "longitude": ...}}`.
- `Location.fromMap(map)`: reads that shape; throws `IllegalArgumentException` when `name` is not a string ("The name must be a text."), `position` is not a map ("The position must be a map."), or the position is invalid.
- `Location.fromStoredOrNull(stored: Any?)`: `null` for `null`; throws `IllegalArgumentException` ("A stored location must be a map.") when the value is not a map; otherwise `fromMap`.

`readStoredLocation(stored: Any?, owner: String): Location?` in `model/map/StoredLocation.kt` (internal)
- The one way event and task documents read their `location` field.
- A `String` value (documents saved before locations had coordinates) reads as `null`; the text is not kept. The comment says this handling can be removed once the stored texts are set to `null` (#756).
- Any other invalid value throws `IllegalArgumentException("Invalid location data for $owner.")` with the cause, where `owner` is for example `"event abc"`.

`ArAvailability` in `model/ar/ArSupport.kt` (enum)
- `SUPPORTED`: the phone runs AR and Google Play Services for AR is installed and recent enough.
- `NEEDS_INSTALL`: the phone can run AR but the services are missing or too old.
- `UNSUPPORTED`: the phone cannot run AR.
- `UNKNOWN`: the check could not tell (offline, ARCore never settled, error).

`GeoPosition`, `LocalPosition`, `GpsSample`: see [[Map geometry]].

## Repository interfaces

`fun interface LocationRepository` in `model/map/LocationRepository.kt`
- `suspend fun search(query: String): List<Location>`: the places that match `query`, most relevant first. Empty when nothing matches or `query` is blank. Throws `java.io.IOException` when the search service cannot be reached or answers with an error.

`fun interface ArSupport` in `model/ar/ArSupport.kt`
- `suspend fun check(): ArAvailability`: whether this phone can show AR. It may take a moment.

## Implementations

`NominatimLocationRepository(client: OkHttpClient, now: () -> Long = { System.nanoTime() / 1_000_000 })` in `model/map/NominatimLocationRepository.kt`
- Request: `GET https://nominatim.openstreetmap.org/search?q=<trimmed query>&format=json`, header `User-Agent: FestivAR (https://github.com/SwEnt-FestivAR/FestivAR)`. No API key.
- A blank query returns an empty list without a request.
- Throttle: requests of one instance are at least 1000 ms apart (`MIN_INTERVAL_MILLIS`), as the Nominatim usage policy asks. `waitForOurTurn()` holds a `Mutex`, delays for the remaining time since `lastRequestAt`, then records the new time. The clock is monotonic (`System.nanoTime`) so a change of the device time cannot make a search wait.
- The call runs with OkHttp `enqueue` inside `suspendCancellableCoroutine`; cancelling the coroutine cancels the HTTP call.
- Errors: a network failure or a non-successful HTTP code ("Nominatim answered <code>.") throws `IOException`; a body that is not a JSON array throws `IOException("Nominatim answered something that is not a list of places.")`.
- Parsing: each array entry gives `Location(name = display_name, position = GeoPosition(lat.toDouble(), lon.toDouble()))`, where `lat` and `lon` are read as strings. An entry that fails with `JSONException` or `IllegalArgumentException` (which includes `NumberFormatException` and the `init` rules) is skipped and logged (`Log.w`, tag `NominatimLocationRepo`), so one bad entry does not hide the others.

`ArCoreSupport(context: Context)` in `model/ar/ArSupport.kt`
- Keeps only the application context. `check()` calls `pollArCore { ArCoreApk.getInstance().checkAvailability(context) }`.
- `pollArCore(availability: () -> Availability)` (internal): asks up to 10 times (`ARCORE_CHECK_ATTEMPTS`), waiting 200 ms (`ARCORE_CHECK_DELAY_MS`) after each `UNKNOWN_CHECKING` answer except the last. Mapping: `SUPPORTED_INSTALLED` to `SUPPORTED`; `SUPPORTED_NOT_INSTALLED` and `SUPPORTED_APK_TOO_OLD` to `NEEDS_INSTALL`; `UNSUPPORTED_DEVICE_NOT_CAPABLE` to `UNSUPPORTED`; any other answer (error, timeout), or still checking after 10 questions, to `UNKNOWN`.

Storage of a `Location` (done by repositories of other areas):
- Events: `EventRepositoryFirebase` writes the field `location` (`LOCATION_FIELD`) as `event.location?.toMap()` and reads it with `readStoredLocation(document.get("location"), "event ${document.id}")`. See [[Events]].
- Tasks: `TaskRepositoryFirebase` writes `"location" to task.location?.toMap()` and reads it with `readStoredLocation(document.get("location"), "task ${document.id}")`. See [[Tasks]].
- Field shape in Firestore: `location: { name: String, position: { latitude: Number, longitude: Number } }` or `null`.
- `Event.location` and `Task.location` are `Location?` with default `null`.

There is no local cache, no fake implementation in production code and no listener in this area.

## Providers / dependency injection

`object LocationRepositoryProvider` in `model/map/LocationRepositoryProvider.kt`
- `repository: LocationRepository`: returns the override when one was set, else a lazily built `NominatimLocationRepository(OkHttpClient())`. One shared instance matters because the throttle is per instance.
- The setter stores an override (`@Volatile`), meant for tests; `reset()` goes back to the Nominatim repository.
- Used as the default argument of `LocationSearch` and `FormLocationSearch` (see [[Location search]]). It is not part of `DataRepository` (see [[Data repository]]).

`ArSupport` has no provider: `arEntryViewModel()` in `ui/ar/ArEntryScreen.kt` builds `ArEntryViewModel(ArCoreSupport(applicationContext))` directly (see [[AR entry checks]]).

Libraries: `com.squareup.okhttp3:okhttp` 5.5.0, `com.google.ar:core` 1.57.0, `io.github.sceneview:arsceneview` 4.70.0, `com.google.maps.android:maps-compose` 9.0.1, `com.google.android.gms:play-services-maps` 20.0.0.

## Files

- `app/src/main/java/com/android/festivar/model/map/Location.kt`
- `app/src/main/java/com/android/festivar/model/map/StoredLocation.kt`
- `app/src/main/java/com/android/festivar/model/map/LocationRepository.kt`
- `app/src/main/java/com/android/festivar/model/map/NominatimLocationRepository.kt`
- `app/src/main/java/com/android/festivar/model/map/LocationRepositoryProvider.kt`
- `app/src/main/java/com/android/festivar/model/ar/ArSupport.kt`
- `app/src/main/java/com/android/festivar/model/map/geometry/` (see [[Map geometry]])

## Related

- [[Map and AR]]
- [[Map geometry]]
- [[Location search]]
- [[Event and task maps]]
- [[AR entry checks]]
- [[Events]]
- [[Tasks]]
- [[Data repository]]
