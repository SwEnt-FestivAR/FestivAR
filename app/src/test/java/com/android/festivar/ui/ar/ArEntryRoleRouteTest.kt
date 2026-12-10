// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.ar

import android.Manifest
import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.festivar.model.ar.ArAvailability
import com.android.festivar.model.ar.ArSupport
import com.android.festivar.model.event.EventsRepositoryLocal
import com.android.festivar.model.event.role.Role
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf

private const val READY = "ready"

/** The way into AR for a user whose role does not let them see it. */
@RunWith(AndroidJUnit4::class)
class ArEntryRoleRouteTest {
  @get:Rule val composeTestRule = createComposeRule()

  private val application = ApplicationProvider.getApplicationContext<Application>()
  private var backs = 0

  /** A lifecycle the test moves by hand, resumed as the screen is when it shows. */
  private val screen =
      object : LifecycleOwner {
        override val lifecycle = LifecycleRegistry.createUnsafe(this)
      }

  /** The route on a phone that can show AR with the camera granted, for [viewModel]. */
  private fun setRoute(viewModel: ArEntryViewModel) {
    shadowOf(application).grantPermissions(Manifest.permission.CAMERA)
    screen.lifecycle.currentState = Lifecycle.State.RESUMED
    composeTestRule.setContent {
      CompositionLocalProvider(LocalLifecycleOwner provides screen) {
        ArEntryRoute(
            onNotNow = {},
            onOpenMap = null,
            onBack = { backs++ },
            ready = { Box(Modifier.testTag(READY)) },
            viewModel = viewModel,
        )
      }
    }
    composeTestRule.waitForIdle()
  }

  /**
   * Breaks if the route of a visitor shows the AR view, or does not leave: a deep link or a stale
   * back stack would open AR with the row hidden. It also breaks if it leaves more than once.
   */
  @Test
  fun aVisitorIsSentBackWithoutSeeingAr() {
    setRoute(arEntry(ArSupport { ArAvailability.SUPPORTED }, Role.VISITOR))

    composeTestRule.onNodeWithTag(READY).assertDoesNotExist()
    assertEquals(1, backs)
  }

  /**
   * Breaks if a staff member whose role is lowered to visitor while the AR view is open keeps it
   * when they come back to it: the route must read the role again each time the screen resumes.
   */
  @Test
  fun aRoleLoweredWhileArIsOpenClosesItWhenTheScreenComesBack() {
    val events = EventsRepositoryLocal(listOf(arEvent(Role.STAFF)))
    setRoute(arEntry(ArSupport { ArAvailability.SUPPORTED }, events))
    composeTestRule.onNodeWithTag(READY).assertExists()
    assertEquals(0, backs)

    runBlocking { events.editEvent(AR_EVENT, arEvent(Role.VISITOR)) }
    composeTestRule.runOnUiThread {
      screen.lifecycle.currentState = Lifecycle.State.STARTED
      screen.lifecycle.currentState = Lifecycle.State.RESUMED
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(READY).assertDoesNotExist()
    assertEquals(1, backs)
  }
}
