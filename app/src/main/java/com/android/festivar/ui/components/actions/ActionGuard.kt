// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
package com.android.festivar.ui.components.actions

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import java.util.concurrent.atomic.AtomicBoolean

class ActionGuard {
  private val guarded = AtomicBoolean(false)

  fun run(action: () -> Unit) {
    if (guarded.compareAndSet(false, true)) action()
  }

  fun reset() {
    guarded.set(false)
  }
}

/** Guards an async action against repeated taps while [isRunning]. */
@Composable
fun rememberActionGuard(isRunning: Boolean, action: () -> Unit): () -> Unit {
  val guard = remember { ActionGuard() }
  LaunchedEffect(isRunning) {
    if (!isRunning) guard.reset()
  }
  return remember(isRunning, action) {
    { if (!isRunning) guard.run(action) }
  }
}
