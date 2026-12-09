// Co-authored-by: Claude Fable 5.2 <noreply@anthropic.com>
package com.android.festivar.ui.task.details

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onAllNodesWithTag

/**
 * Whether the task details show [title]. The title tag is matched with its text, because a task
 * form that is leaving still holds the same text in its field.
 */
fun ComposeTestRule.taskDetailsShow(title: String): Boolean =
    onAllNodesWithTag(TaskDetailsScreenTestTags.TITLE).fetchSemanticsNodes().any {
      it.config.getOrNull(SemanticsProperties.Text)?.joinToString("") == title
    }
