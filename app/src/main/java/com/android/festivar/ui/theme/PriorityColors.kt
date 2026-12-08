// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import com.android.festivar.ui.components.map.isDark

// The colors of the task priority pills, light or dark like the scheme they are read from.

/** The background of a low priority pill. */
val ColorScheme.priorityLowContainer: Color
  get() = if (isDark()) priorityLowContainerDark else priorityLowContainerLight

/** The text of a low priority pill. */
val ColorScheme.onPriorityLowContainer: Color
  get() = if (isDark()) onPriorityLowContainerDark else onPriorityLowContainerLight

/** The background of a medium priority pill. */
val ColorScheme.priorityMediumContainer: Color
  get() = if (isDark()) priorityMediumContainerDark else priorityMediumContainerLight

/** The text of a medium priority pill. */
val ColorScheme.onPriorityMediumContainer: Color
  get() = if (isDark()) onPriorityMediumContainerDark else onPriorityMediumContainerLight

/** The background of a high priority pill. */
val ColorScheme.priorityHighContainer: Color
  get() = if (isDark()) priorityHighContainerDark else priorityHighContainerLight

/** The text of a high priority pill. */
val ColorScheme.onPriorityHighContainer: Color
  get() = if (isDark()) onPriorityHighContainerDark else onPriorityHighContainerLight

/** The background of an urgent priority pill. */
val ColorScheme.priorityUrgentContainer: Color
  get() = if (isDark()) priorityUrgentContainerDark else priorityUrgentContainerLight

/** The text of an urgent priority pill. */
val ColorScheme.onPriorityUrgentContainer: Color
  get() = if (isDark()) onPriorityUrgentContainerDark else onPriorityUrgentContainerLight
