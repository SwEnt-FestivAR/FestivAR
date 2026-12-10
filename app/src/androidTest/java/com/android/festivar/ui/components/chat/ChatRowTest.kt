// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.components.chat

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.android.festivar.model.chat.ChatMessage
import com.android.festivar.model.chat.MessageContent
import com.android.festivar.model.user.User
import com.android.festivar.model.voicenote.VoiceNote
import com.android.festivar.ui.theme.AppTheme
import java.time.Duration
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class ChatRowTest {
  @get:Rule val composeTestRule = createComposeRule()

  private val today = LocalDate.of(2026, 10, 19)
  private val sentAt: ZonedDateTime = today.atTime(14, 2).atZone(ZoneId.of("Europe/Zurich"))

  private class Row(
      val tag: String,
      val name: String,
      val last: ChatMessage?,
      val author: User?,
      val own: Boolean = false,
  )

  private fun message(content: MessageContent) = ChatMessage("m", "u", sentAt, content)

  /** The [tag] node of the row tagged [row], from the unmerged tree. */
  private fun part(row: String, tag: String): SemanticsNodeInteraction =
      composeTestRule.onNode(hasTestTag(tag) and hasAnyAncestor(hasTestTag(row)), true)

  /**
   * Breaks if a row does not show its name, if the time comes from the wrong field or shows for a
   * row without message, if the preview loses its sender, shows nothing for a voice message or
   * without message, if a tap is not reported once and only to its own row, or if a row composed
   * with the default modifier, icon and highlight, or a highlighted one, is not drawn or not
   * clickable, or if a row no longer says it is a button to a screen reader.
   */
  @Test
  fun rowShowsItsNameTimeAndPreviewForEachKindOfLastMessage() {
    val clicked = mutableListOf<String>()
    val voice = VoiceNote("v", "https://x/v.m4a", Duration.ofSeconds(4), sentAt, listOf(1f))
    val rows =
        listOf(
            Row("own", "Bar team", message(MessageContent.Text("On my way")), null, true),
            Row("other", "Stage", message(MessageContent.Text("Doors open")), User("u", "Léa")),
            Row("voice", "Crew", message(MessageContent.Voice(voice)), null),
            Row("empty", "Setup", null, null),
        )
    composeTestRule.setContent {
      AppTheme {
        Column {
          rows.forEach {
            if (it.tag == "voice") {
              // Composed with the default modifier, icon and highlight
              Box(Modifier.testTag(it.tag)) {
                ChatRow(it.name, it.last, it.author, it.own, today, { clicked += it.tag })
              }
            } else {
              ChatRow(
                  name = it.name,
                  lastMessage = it.last,
                  lastMessageAuthor = it.author,
                  isLastMessageOwn = it.own,
                  today = today,
                  onClick = { clicked += it.tag },
                  modifier = Modifier.testTag(it.tag),
                  highlighted = it.tag == "other",
              )
            }
          }
        }
      }
    }

    composeTestRule
        .onNodeWithTag("own")
        .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
    part("own", ChatRowTestTags.NAME).assertTextEquals("Bar team")
    part("own", ChatRowTestTags.TIME).assertTextEquals("14:02")
    part("own", ChatRowTestTags.PREVIEW).assertTextEquals("You: On my way")
    part("other", ChatRowTestTags.PREVIEW).assertTextEquals("Léa: Doors open")
    part("voice", ChatRowTestTags.PREVIEW).assertTextEquals("Voice message")
    part("empty", ChatRowTestTags.NAME).assertTextEquals("Setup")
    part("empty", ChatRowTestTags.PREVIEW).assertTextEquals("No messages yet")
    part("empty", ChatRowTestTags.TIME).assertDoesNotExist()

    composeTestRule.onNode(hasTestTag("voice")).performClick()
    assertEquals(listOf("voice"), clicked)
  }
}
