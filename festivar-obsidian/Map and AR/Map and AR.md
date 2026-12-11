---
co-authored-by: Claude Fable 5.2 <noreply@anthropic.com>
co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
tags: [festivar, map-and-ar]
area: Map and AR
---

<!-- Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com> -->
# Map and AR

This area holds the shared Google map composables (a read-only map card with a pin on the details screens of an event and of a task, and a full-screen map), the search of a place by name through Nominatim for the location field of the forms, and the AR view of an event (ARCore through SceneView: ground detection and one anchor placed by a tap). Its model is the named place `Location`, the coordinate types `GeoPosition` and `LocalPosition`, a library of pure geometry functions, and the check of whether the phone can run AR.

State of the code today: the maps show the stored `Location` of an event and of its tasks, and the position screens of an event and of a task place it by a tap (opened by "Pin it" on the task details and by "Set position" on the event details), no code reads the GPS or the gyroscope directly, and the app requests no location permission. The only sensor permission of this area is the camera, for AR. The AR view does not draw the event layout: it only places one ball on the ground.

## Notes

- [[Event and task maps]]: `FestivarMap`, `MapCard`, `MapPin` and `FullScreenMap`, and where they appear on the event and task details screens.
- [[Location search]]: the location field with suggestions (`LocationSearchField`, `LocationSearch`, `FormLocationSearch`) and the Nominatim search behind it.
- [[AR entry checks]]: the screens before AR: ARCore availability, install of Google Play Services for AR, camera permission.
- [[AR view]]: the camera screen: scanning for the ground, placing and moving an anchor, failure and retry.
- [[Map and AR model]]: `Location`, `LocationRepository`, `NominatimLocationRepository`, `LocationRepositoryProvider`, `ArSupport`, and how a location is stored in Firestore.
- [[Map geometry]]: `GeoPosition`, `LocalPosition`, `GpsSample` and the formulas (projection, haversine, polygons, rectangles, path simplification).

## Other areas

- [[Events]]: the event details screen shows the map card and the "AR view" row; the event forms hold the location field.
- [[Tasks]]: the task details screen shows the task map card.
- [[Navigation and app shell]]: the `Ar` route.
- [[Shared components]]: `FestivarTextField`, `FixedBottomBar`.
