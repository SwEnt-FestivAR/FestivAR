---
co-authored-by: Claude Fable 5.2 <noreply@anthropic.com>
tags: [festivar, map-and-ar]
area: Map and AR
---
# Map geometry

Pure Kotlin coordinate types and functions in `model/map/geometry`: no Android, Firebase or Google Maps type appears there. The design is that a site has one origin, a `GeoPosition`, and everything placed on the site is a `LocalPosition` in metres from that origin (x east, y north). Rotations are in degrees, clockwise from north, as on a compass.

What production code uses today: `GeoPosition` (inside `Location`, built by `NominatimLocationRepository`, and as the parameter type of the map composables), `EPFL_LOCATION` and `barycenter` (the map camera, see [[Event and task maps]]). `LocalPosition`, `GpsSample`, `toLocal`, `toGeo`, both `distanceMeters`, `normalizeDegrees`, `distanceToSegment`, the polygon and rectangle functions, `simplifyPath` and `filterGpsSamples` have no caller outside this package: they are a library for site outlines, placed elements and GPS-recorded walks that no screen uses yet.

## Data classes

`GeoPosition(latitude: Double, longitude: Double)` in `GeoPosition.kt`
- Degrees; latitude positive to the north, longitude positive to the east.
- `init` throws `IllegalArgumentException` unless both are finite, `latitude in -90.0..90.0` and `longitude in -180.0..180.0`.
- `toMap()`: `{"latitude": latitude, "longitude": longitude}`.
- `GeoPosition.fromMap(map)`: both values must be a `Number` ("The latitude must be a number." / "The longitude must be a number."), converted with `toDouble()`, then the `init` rules apply.

`LocalPosition(x: Double, y: Double)` in `LocalPosition.kt`
- Metres from the site origin: `x` east (negative west), `y` north (negative south). `init` requires both finite.

`GpsSample(position: GeoPosition, accuracyMeters: Double)` in `GpsSample.kt`
- One reading of the phone's position. `accuracyMeters` is the radius the real position is expected to be within; `init` requires it finite and not negative.

`EPFL_LOCATION = GeoPosition(46.5191, 6.5668)` in `MapCenter.kt`: where the shared map looks when it has no location.

## Functions

### Map centre (`MapCenter.kt`)

`barycenter(locations: List<GeoPosition>): GeoPosition`: the mean of the latitudes and the mean of the longitudes. One location gives that location; an empty list gives `EPFL_LOCATION`. It is a plain mean, so it is wrong across the 180th meridian (the mean of longitudes 179 and -179 is 0).

### Coordinates (`MapGeometry.kt`)

Earth radius: `EARTH_RADIUS_METERS = 6 371 000` (sphere).

`toLocal(origin, position): LocalPosition`, an equirectangular projection (flat Earth around the origin):
- `x = radians(wrapLongitude(position.longitude - origin.longitude)) * cos(radians(origin.latitude)) * R`
- `y = radians(position.latitude - origin.latitude) * R`
- The longitude difference is taken the short way round, so a site may lie across the antimeridian. The error grows with the square of the distance: about 3 cm at 1 km and under a metre at 5 km at the latitude of Lausanne. Not meant for an origin near a pole.

`toGeo(origin, position): GeoPosition`, the exact inverse:
- `latitude = origin.latitude + degrees(position.y / R)`
- `longitudeOffset = degrees(position.x / (R * cos(radians(origin.latitude))))`; requires `abs(longitudeOffset) <= 180` ("The position is too far from the origin.")
- `longitude = wrapLongitude(origin.longitude + longitudeOffset)`
- Throws `IllegalArgumentException` when the result is not a valid `GeoPosition` (past a pole, or more than half a turn of longitude away).

`distanceMeters(a: GeoPosition, b: GeoPosition)`: haversine distance along the surface.
- `h = sin²(Δlat/2) + cos(lat_a) * cos(lat_b) * sin²(Δlon/2)`, result `2 * R * asin(sqrt(min(h, 1)))`.

`distanceMeters(a: LocalPosition, b: LocalPosition)`: `hypot(b.x - a.x, b.y - a.y)`.

`normalizeDegrees(degrees)`: `((degrees % 360) + 360) % 360`, in `[0, 360)`. Requires a finite value ("The angle must be finite.").

`wrapLongitude(degrees)` (private): a value already in `-180.0..180.0` is returned unchanged; otherwise `normalizeDegrees(degrees + 180) - 180`.

`distanceToSegment(point, a, b)`: distance from `point` to the closest point of segment `a`-`b`. With `t = ((point - a) · (b - a)) / |b - a|²` clamped to `[0, 1]`, the result is the distance from `point` to `a + t * (b - a)`. A segment of zero length is taken as the point `a`.

### Polygons and rectangles (`PolygonGeometry.kt`)

A polygon is a list of corners that is not closed (the first corner is not repeated). Tolerances: `TOLERANCE_METERS = 1e-6` (two places closer than a micrometre are the same place) and `RELATIVE_TOLERANCE = 1e-9` (relative to the lengths involved, for areas and turns).

- `polygonArea(polygon)`: absolute value of the shoelace sum, `|Σ (a.x * b.y - b.x * a.y)| / 2` over all edges including the closing one. 0 with fewer than three corners.
- `polygonCentroid(polygon)`: centre of mass, `Cx = Σ (a.x + b.x) * cross / (6 * A)`, `Cy = Σ (a.y + b.y) * cross / (6 * A)` with `cross = a.x * b.y - b.x * a.y` and `A` the signed area. When `|A| <= 1e-9 * Σ |edge|²` (fewer than three corners, or all on one line) it is the average of the corners. Throws `IllegalArgumentException` ("An empty polygon has no centroid.") for an empty list.
- `polygonContains(polygon, point)`: `false` with fewer than three corners. A point within `1e-6` m of an edge or corner is inside. Otherwise ray casting: it counts the edges crossed by the half line going east from the point (an edge is crossed when `(a.y > p.y) != (b.y > p.y)` and `p.x < a.x + (p.y - a.y) / (b.y - a.y) * (b.x - a.x)`); an odd count means inside.
- `isSimplePolygon(polygon)`: `true` only with at least three corners, no two consecutive corners closer than `1e-6` m, no edge folding back over the previous one (corners on one line within the relative tolerance and a positive dot product of the steps from the middle corner), and no edge touching or crossing a later edge that shares no corner with it.
- `rectangleCorners(center, width, depth, rotationDegrees)`: four corners in the order north west, north east, south east, south west. Without rotation the width runs west to east and the depth south to north. Each unrotated offset `(cx, cy)` from `(±width/2, ±depth/2)` is turned clockwise by the angle `θ`:
  - `x = center.x + cx * cos θ + cy * sin θ`
  - `y = center.y - cx * sin θ + cy * cos θ`
  - Requires `width` and `depth` finite and positive and `rotationDegrees` finite, else `IllegalArgumentException`.
- Private helpers: `signedArea` (positive when the corners turn counterclockwise), `squaredEdgeLengths`, `cross(a, b, c) = (b.x - a.x) * (c.y - a.y) - (b.y - a.y) * (c.x - a.x)` (positive when `c` is left of the line `a` to `b`), `isOnSegment` (`distanceToSegment < 1e-6`), `segmentsTouch` (an end on the other segment, or each segment has its ends on both sides of the other), `foldsBack`, `touchesALaterEdge`, `forEachEdge`.

### Recorded walks (`PathGeometry.kt`)

- `simplifyPath(points, toleranceMeters)`: Douglas-Peucker, iterative (an `ArrayDeque` of stretches in place of recursion). The first and last points are always kept and the order is unchanged; for each stretch the point farthest from the segment between its ends is kept when its distance is strictly greater than the tolerance, and the stretch is split there. Fewer than three points are returned as they are. Requires `toleranceMeters >= 0` ("The tolerance cannot be negative."). A closed path simplified with a tolerance larger than its size is reduced to its two ends; the caller must check that enough points are left.
- `filterGpsSamples(samples, maxAccuracyMeters, minDistanceMeters)`: keeps samples in order; drops a sample whose `accuracyMeters > maxAccuracyMeters`, or that is closer than `minDistanceMeters` (haversine) to the last sample kept. Both limits must be `>= 0`.

## Repository interfaces

None. This package is pure computation.

## Implementations

None. Only `GeoPosition.toMap` / `fromMap` define a stored shape (`latitude`, `longitude`), used inside `Location` (see [[Map and AR model]]).

## Providers / dependency injection

None.

## Files

- `app/src/main/java/com/android/festivar/model/map/geometry/GeoPosition.kt`
- `app/src/main/java/com/android/festivar/model/map/geometry/LocalPosition.kt`
- `app/src/main/java/com/android/festivar/model/map/geometry/GpsSample.kt`
- `app/src/main/java/com/android/festivar/model/map/geometry/MapCenter.kt`
- `app/src/main/java/com/android/festivar/model/map/geometry/MapGeometry.kt`
- `app/src/main/java/com/android/festivar/model/map/geometry/PolygonGeometry.kt`
- `app/src/main/java/com/android/festivar/model/map/geometry/PathGeometry.kt`

## Related

- [[Map and AR]]
- [[Map and AR model]]
- [[Event and task maps]]
- [[AR view]]
