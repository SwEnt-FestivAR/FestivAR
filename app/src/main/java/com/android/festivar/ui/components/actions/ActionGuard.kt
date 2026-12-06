// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
package com.android.festivar.ui.components.actions

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue

/** Guards an async action against repeated taps while [isRunning]. */
@Composable
fun rememberActionGuard(isRunning: Boolean, action: () -> Unit): () -> Unit {
  var guarded by remember { mutableStateOf(false) }
  LaunchedEffect(isRunning) {
    if (!isRunning) guarded = false
  }
  return remember(isRunning, action) {
    {
      if (!isRunning && !guarded) {
        guarded = true
        action()
      }
    }
  }
}
