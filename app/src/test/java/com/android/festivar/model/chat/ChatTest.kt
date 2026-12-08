// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Gemini <noreply@google.com>
package com.android.festivar.model.chat

import com.android.festivar.model.voicenote.VoiceNote
import java.time.Duration
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatTest {
  private val sentAt = ZonedDateTime.of(2026, 11, 20, 16, 0, 0, 0, ZoneId.of("Europe/Zurich"))

  /** Creates a chat message fixture with configurable IDs, time, and content. */
  private fun message(
      messageId: String = "m1",
      authorId: String = "u1",
      time: ZonedDateTime = sentAt,
      content: MessageContent = MessageContent.Text("Hello"),
  ) = ChatMessage(messageId, authorId, time, content)

  /** Creates a voice note fixture for voice message tests. */
  private fun voiceNote() =
      VoiceNote(
          id = "n1",
          audioUrl = "https://example.com/n1.m4a",
          duration = Duration.ofSeconds(14),
          createdAt = sentAt,
          waveform = listOf(0.25f, 0.5f, 1f),
      )

  /** Runs invalid-input code and verifies its exact exception message. */
  private fun assertInvalid(expectedMessage: String, block: () -> Unit) {
    val exception = assertThrows(IllegalArgumentException::class.java) { block() }
    assertEquals(expectedMessage, exception.message)
  }

  /**
   * Breaks if a chat does not get its default name and empty lists, drops a custom name, or accepts
   * a blank id or a blank or too long name.
   */
  @Test
  fun chatCreationUsesDefaultsAndRejectsBlankIdsAndInvalidNames() {
    assertEquals(DEFAULT_CHAT_NAME, Chat("c1", "e1").name)
    assertEquals("Custom Chat", Chat("c1", "e1", name = "Custom Chat").name)
    assertTrue(Chat("c1", "e1").messages.isEmpty())
    assertTrue(Chat("c1", "e1").members.isEmpty())
    assertInvalid("The chatId cannot be empty.") { Chat(" ", "e1") }
    assertInvalid("The eventId cannot be empty.") { Chat("c1", "") }
    assertInvalid("The chat name cannot be empty.") { Chat("c1", "e1", name = " ") }
    assertInvalid("The chat name cannot exceed $CHAT_NAME_MAX_LENGTH characters.") {
      Chat("c1", "e1", name = "a".repeat(CHAT_NAME_MAX_LENGTH + 1))
    }
  }

  /** Breaks if duplicate message IDs are accepted in Chat. */
  @Test
  fun chatRejectsDuplicateMessageIds() {
    assertInvalid("A messageId is duplicated.") {
      Chat("c1", "e1", messages = listOf(message(), message()))
    }
  }

  /**
   * Breaks if a chat accepts a blank or duplicated member, addMember or removeMember does not add
   * or remove them as it should, or changes the original.
   */
  @Test
  fun chatMemberValidationAndChanges() {
    val alice = "u1"
    val bob = "u2"
    val chat = Chat("c1", "e1", members = listOf(alice))

    assertInvalid("A user is registered twice.") {
      Chat("c1", "e1", members = listOf(alice, alice))
    }
    assertInvalid("The userId cannot be empty.") { Chat("c1", "e1", members = listOf(" ")) }
    assertInvalid("The userId cannot be empty.") { chat.addMember("") }
    assertInvalid("This user is already registered in the chat.") { chat.addMember(alice) }
    assertInvalid("This user is not registered in the chat.") { chat.removeMember("u2") }

    assertEquals(listOf(alice, bob), chat.addMember(bob).members)
    assertEquals(
        emptyList<String>(),
        chat.addMember(bob).removeMember("u1").removeMember("u2").members,
    )
    assertEquals(listOf(alice), chat.members)
  }

  /** Breaks if Chat accepts messages that are not ordered oldest first. */
  @Test
  fun chatRejectsUnsortedMessages() {
    assertInvalid("The messages must be sorted oldest first.") {
      Chat(
          "c1",
          "e1",
          messages = listOf(message("m2", time = sentAt.plusHours(1)), message("m1")),
      )
    }
  }

  /** Breaks if blank chat-message IDs or author IDs are accepted. */
  @Test
  fun chatMessageRejectsBlankIds() {
    assertInvalid("The messageId cannot be empty.") { message(messageId = " ") }
    assertInvalid("The authorId cannot be empty.") { message(authorId = "") }
  }

  /** Breaks if blank text content is accepted. */
  @Test
  fun textContentRejectsBlankText() {
    assertInvalid("The text cannot be empty.") { MessageContent.Text(" \t") }
  }

  /** Breaks if a blank text is refused when it comes with an image, or accepted without one. */
  @Test
  fun textContentAllowsBlankTextWhenImagePresent() {
    val content = MessageContent.Text(text = "   ", imageUrl = "https://example.com/img.png")
    assertEquals("   ", content.text)
    assertEquals("https://example.com/img.png", content.imageUrl)
    assertInvalid("The text cannot be empty.") { MessageContent.Text("   ", null) }
  }

  /**
   * Breaks if addMessage accepts duplicate IDs or an older message is not inserted chronologically.
   */
  @Test
  fun addMessageRejectsDuplicateAndInsertsOlderMessage() {
    val chat = Chat("c1", "e1", messages = listOf(message()))

    assertInvalid("A messageId is duplicated.") { chat.addMessage(message()) }

    val older = message("m0", time = sentAt.minusNanos(1))
    assertEquals(listOf(older, message()), chat.addMessage(older).messages)
  }

  /** Breaks if addMessage changes the original or appends a later message without order. */
  @Test
  fun addMessageAddsAtEndWithoutChangingOriginal() {
    val chat = Chat("c1", "e1", messages = listOf(message()))
    val later = message("m2", time = sentAt.plusHours(1))

    val result = chat.addMessage(later)

    assertEquals(listOf(message(), later), result.messages)
    assertEquals(listOf(message()), chat.messages)
  }

  /** Breaks if addMessage appends a message that belongs between existing messages. */
  @Test
  fun addMessageInsertsMessageInMiddleBySentTime() {
    val first = message("m1", time = sentAt)
    val third = message("m3", time = sentAt.plusHours(2))
    val second = message("m2", time = sentAt.plusHours(1))
    val chat = Chat("c1", "e1", messages = listOf(first, third))

    assertEquals(listOf(first, second, third), chat.addMessage(second).messages)
  }

  /** Breaks if deleteMessage accepts an unknown ID or changes the original chat. */
  @Test
  fun deleteMessageRemovesKnownMessageWithoutChangingOriginal() {
    val chat =
        Chat("c1", "e1", messages = listOf(message(), message("m2", time = sentAt.plusHours(1))))

    assertInvalid("The messageId is unknown.") { chat.deleteMessage("missing") }
    assertEquals(listOf(chat.messages[1]), chat.deleteMessage("m1").messages)
    assertEquals(2, chat.messages.size)
  }

  /** Breaks if text message serialization loses fields or image URLs. */
  /**
   * Breaks if a text message with an image is not stored as an IMAGE with its text and URL, or is
   * not read back the same.
   */
  @Test
  fun textMessageMapRoundTrips() {
    val original =
        message(
            content =
                MessageContent.Text(
                    "Hello",
                    "https://example.com/1.jpg",
                ),
        )

    assertEquals(
        mapOf(
            "messageId" to "m1",
            "authorId" to "u1",
            "sentAt" to sentAt.toString(),
            "type" to "IMAGE",
            "text" to "Hello",
            "imageUrl" to "https://example.com/1.jpg",
        ),
        original.toMap(),
    )
    assertEquals(original, ChatMessage.fromMap(original.toMap()))
  }

  /** Breaks if plain text message serialization without image does not round trip from its map. */
  @Test
  fun plainTextMessageMapRoundTrips() {
    val original = message(content = MessageContent.Text("Hello"))
    assertEquals(original, ChatMessage.fromMap(original.toMap()))
  }

  /** Breaks if voice message serialization loses the voice note or type. */
  @Test
  fun voiceMessageMapRoundTrips() {
    val original = message(content = MessageContent.Voice(voiceNote()))

    assertEquals("VOICE", original.toMap()["type"])
    assertEquals(original, ChatMessage.fromMap(original.toMap()))
  }

  /** Breaks if text messages saved without imageUrl can no longer be read. */
  @Test
  fun textMessageMapDefaultsMissingImageUrl() {
    val original = message(content = MessageContent.Text("Hello"))
    val stored = original.toMap() - "imageUrl"

    assertEquals(original, ChatMessage.fromMap(stored))
  }

  /** Breaks if invalid stored message data is accepted or parsed with a made-up value. */
  @Test
  fun chatMessageMapRejectsInvalidData() {
    val stored = message(content = MessageContent.Text("Hello")).toMap()
    val required = listOf("messageId", "authorId", "sentAt", "type", "text")

    required.forEach { name ->
      assertInvalid("Invalid chat message data: '$name' is missing or invalid.") {
        ChatMessage.fromMap(stored - name)
      }
      assertInvalid("Invalid chat message data: '$name' is missing or invalid.") {
        ChatMessage.fromMap(stored + (name to " "))
      }
    }
    assertInvalid("Invalid chat message data: bad sentAt 'yesterday'.") {
      ChatMessage.fromMap(stored + ("sentAt" to "yesterday"))
    }
    assertInvalid("Invalid chat message data: bad type 'UNKNOWN'.") {
      ChatMessage.fromMap(stored + ("type" to "UNKNOWN"))
    }
    assertInvalid("Invalid chat message data: 'imageUrl' is missing or invalid.") {
      ChatMessage.fromMap(stored + ("imageUrl" to 42))
    }
  }

  /** Breaks if a voice message stored without its voice note is accepted. */
  @Test
  fun chatMessageMapRejectsInvalidVoiceNote() {
    val stored = message(content = MessageContent.Voice(voiceNote())).toMap()

    assertInvalid("Invalid chat message data: 'voiceNote' is missing or invalid.") {
      ChatMessage.fromMap(stored - "voiceNote")
    }
  }

  /**
   * Breaks if a stored message of type IMAGE is refused, or is not read as a text content keeping
   * both its text and its image URL.
   */
  @Test
  fun fromMapParsesImageMessageType() {
    val map =
        mapOf(
            "messageId" to "m1",
            "authorId" to "u1",
            "sentAt" to sentAt.toString(),
            "type" to "IMAGE",
            "text" to "Photo",
            "imageUrl" to "https://example.com/img.png",
        )
    val msg = ChatMessage.fromMap(map)
    assertEquals("m1", msg.messageId)
    val content = msg.content as MessageContent.Text
    assertEquals("Photo", content.text)
    assertEquals("https://example.com/img.png", content.imageUrl)
  }

  /**
   * Breaks if an image message stored without text cannot be read, or does not get an empty text
   * and its image.
   */
  @Test
  fun fromMapDefaultsMissingTextForImageMessageType() {
    val map =
        mapOf(
            "messageId" to "m1",
            "authorId" to "u1",
            "sentAt" to sentAt.toString(),
            "type" to "IMAGE",
            "imageUrl" to "https://example.com/img.png",
        )
    val msg = ChatMessage.fromMap(map)
    val content = msg.content as MessageContent.Text
    assertEquals("", content.text)
    assertEquals("https://example.com/img.png", content.imageUrl)
  }

  /** Breaks if legacy imageUrls storage is no longer reconstructed as an image message. */
  @Test
  fun fromMapReadsLegacyImageUrls() {
    val map =
        mapOf(
            "messageId" to "m1",
            "authorId" to "u1",
            "sentAt" to sentAt.toString(),
            "type" to "TEXT",
            "text" to "Legacy photo",
            "imageUrls" to listOf("https://example.com/legacy.png"),
        )

    val content = (ChatMessage.fromMap(map).content as MessageContent.Text)
    assertEquals("Legacy photo", content.text)
    assertEquals("https://example.com/legacy.png", content.imageUrl)
  }
}
