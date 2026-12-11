// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.voicenote

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.android.festivar.R
import com.android.festivar.ui.components.offline.LocalIsOnline
import com.android.festivar.ui.theme.AppTheme
import com.android.festivar.ui.theme.thinBorderWidth
import java.time.Duration

/** The space inside the card at its start, top and bottom. */
private val CardPadding = 10.dp

/** The space inside the card at its end, when an action ends it. */
private val CardEndPaddingWithTrailing = 8.dp

/** The space inside the card at its end, when no action ends it. */
private val CardEndPadding = 14.dp

/** The space between the items of the card. */
private val CardContentSpacing = 12.dp

/** The size of the round buttons of the card: play and delete. */
private val ButtonSize = 40.dp

/**
 * A voice note as the design shows it: the play button, a waveform, the duration and, if there is
 * one, an action of the owner (the trash), all on the same rounded card.
 *
 * While the note plays or is paused, the bars already played are darker and the time elapsed
 * replaces the duration.
 *
 * @param duration The length of the voice note.
 * @param isPlaying Whether it plays now, which changes the icon of the button.
 * @param onTogglePlay Plays the note, or pauses/resumes it.
 * @param enabled Whether the button can be pressed. It is not for a recording that is not uploaded
 *   yet, which has nothing to play.
 * @param waveform The bars of the note, between 0 and 1. The waveform is flat without any.
 * @param position How far the note was played, or `null` if it is neither playing nor paused.
 * @param onSeek Moves the note to a position, when the user lifts the finger from the waveform.
 *   While the finger holds it, the thumb and the time follow the finger. A note that plays keeps
 *   playing, and a paused note stays paused.
 * @param trailing An action at the end of the card, `null` if there is none. The card is narrower
 *   on the right without it (14dp instead of 8dp), as in the design.
 */
@Composable
fun VoiceNotePlayer(
    duration: Duration,
    isPlaying: Boolean,
    onTogglePlay: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    waveform: List<Float> = emptyList(),
    position: Duration? = null,
    onSeek: (Duration) -> Unit = {},
    trailing: (@Composable () -> Unit)? = null,
) {
  // Where the finger holds the waveform, between 0 and 1, or `null` when it does not.
  var heldAt by remember { mutableStateOf<Float?>(null) }
  // The gesture lives as long as the card, so it reads the latest values.
  val currentDuration by rememberUpdatedState(duration)
  val currentOnSeek by rememberUpdatedState(onSeek)
  // The duration is timed by the recorder and the position read by the player from the file, which
  // can be a bit longer: the time never goes past the end of the note.
  val played = position?.coerceAtMost(duration)
  val progress = if (played == null) 0f else played.toMillis().toFloat() / duration.toMillis()
  // A card with nothing to play cannot be moved in.
  val seek =
      if (enabled) {
        Modifier.seekGesture(
            onMove = { heldAt = it },
            onRelease = { fraction ->
              heldAt = null
              if (fraction != null) currentOnSeek(currentDuration.at(fraction))
            },
        )
      } else {
        Modifier
      }
  Row(
      modifier
          .background(MaterialTheme.colorScheme.surfaceContainerLow, MaterialTheme.shapes.medium)
          .border(thinBorderWidth, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.medium)
          .padding(
              start = CardPadding,
              top = CardPadding,
              end = if (trailing != null) CardEndPaddingWithTrailing else CardEndPadding,
              bottom = CardPadding,
          ),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(CardContentSpacing),
  ) {
    PlayButton(isPlaying, enabled, onTogglePlay)
    VoiceWaveform(
        waveform,
        Modifier.weight(1f).then(seek),
        progress = heldAt ?: progress,
        showThumb = enabled,
        isPressed = heldAt != null,
    )
    Text(
        formatVoiceDuration(heldAt?.let { duration.at(it) } ?: played ?: duration),
        // Digits of the same width, so that the waveform keeps its width while the time counts.
        style =
            MaterialTheme.typography.bodySmall.copy(
                fontWeight = FontWeight.SemiBold,
                fontFeatureSettings = "tnum",
            ),
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.testTag(VoiceNoteTestTags.VOICE_NOTE_DURATION),
    )
    trailing?.invoke()
  }
}

/** The time at [fraction] of the note, between 0 (the start) and 1 (the end). */
private fun Duration.at(fraction: Float): Duration =
    Duration.ofMillis((toMillis() * fraction).toLong())

/**
 * Follows the finger on the waveform. [onMove] gets where it is, between 0 and 1, as soon as it
 * touches and while it slides. [onRelease] gets where it was lifted, or `null` if the page took the
 * gesture to scroll, or if the finger stayed still as long as a long press, which holds a chat
 * message to delete it.
 */
private fun Modifier.seekGesture(
    onMove: (Float) -> Unit,
    onRelease: (Float?) -> Unit,
) =
    pointerInput(Unit) {
      // A waveform without width counts as 1 pixel wide: the fraction is never a division by 0.
      fun fractionAt(x: Float) = (x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
      awaitEachGesture {
        val down = awaitFirstDown()
        var fraction = fractionAt(down.position.x)
        onMove(fraction)
        val drag = awaitHorizontalTouchSlopOrCancellation(down.id) { change, _ -> change.consume() }
        if (drag == null) {
          // The finger was lifted without sliding (a tap), held still (a long press), or the page
          // scrolls.
          val up = currentEvent.changes.firstOrNull { it.id == down.id && it.changedToUp() }
          val isTap =
              up != null &&
                  up.uptimeMillis - down.uptimeMillis < viewConfiguration.longPressTimeoutMillis
          onRelease(if (isTap) fraction else null)
          return@awaitEachGesture
        }
        fraction = fractionAt(drag.position.x)
        onMove(fraction)
        val lifted =
            horizontalDrag(drag.id) { change ->
              fraction = fractionAt(change.position.x)
              onMove(fraction)
              change.consume()
            }
        onRelease(if (lifted) fraction else null)
      }
    }

/**
 * The trash of the owner, 40dp like the play button, to put at the end of the player.
 *
 * While the app is offline ([LocalIsOnline]), it is greyed out and does nothing, as the other
 * deletes: the audio file could not be deleted, and the others would not know yet. There is no room
 * to say why under it.
 */
@Composable
internal fun VoiceNoteDeleteButton(onClick: () -> Unit) {
  IconButton(
      onClick = onClick,
      enabled = LocalIsOnline.current,
      modifier = Modifier.size(ButtonSize).testTag(VoiceNoteTestTags.VOICE_NOTE_DELETE),
  ) {
    Icon(
        Icons.Outlined.DeleteOutline,
        contentDescription = stringResource(R.string.voice_note_delete),
    )
  }
}

/** The round button, in the pale lime of the brand, that plays, pauses or resumes the note. */
@Composable
private fun PlayButton(isPlaying: Boolean, enabled: Boolean, onClick: () -> Unit) {
  FilledIconButton(
      onClick = onClick,
      modifier = Modifier.size(ButtonSize).testTag(VoiceNoteTestTags.VOICE_NOTE_PLAY),
      enabled = enabled,
      // A player with nothing to play yet keeps the lime button of the design (the "send
      // confirm" frame), it is only not pressable. The enabled colours are named too: left out,
      // Material draws the icon in the content colour around the button instead.
      colors =
          IconButtonDefaults.filledIconButtonColors(
              containerColor = MaterialTheme.colorScheme.primaryContainer,
              contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
              disabledContainerColor = MaterialTheme.colorScheme.primaryContainer,
              disabledContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
          ),
  ) {
    Icon(
        if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
        contentDescription =
            stringResource(if (isPlaying) R.string.voice_note_pause else R.string.voice_note_play),
    )
  }
}

@Preview(showBackground = true)
@Composable
internal fun VoiceNotePlayerPreview() {
  AppTheme {
    VoiceNotePlayer(
        Duration.ofSeconds(14),
        isPlaying = false,
        onTogglePlay = {},
        Modifier.padding(20.dp),
    )
  }
}

@Preview(showBackground = true)
@Composable
internal fun VoiceNotePlayerPlayingPreview() {
  AppTheme {
    VoiceNotePlayer(
        Duration.ofSeconds(14),
        isPlaying = true,
        onTogglePlay = {},
        Modifier.padding(20.dp),
    )
  }
}

@Preview(showBackground = true)
@Composable
internal fun VoiceNotePlayerWithTrashPreview() {
  AppTheme {
    VoiceNotePlayer(
        Duration.ofSeconds(14),
        isPlaying = false,
        onTogglePlay = {},
        Modifier.padding(20.dp),
        trailing = { VoiceNoteDeleteButton(onClick = {}) },
    )
  }
}
