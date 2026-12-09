// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.voicenote

import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteractionsProvider

/** The waveform of a voice note: the only node of the player that gives a progress. */
fun SemanticsNodeInteractionsProvider.waveform() =
    onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.ProgressBarRangeInfo))

/** Matches a waveform that shows [progress] of the note as played, between 0 and 1. */
fun hasProgress(progress: Float) =
    SemanticsMatcher.expectValue(
        SemanticsProperties.ProgressBarRangeInfo,
        ProgressBarRangeInfo(progress, 0f..1f),
    )
