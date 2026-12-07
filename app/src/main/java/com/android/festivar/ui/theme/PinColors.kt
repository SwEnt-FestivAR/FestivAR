// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import com.android.festivar.ui.components.map.isDark

// The colors of the task pin chips, light or dark like the scheme they are read from.

/** The chip behind the pin of a task taken by others. */
val ColorScheme.pinTakenContainer: Color
  get() = if (isDark()) pinTakenContainerDark else pinTakenContainerLight

/** The chip behind the pin of a done task. */
val ColorScheme.pinDoneContainer: Color
  get() = if (isDark()) pinDoneContainerDark else pinDoneContainerLight
