// Co-authored-by: Claude Fable 5.2 <noreply@anthropic.com>
// Co-authored-by: OpenAI Codex <noreply@openai.com>
package com.android.festivar.model.ar

import android.content.Context
import android.content.ContextWrapper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.ar.core.ArCoreApk
import com.google.ar.core.ArCoreApk.Availability
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements

/** Exercises the application adapter with a fixed answer at the ARCore SDK boundary. */
@RunWith(AndroidJUnit4::class)
@Config(
    instrumentedPackages = ["com.google.ar.core"],
    shadows = [ShadowArCoreAvailability::class],
)
class ArCoreSupportOnDeviceTest {

  @After
  fun clearCheckedContext() {
    ShadowArCoreAvailability.clearCheckedContext()
  }

  /** Breaks if the adapter offers AR when ARCore could not determine availability. */
  @Test
  fun whereArCoreCannotAnswerArIsNotOffered() = runTest {
    val application = ApplicationProvider.getApplicationContext<Context>()

    val answer = ArCoreSupport(application).check()

    assertEquals(ArAvailability.UNKNOWN, answer)
  }

  /** Breaks if the adapter gives ARCore the screen context or reads it again during the check. */
  @Test
  fun theCheckOnlyTakesTheApplicationContextOfTheOneItIsGiven() = runTest {
    val application = ApplicationProvider.getApplicationContext<Context>()
    var applicationContextReads = 0
    val screen =
        object : ContextWrapper(application) {
          override fun getApplicationContext(): Context {
            applicationContextReads++
            return application
          }
        }

    ArCoreSupport(screen).check()

    assertSame(application, ShadowArCoreAvailability.checkedContext)
    assertEquals(1, applicationContextReads)
  }
}

/** Replaces the SDK singleton for these tests, so no Play Services query runs in Robolectric. */
@Implements(value = ArCoreApk::class, isInAndroidSdk = false)
class ShadowArCoreAvailability {
  companion object {
    var checkedContext: Context? = null
      private set

    @JvmStatic
    @Implementation
    fun getInstance(): ArCoreApk =
        object : ArCoreApk() {
          override fun checkAvailability(context: Context): Availability {
            checkedContext = context
            return Availability.UNKNOWN_ERROR
          }
        }

    fun clearCheckedContext() {
      checkedContext = null
    }
  }
}
