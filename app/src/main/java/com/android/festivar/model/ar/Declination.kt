// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.model.ar

import android.hardware.GeomagneticField
import com.android.festivar.model.map.geometry.GeoPosition

/**
 * The magnetic declination at [position] today, at sea level, in degrees: how far magnetic north
 * lies from true north there, positive when it lies east of it. A compass heading plus this value
 * is a heading from true north.
 */
internal fun magneticDeclinationDegrees(position: GeoPosition): Double =
    GeomagneticField(
            position.latitude.toFloat(),
            position.longitude.toFloat(),
            0f,
            System.currentTimeMillis(),
        )
        .declination
        .toDouble()
