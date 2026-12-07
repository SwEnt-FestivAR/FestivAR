// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.model.connectivity

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.After
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

// Robolectric gives the Context that init needs.
@RunWith(AndroidJUnit4::class)
class ConnectivityRepositoryProviderTest {
  // The provider is process-wide: undo the assignment so other tests do not inherit it.
  @After fun tearDown() = ConnectivityRepositoryProvider.reset()

  /** Breaks if the provider builds a new repository per read, so screens would stop agreeing. */
  @Test
  fun repository_isTheSameInstanceForAllUsers() {
    assertSame(ConnectivityRepositoryProvider.repository, ConnectivityRepositoryProvider.repository)
  }

  /** Breaks if a repository assigned by a test is not the one returned. */
  @Test
  fun repository_canBeReplaced() {
    val local = ConnectivityRepositoryLocal(online = false)

    ConnectivityRepositoryProvider.repository = local

    assertSame(local, ConnectivityRepositoryProvider.repository)
  }

  /** Breaks if reset does not bring back the repository used before the assignment. */
  @Test
  fun reset_goesBackToTheSharedRepository() {
    val shared = ConnectivityRepositoryProvider.repository
    ConnectivityRepositoryProvider.repository = ConnectivityRepositoryLocal()

    ConnectivityRepositoryProvider.reset()

    assertSame(shared, ConnectivityRepositoryProvider.repository)
  }

  /** Breaks if, before init, the app does not count as online, as when nothing listens yet. */
  @Test
  fun beforeInitTheAppIsOnline() {
    // Another test may have called init already: hide its repository for this test only.
    val built =
        ConnectivityRepositoryProvider::class.java.getDeclaredField("androidRepository").apply {
          isAccessible = true
        }
    val previous = built.get(ConnectivityRepositoryProvider)
    built.set(ConnectivityRepositoryProvider, null)
    try {
      val repository = ConnectivityRepositoryProvider.repository
      assertTrue(repository is ConnectivityRepositoryLocal && repository.isOnline.value)
    } finally {
      built.set(ConnectivityRepositoryProvider, previous)
    }
  }

  /** Breaks if init does not build the repository that follows the network of the device. */
  @Test
  fun init_buildsTheAndroidRepository() {
    ConnectivityRepositoryProvider.init(ApplicationProvider.getApplicationContext<Context>())

    assertTrue(ConnectivityRepositoryProvider.repository is ConnectivityRepositoryAndroid)
  }

  /** Breaks if a second init replaces the shared repository, so screens would stop agreeing. */
  @Test
  fun init_calledTwiceKeepsTheSameRepository() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    ConnectivityRepositoryProvider.init(context)
    val first = ConnectivityRepositoryProvider.repository

    ConnectivityRepositoryProvider.init(context)

    assertSame(first, ConnectivityRepositoryProvider.repository)
  }
}
