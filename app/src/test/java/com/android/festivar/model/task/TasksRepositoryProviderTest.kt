// Written with the help of an AI coding assistant and reviewed line by line by the author.
package com.android.festivar.model.task

import org.junit.After
import org.junit.Assert.assertSame
import org.junit.Test

class TasksRepositoryProviderTest {
  // The provider is process-wide: undo the assignment so other tests do not inherit it.
  @After fun tearDown() = TasksRepositoryProvider.reset()

  /**
   * Breaks if assigning or reading the repository builds the Firestore one, or does not return the
   * assigned repository.
   */
  @Test
  fun repository_canBeSwappedWithoutTouchingFirestore() {
    val local = TasksRepositoryLocal()

    TasksRepositoryProvider.repository = local

    assertSame(local, TasksRepositoryProvider.repository)
  }
}
