// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
package com.android.festivar.navigation.profile

import android.content.Intent
import androidx.navigation.NavHostController
import androidx.navigation.NavOptionsBuilder
import androidx.navigation.navOptions
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.festivar.SettingsActivity
import com.android.festivar.navigation.AppScreens
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf

@RunWith(AndroidJUnit4::class)
class ProfileNavigatorTest {
  private val navController = mockk<NavHostController>(relaxed = true)
  private val navigator = ProfileNavigator(navController)

  /** Breaks if back from the profile does not pop the back stack. */
  @Test
  fun backClickGoesBackToThePreviousScreen() {
    navigator.onBack()

    verify { navController.popBackStack() }
  }

  /**
   * Breaks if signing out does not open the login with the whole graph popped, so back could return
   * to the app.
   */
  @Test
  fun signedOutNavigatesToLoginAndClearsTheBackStack() {
    val options = slot<NavOptionsBuilder.() -> Unit>()

    navigator.onSignedOut()

    verify { navController.navigate(AppScreens.Login.name, capture(options)) }
    val navOptions = navOptions(options.captured)
    assertEquals(navController.graph.id, navOptions.popUpToId)
    assertTrue(navOptions.isPopUpToInclusive())
  }

  /** Breaks if the settings button does not launch an intent. */
  @Test
  fun settingsClickLaunchesSettingsActivity() {
    var launchedIntent: Intent? = null
    val settingsNavigator = ProfileNavigator(navController) { launchedIntent = it }

    settingsNavigator.onSettingsClick()

    assertNotNull(launchedIntent)
  }

  /**
   * Breaks if the settings button does not start the SettingsActivity from the navigator's context.
   */
  @Test
  fun settingsClickStartsSettingsActivityFromNavigatorContext() {
    val activity = Robolectric.buildActivity(SettingsActivity::class.java).setup().get()
    every { navController.context } returns activity

    navigator.onSettingsClick()

    assertEquals(
        SettingsActivity::class.java.name,
        shadowOf(activity).nextStartedActivity.component?.className,
    )
  }
}
