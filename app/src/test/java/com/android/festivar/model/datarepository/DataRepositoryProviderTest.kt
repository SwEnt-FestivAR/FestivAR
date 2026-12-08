package com.android.festivar.model.datarepository

// Co-authored-by: Copilot App

import com.android.festivar.model.authentication.FakeAuthRepository
import org.junit.After
import org.junit.Assert.assertSame
import org.junit.Test

class DataRepositoryProviderTest {
  // The provider is process-wide: undo the assignment so other tests do not inherit it.
  @After fun tearDown() = DataRepositoryProvider.reset()

  /**
   * Breaks if assigning or reading the repository builds the Firestore one, or does not return the
   * assigned repository.
   */
  @Test
  fun repository_canBeSwappedWithoutTouchingFirestore() {
    val local = DataRepositoryLocal(FakeAuthRepository())

    DataRepositoryProvider.repository = local

    assertSame(local, DataRepositoryProvider.repository)
  }
}
