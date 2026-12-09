// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.voicenote

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.festivar.ui.components.offline.LocalIsOnline
import com.android.festivar.ui.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The trash of the voice note, online and offline. */
@RunWith(AndroidJUnit4::class)
class VoiceNoteDeleteButtonTest {
  @get:Rule val composeTestRule = createComposeRule()

  private val online = mutableStateOf(true)
  private var clicks = 0

  private fun showTrash() {
    composeTestRule.setContent {
      CompositionLocalProvider(LocalIsOnline provides online.value) {
        AppTheme { VoiceNoteDeleteButton(onClick = { clicks++ }) }
      }
    }
  }

  private fun trash() = composeTestRule.onNodeWithTag(VoiceNoteTestTags.VOICE_NOTE_DELETE)

  /** Breaks if the voice note can still be deleted offline, though its file cannot be. */
  @Test
  fun offline_theTrashIsGreyedOutAndDoesNothing() {
    online.value = false
    showTrash()

    trash().assertIsNotEnabled().performClick()

    assertEquals(0, clicks)
  }

  /** Breaks if the trash is greyed out online, so the owner cannot delete the note. */
  @Test
  fun online_theTrashDeletes() {
    showTrash()

    trash().assertIsEnabled().performClick()

    assertEquals(1, clicks)
  }

  /** Breaks if the trash stays greyed out once the connection comes back. */
  @Test
  fun theTrashDeletesAgainOnceTheConnectionComesBack() {
    online.value = false
    showTrash()

    online.value = true
    composeTestRule.waitForIdle()
    trash().assertIsEnabled().performClick()

    assertEquals(1, clicks)
  }
}
