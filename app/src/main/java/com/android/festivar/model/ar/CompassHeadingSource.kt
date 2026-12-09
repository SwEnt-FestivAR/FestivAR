// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: OpenAI Codex <noreply@openai.com>
package com.android.festivar.model.ar

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import com.android.festivar.model.map.geometry.normalizeDegrees
import kotlinx.coroutines.channels.ProducerScope
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow

/** Tells which compass direction the phone faces. */
interface HeadingSource {
  /**
   * The compass heading the back of the phone faces, which is the direction the camera looks when
   * the phone is held upright, in degrees clockwise from north, within 0 (included) and 360
   * (excluded), already smoothed. It emits nothing on a phone without the sensor.
   */
  val headings: Flow<Double>

  /**
   * Whether the compass can be trusted, each time the sensor says it changed: `false` while it
   * needs the user to move the phone in a figure of eight to calibrate it. A source that cannot
   * tell emits nothing, which is the default.
   */
  val reliable: Flow<Boolean>
    get() = emptyFlow()
}

/** The size of a 3 by 3 rotation matrix stored as a flat array. */
private const val ROTATION_MATRIX_SIZE = 9

/** The number of angles `SensorManager.getOrientation` gives: azimuth, pitch and roll. */
private const val ORIENTATION_ANGLES = 3

/** The fifth rotation vector value is an optional heading error in radians. */
private const val HEADING_ERROR_INDEX = 4

/** Above 15 degrees, ask the user to calibrate the compass before aligning the layout. */
private val maximumReliableHeadingError = Math.toRadians(15.0).toFloat()

/**
 * The [HeadingSource] of a real phone, over its rotation vector sensor, which needs no permission.
 * The heading is magnetic: it is not corrected for the declination of the place, which
 * [magneticDeclinationDegrees] gives.
 *
 * It holds nothing but the sensor listener: the conversion lives in [backCameraHeading] and the
 * smoothing in [smoothHeading], both tested on their own.
 *
 * It keeps the application context only, so building it from a screen does not keep that screen
 * alive.
 */
class CompassHeadingSource(context: Context) : HeadingSource {
  private val application = context.applicationContext

  override val headings: Flow<Double> = rotationVector { scope ->
    var heading: Double? = null
    object : SensorEventListener {
      override fun onSensorChanged(event: SensorEvent) {
        val vector = event.values
        // Check the quaternion inputs independently of the optional heading error estimate.
        if ((0 until minOf(vector.size, HEADING_ERROR_INDEX)).any { !vector[it].isFinite() }) return
        val smoothed = smoothHeading(heading, backCameraHeading(vector), DEFAULT_HEADING_WEIGHT)
        heading = smoothed
        scope.trySend(smoothed)
      }

      override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) = Unit
    }
  }

  /** Whether the latest available heading error is within the calibration threshold. */
  override val reliable: Flow<Boolean> =
      rotationVector<Boolean> { scope ->
            object : SensorEventListener {
              override fun onSensorChanged(event: SensorEvent) {
                // Android supplies a generic high status for rotation vectors. Read their estimate.
                val error = event.values.getOrNull(HEADING_ERROR_INDEX) ?: return
                if (!error.isFinite() || error < 0f) return
                scope.trySend(error <= maximumReliableHeadingError)
              }

              override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) = Unit
            }
          }
          .distinctUntilChanged()

  /**
   * What the [listener] built for each collector sends while it listens to the rotation vector
   * sensor. It is unregistered when the collection stops, and nothing is sent on a phone without
   * the sensor.
   */
  private fun <T> rotationVector(listener: (ProducerScope<T>) -> SensorEventListener): Flow<T> =
      callbackFlow {
        // getSystemService gives null for a service the device does not support.
        val manager: SensorManager? = application.getSystemService(SensorManager::class.java)
        val sensor = manager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        if (manager == null || sensor == null) {
          close()
          return@callbackFlow
        }
        val registered = listener(this)
        manager.registerListener(registered, sensor, SensorManager.SENSOR_DELAY_UI)
        awaitClose { manager.unregisterListener(registered) }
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
