// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.festivar.model.offline.PendingChangesSyncProvider
import org.junit.After
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric

/** Under Robolectric, where Firebase is not started, as in every unit test. */
@RunWith(AndroidJUnit4::class)
class MainActivityStartTest {
  @Before
  fun setUp() {
    PendingChangesSyncProvider.reset()
  }

  @After
  fun tearDown() {
    PendingChangesSyncProvider.reset()
  }

  /** Breaks if the app starts the sync without Firebase, which it needs to send the changes. */
  @Test
  fun withoutFirebase_theAppStartsWithoutTheSync() {
    Robolectric.buildActivity(MainActivity::class.java).create()

    assertNull(PendingChangesSyncProvider.sync)
  }
}
