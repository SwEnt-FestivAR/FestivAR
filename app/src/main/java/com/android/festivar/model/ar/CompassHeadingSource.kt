// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.model.ar

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import com.android.festivar.model.map.geometry.normalizeDegrees
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

/** Tells which compass direction the phone faces. */
interface HeadingSource {
  /**
   * The compass heading the back of the phone faces, which is the direction the camera looks when
   * the phone is held upright, in degrees clockwise from north, within 0 (included) and 360
   * (excluded), already smoothed. It emits nothing on a phone without the sensor.
   */
  val headings: Flow<Double>
}

/** The size of a 3 by 3 rotation matrix stored as a flat array. */
private const val ROTATION_MATRIX_SIZE = 9

/** The number of angles `SensorManager.getOrientation` gives: azimuth, pitch and roll. */
private const val ORIENTATION_ANGLES = 3

/**
 * The [HeadingSource] of a real phone, over its rotation vector sensor, which needs no permission.
 * The heading is magnetic: it is not corrected for the declination of the place.
 *
 * It holds nothing but the sensor listener: the conversion lives in [backCameraHeading] and the
 * smoothing in [smoothHeading], both tested on their own.
 *
 * It keeps the application context only, so building it from a screen does not keep that screen
 * alive.
 */
class CompassHeadingSource(context: Context) : HeadingSource {
  private val application = context.applicationContext

  override val headings: Flow<Double> = callbackFlow {
    // getSystemService gives null for a service the device does not support.
    val manager: SensorManager? = application.getSystemService(SensorManager::class.java)
    val sensor = manager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
    if (manager == null || sensor == null) {
      close()
      return@callbackFlow
    }
    var heading: Double? = null
    val listener =
        object : SensorEventListener {
          override fun onSensorChanged(event: SensorEvent) {
            // Nothing promises a sensor only gives finite values, and one that is not would throw
            // in the conversion, on the thread of the listener. The sample is dropped.
            if (event.values.any { !it.isFinite() }) return
            val smoothed =
                smoothHeading(heading, backCameraHeading(event.values), DEFAULT_HEADING_WEIGHT)
            heading = smoothed
            trySend(smoothed)
          }

          override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) = Unit
        }
    manager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
    awaitClose { manager.unregisterListener(listener) }
  }
}

/**
 * The compass heading the back camera faces, in degrees within 0 (included) and 360 (excluded), for
 * the [rotationVector] values of a rotation vector sensor event.
 */
internal fun backCameraHeading(rotationVector: FloatArray): Double {
  val rotation = FloatArray(ROTATION_MATRIX_SIZE)
  SensorManager.getRotationMatrixFromVector(rotation, rotationVector)
  // getOrientation gives the azimuth of the top edge of a phone lying flat. Held upright for AR,
  // that edge points at the sky, so its azimuth is wrong and swings wildly with the smallest tilt.
  // Remapping the Y axis onto the back of the phone (AXIS_X, AXIS_Z) makes the azimuth that of the
  // direction the back camera looks.
  val upright = FloatArray(ROTATION_MATRIX_SIZE)
  SensorManager.remapCoordinateSystem(
      rotation,
      SensorManager.AXIS_X,
      SensorManager.AXIS_Z,
      upright,
  )
  val angles = FloatArray(ORIENTATION_ANGLES)
  SensorManager.getOrientation(upright, angles)
  return normalizeDegrees(Math.toDegrees(angles[0].toDouble()))
}
