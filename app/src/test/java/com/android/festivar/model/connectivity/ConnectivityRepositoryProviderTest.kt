// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.model.connectivity

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.After
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ConnectivityRepositoryProviderTest {

  @After
  fun tearDown() {
    ConnectivityRepositoryProvider.reset()
  }

  /** Breaks if a repository set by a test is not the one the app uses. */
  @Test
  fun aRepositorySetByATestIsUsed() {
    val fake = FakeConnectivityRepository(online = false)

    ConnectivityRepositoryProvider.repository = fake

    assertSame(fake, ConnectivityRepositoryProvider.repository)
  }

  /** Breaks if reset keeps the repository set by a test. */
  @Test
  fun resetForgetsTheRepositorySetByATest() {
    val fake = FakeConnectivityRepository()
    ConnectivityRepositoryProvider.repository = fake

    ConnectivityRepositoryProvider.reset()

    assertNotSame(fake, ConnectivityRepositoryProvider.repository)
  }

  /** Breaks if init does not build the repository that follows the network of the device. */
  @Test
  fun initBuildsTheAndroidRepository() {
    ConnectivityRepositoryProvider.init(ApplicationProvider.getApplicationContext<Context>())

    assertTrue(ConnectivityRepositoryProvider.repository is ConnectivityRepositoryAndroid)
  }

  /** Breaks if a second init replaces the shared repository, so screens would stop agreeing. */
  @Test
  fun aSecondInitKeepsTheSameRepository() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    ConnectivityRepositoryProvider.init(context)
    val first = ConnectivityRepositoryProvider.repository

    ConnectivityRepositoryProvider.init(context)

    assertSame(first, ConnectivityRepositoryProvider.repository)
  }
}
