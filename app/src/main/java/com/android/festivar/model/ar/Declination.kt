// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.model.ar

import android.hardware.GeomagneticField
import com.android.festivar.model.map.geometry.GeoPosition

/** The altitude the declination is computed at, sea level, in metres. */
private const val SEA_LEVEL_ALTITUDE_METERS = 0f

/**
 * The magnetic declination at [position] today, at sea level, in degrees: how far magnetic north
 * lies from true north there, positive when it lies east of it. A compass heading plus this value
 * is a heading from true north.
 */
internal fun magneticDeclinationDegrees(position: GeoPosition): Double =
    GeomagneticField(
            position.latitude.toFloat(),
            position.longitude.toFloat(),
            SEA_LEVEL_ALTITUDE_METERS,
            System.currentTimeMillis(),
        )
        .declination
        .toDouble()
