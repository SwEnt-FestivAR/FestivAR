// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.model.ar

import android.content.Context
import io.mockk.every
import io.mockk.mockk
import org.junit.After
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class ArSupportProviderTest {
  private val context = mockk<Context> { every { applicationContext } returns this@mockk }

  @After
  fun resetTheProvider() {
    ArSupportProvider.override = null
  }

  /** Breaks if the app no longer asks ARCore when no test set a support of its own. */
  @Test
  fun withoutAnOverrideTheSupportIsTheOneOfArCore() {
    assertTrue(ArSupportProvider.of(context) is ArCoreSupport)
  }

  /** Breaks if a support a test set is ignored, or kept after it is set back to `null`. */
  @Test
  fun anOverrideIsUsedUntilItIsCleared() {
    val fake = ArSupport { ArAvailability.SUPPORTED }

    ArSupportProvider.override = fake
    assertSame(fake, ArSupportProvider.of(context))

    ArSupportProvider.override = null
    assertTrue(ArSupportProvider.of(context) is ArCoreSupport)
  }
}
