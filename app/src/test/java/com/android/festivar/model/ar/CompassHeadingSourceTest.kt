// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: OpenAI Codex <noreply@openai.com>
package com.android.festivar.model.ar

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.mockk.confirmVerified
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlin.math.sqrt
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowSensor
import org.robolectric.shadows.ShadowSensorManager

/**
 * Runs the real [CompassHeadingSource] on Robolectric's sensor manager, which runs the real
 * rotation matrix maths of `SensorManager` and lets the test add a sensor and send it events.
 *
 * Rotation vectors are the unit quaternion (x, y, z, w) of the rotation from the phone's axes (X to
 * the right, Y to the top edge, Z out of the screen) to the world's (east, north, up).
 */
@RunWith(AndroidJUnit4::class)
class CompassHeadingSourceTest {

  private val context = ApplicationProvider.getApplicationContext<Context>()
  private val manager = context.getSystemService(SensorManager::class.java)

  @Before
  fun addTheRotationVectorSensor() {
    shadowOf(manager).addSensor(ShadowSensor.newInstance(Sensor.TYPE_ROTATION_VECTOR))
  }

  /** Collects the headings of a new source into [into] until the returned job is cancelled. */
  private fun TestScope.collect(into: MutableList<Double>): Job =
      launch(UnconfinedTestDispatcher(testScheduler)) {
        CompassHeadingSource(context).headings.toList(into)
      }

  /** Sends a rotation vector event with the quaternion [x], [y], [z], [w] to the listeners. */
  private fun send(x: Double, y: Double, z: Double, w: Double, headingError: Float? = null) {
    val event =
        ShadowSensorManager.createSensorEvent(
            if (headingError == null) 4 else 5,
            Sensor.TYPE_ROTATION_VECTOR,
        )
    event.accuracy = SensorManager.SENSOR_STATUS_ACCURACY_HIGH
    event.values[0] = x.toFloat()
    event.values[1] = y.toFloat()
    event.values[2] = z.toFloat()
    event.values[3] = w.toFloat()
    if (headingError != null) event.values[4] = headingError
    shadowOf(manager).sendSensorEventToListeners(event)
  }

  private val halfRootTwo = sqrt(2.0) / 2

  /**
   * Upright facing north: the phone's X stays east, its top edge points up and its screen faces
   * south, so the back camera looks north. That is a quarter turn about the east axis.
   */
  private fun sendUprightFacingNorth() = send(halfRootTwo, 0.0, 0.0, halfRootTwo)

  /**
   * Upright facing east: upright facing north, then a quarter turn clockwise seen from above (-90
   * degrees about the up axis). The product of the two quaternions is (0.5, -0.5, -0.5, 0.5).
   */
  private fun sendUprightFacingEast() = send(0.5, -0.5, -0.5, 0.5)

  /** Checks [actual] is close to [expected] the short way round, so 359.9999 is close to 0. */
  private fun assertHeading(expected: Double, actual: Double) {
    assertEquals(0.0, headingDifference(expected, actual), 1e-3)
  }

  /** Breaks if collecting the headings does not register a listener on the sensor. */
  @Test
  fun collectingRegistersAListener() = runTest {
    val job = collect(mutableListOf())

    assertEquals(1, shadowOf(manager).listeners.size)
    job.cancel()
  }

  /** Breaks if the listener is not unregistered when the collection stops: the sensor stays on. */
  @Test
  fun cancellingTheCollectionUnregistersTheListener() = runTest {
    val job = collect(mutableListOf())

    job.cancel()
    runCurrent()

    assertTrue(shadowOf(manager).listeners.isEmpty())
  }

  /** Breaks if the back camera of an upright phone facing north is not read as north. */
  @Test
  fun anUprightPhoneFacingNorthHeadsNorth() = runTest {
    val headings = mutableListOf<Double>()
    val job = collect(headings)

    sendUprightFacingNorth()
    runCurrent()

    assertEquals(1, headings.size)
    assertHeading(0.0, headings.single())
    job.cancel()
  }

  /**
   * Breaks if the rotation matrix is not remapped for an upright phone, or its azimuth sign is
   * wrong: the back camera of an upright phone facing east would not read as 90.
   */
  @Test
  fun anUprightPhoneFacingEastHeadsEast() = runTest {
    val headings = mutableListOf<Double>()
    val job = collect(headings)

    sendUprightFacingEast()
    runCurrent()

    assertHeading(90.0, headings.single())
    job.cancel()
  }

  /**
   * Breaks if a sample that is not finite reaches the conversion, which throws on the thread of the
   * listener and takes the app down, or if it stops the samples after it from being read.
   */
  @Test
  fun aSampleThatIsNotFiniteIsDroppedAndTheNextOneIsRead() = runTest {
    val headings = mutableListOf<Double>()
    val job = collect(headings)

    send(Double.NaN, 0.0, 0.0, halfRootTwo)
    send(Double.POSITIVE_INFINITY, 0.0, 0.0, halfRootTwo)
    sendUprightFacingEast()
    runCurrent()

    assertEquals(1, headings.size)
    assertHeading(90.0, headings.single())
    job.cancel()
  }

  /** Breaks if an invalid accuracy estimate makes the source drop an otherwise valid heading. */
  @Test
  fun anInvalidAccuracyEstimateDoesNotDropTheHeading() = runTest {
    val headings = mutableListOf<Double>()
    val job = collect(headings)

    send(halfRootTwo, 0.0, 0.0, halfRootTwo, headingError = Float.NaN)
    runCurrent()

    assertHeading(0.0, headings.single())
    job.cancel()
  }

  /** Breaks if the source emits raw samples instead of smoothing each one into the last. */
  @Test
  fun laterSamplesAreSmoothed() = runTest {
    val headings = mutableListOf<Double>()
    val job = collect(headings)

    sendUprightFacingNorth()
    sendUprightFacingEast()
    runCurrent()

    assertEquals(2, headings.size)
    assertHeading(90.0 * DEFAULT_HEADING_WEIGHT, headings[1])
    job.cancel()
  }

  /** Breaks if a change in the sensor's accuracy emits a heading or crashes the source. */
  @Test
  fun anAccuracyChangeEmitsNothing() = runTest {
    val headings = mutableListOf<Double>()
    val job = collect(headings)
    val sensor = manager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)

    shadowOf(manager)
        .listeners
        .single()
        .onAccuracyChanged(sensor, SensorManager.SENSOR_STATUS_ACCURACY_LOW)
    runCurrent()

    assertTrue(headings.isEmpty())
    job.cancel()
  }

  /**
   * Breaks if the source uses Android's high status instead of the estimated heading error, repeats
   * the same confidence, or interprets missing estimates as a bad reading.
   */
  @Test
  fun theEstimatedHeadingErrorTellsWhetherTheCompassIsReliable() = runTest {
    val reliable = mutableListOf<Boolean>()
    val job =
        launch(UnconfinedTestDispatcher(testScheduler)) {
          CompassHeadingSource(context).reliable.toList(reliable)
        }

    fun sendEstimate(radians: Float) = send(halfRootTwo, 0.0, 0.0, halfRootTwo, radians)

    sendUprightFacingNorth()
    sendEstimate(-1f)
    sendEstimate(Float.NaN)
    runCurrent()
    assertTrue(reliable.isEmpty())

    sendEstimate(Math.toRadians(25.0).toFloat())
    shadowOf(manager)
        .listeners
        .single()
        .onAccuracyChanged(
            manager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR),
            SensorManager.SENSOR_STATUS_ACCURACY_HIGH,
        )
    listOf(20.0, 15.0, 25.0).forEach { sendEstimate(Math.toRadians(it).toFloat()) }
    runCurrent()

    assertEquals(listOf(false, true, false), reliable)
    job.cancel()
    runCurrent()
    assertTrue(shadowOf(manager).listeners.isEmpty())
  }

  /** Breaks if a phone without the sensor crashes or emits a heading instead of nothing. */
  @Test
  fun aPhoneWithoutTheSensorEmitsNothing() = runTest {
    shadowOf(manager).removeSensor(manager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR))

    val headings = CompassHeadingSource(context).headings.toList()

    assertTrue(headings.isEmpty())
    assertTrue(shadowOf(manager).listeners.isEmpty())
  }

  /**
   * Breaks if a device that gives no sensor service crashes the source instead of emitting nothing.
   */
  @Test
  fun aDeviceWithoutTheSensorServiceEmitsNothing() = runTest {
    val application = mockk<Context>()
    every { application.applicationContext } returns application
    every { application.getSystemService(SensorManager::class.java) } returns null

    val headings = CompassHeadingSource(application).headings.toList()

    assertTrue(headings.isEmpty())
  }

  /**
   * Breaks if the source keeps the context it was built with instead of the application context:
   * built from a screen, it would keep that screen alive after it is closed.
   */
  @Test
  fun theSourceOnlyTakesTheApplicationContextOfTheOneItIsGiven() = runTest {
    val screen = mockk<Context>()
    every { screen.applicationContext } returns context

    val job =
        launch(UnconfinedTestDispatcher(testScheduler)) {
          CompassHeadingSource(screen).headings.toList(mutableListOf())
        }
    job.cancel()

    verify(exactly = 1) { screen.applicationContext }
    confirmVerified(screen)
  }
}
