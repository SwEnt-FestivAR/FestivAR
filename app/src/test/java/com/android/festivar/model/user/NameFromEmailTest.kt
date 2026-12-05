// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.model.user

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NameFromEmailTest {

  /** Breaks if the name and surname are not split on the dot of the email. */
  @Test
  fun splitsNameAndSurnameOnDot() {
    assertEquals("Salim" to "Chaoui", nameAndSurnameFromEmail("salim.chaoui@gmail.com"))
  }

  /** Breaks if an underscore does not split words or the surname words are not joined by spaces. */
  @Test
  fun splitsOnUnderscoreAndJoinsSurnameWords() {
    assertEquals(
        "Jean-Luc" to "De La Fontaine",
        nameAndSurnameFromEmail("jean-luc.de_la.fontaine@example.com"),
    )
  }

  /** Breaks if a word does not get its first letter in uppercase and the rest in lowercase. */
  @Test
  fun capitalizesEachWordAndLowersTheRest() {
    assertEquals("Ada" to "Lovelace", nameAndSurnameFromEmail("ADA.loveLACE@example.com"))
  }

  /** Breaks if an email with a single word does not get the Unknown surname. */
  @Test
  fun usesUnknownSurnameWhenLocalPartHasOneWord() {
    assertEquals("Ada" to UNKNOWN_NAME, nameAndSurnameFromEmail("ada@example.com"))
  }

  /** Breaks if the plus tag or the digits of the email end up in the names. */
  @Test
  fun dropsPlusTagAndDigits() {
    assertEquals("Ada" to "Lovelace", nameAndSurnameFromEmail("ada.lovelace42+news@example.com"))
  }

  /** Breaks if an apostrophe in the email is dropped from the names. */
  @Test
  fun keepsApostrophes() {
    assertEquals("Sean" to "O'neil", nameAndSurnameFromEmail("sean.o'neil@example.com"))
  }

  /** Breaks if a word without any letter ends up in the names. */
  @Test
  fun skipsWordsWithoutLetters() {
    assertEquals("Ada" to "Lovelace", nameAndSurnameFromEmail("123.ada..-.lovelace@example.com"))
  }

  /** Breaks if a hyphen without letters on both sides is kept in the names. */
  @Test
  fun dropsHyphensWithoutLettersAround() {
    assertEquals("Jean-Luc" to UNKNOWN_NAME, nameAndSurnameFromEmail("-jean--luc-@example.com"))
  }

  /** Breaks if an email without any letter does not give Unknown for both names. */
  @Test
  fun usesUnknownForBothWhenNoLetter() {
    assertEquals(UNKNOWN_NAME to UNKNOWN_NAME, nameAndSurnameFromEmail("1234@example.com"))
  }

  /** Breaks if an empty email does not give Unknown for both names. */
  @Test
  fun usesUnknownForBothWhenEmailIsEmpty() {
    assertEquals(UNKNOWN_NAME to UNKNOWN_NAME, nameAndSurnameFromEmail(""))
  }

  /** Breaks if an input without an at sign is not read as a whole local part. */
  @Test
  fun usesWholeInputWhenThereIsNoAt() {
    assertEquals("Ada" to "Lovelace", nameAndSurnameFromEmail("ada.lovelace"))
  }

  /** Breaks if a single word without separator is cut instead of kept as the whole name. */
  @Test
  fun usesTheWholeWordWhenThereIsNoSeparator() {
    assertEquals(
        "Pokemonpokemon" to UNKNOWN_NAME,
        nameAndSurnameFromEmail("pokemonpokemon@gmail.com"),
    )
  }

  /** Breaks if a word after the first one is dropped instead of added to the surname. */
  @Test
  fun putsEveryWordAfterTheFirstInTheSurname() {
    assertEquals("Abcd" to "Abcd Youyou", nameAndSurnameFromEmail("abcd.abcd.youyou@gmail.com"))
  }

  /** Breaks if a word of a single letter is dropped. */
  @Test
  fun keepsSingleLetterWords() {
    assertEquals("J" to "D", nameAndSurnameFromEmail("j.d@example.com"))
  }

  /** Breaks if digits between letters split the word instead of being dropped. */
  @Test
  fun joinsWordsSplitOnlyByDigits() {
    assertEquals("Johndoe" to UNKNOWN_NAME, nameAndSurnameFromEmail("john2doe@example.com"))
  }

  /** Breaks if accented letters are dropped or changed. */
  @Test
  fun keepsAccentedLetters() {
    assertEquals("Élodie" to "Müller", nameAndSurnameFromEmail("élodie.müller@example.com"))
  }

  /**
   * Breaks if an empty local part, or one with only a plus tag, does not give Unknown for both
   * names.
   */
  @Test
  fun usesUnknownForBothWhenLocalPartIsEmpty() {
    assertEquals(UNKNOWN_NAME to UNKNOWN_NAME, nameAndSurnameFromEmail("@example.com"))
    assertEquals(UNKNOWN_NAME to UNKNOWN_NAME, nameAndSurnameFromEmail("+news@example.com"))
  }

  /** Breaks if withNamesFromEmail does not fill blank names from the email. */
  @Test
  fun withNamesFromEmail_fillsBlankNames() {
    val user = User(uid = UID, email = "ada.lovelace@example.com")

    assertEquals(
        user.copy(name = "Ada", surname = "Lovelace"),
        user.withNamesFromEmail(),
    )
  }

  /** Breaks if withNamesFromEmail keeps Unknown names instead of replacing them. */
  @Test
  fun withNamesFromEmail_replacesUnknownNames() {
    val user =
        User(
            uid = UID,
            name = UNKNOWN_NAME,
            surname = UNKNOWN_NAME,
            email = "ada.lovelace@example.com",
        )

    assertEquals(user.copy(name = "Ada", surname = "Lovelace"), user.withNamesFromEmail())
  }

  /** Breaks if withNamesFromEmail overwrites names the user typed. */
  @Test
  fun withNamesFromEmail_keepsTypedNames() {
    val user =
        User(uid = UID, name = "Grace", surname = "Hopper", email = "ada.lovelace@example.com")

    assertEquals(user, user.withNamesFromEmail())
  }

  /**
   * Breaks if withNamesFromEmail overwrites a typed name or surname while filling the missing one.
   */
  @Test
  fun withNamesFromEmail_onlyFillsTheMissingValue() {
    val typedName =
        User(uid = UID, name = "Grace", surname = "", email = "ada.lovelace@example.com")
    val typedSurname =
        User(uid = UID, name = UNKNOWN_NAME, surname = "Hopper", email = "ada.lovelace@example.com")

    assertEquals(typedName.copy(surname = "Lovelace"), typedName.withNamesFromEmail())
    assertEquals(typedSurname.copy(name = "Ada"), typedSurname.withNamesFromEmail())
  }

  /** Breaks if withNamesFromEmail does not give Unknown names to a user without an email. */
  @Test
  fun withNamesFromEmail_usesUnknownWhenEmailIsEmpty() {
    val user = User(uid = UID)

    assertEquals(
        user.copy(name = UNKNOWN_NAME, surname = UNKNOWN_NAME),
        user.withNamesFromEmail(),
    )
  }

  /** Breaks if withNamesFromEmail changes another field than the names. */
  @Test
  fun withNamesFromEmail_keepsOtherFields() {
    val user =
        User(
            uid = UID,
            email = "ada.lovelace@example.com",
            joinedEvents = listOf("event-1"),
            tasksAssigned = listOf("task-1"),
        )

    val named = user.withNamesFromEmail()

    assertEquals(user.joinedEvents, named.joinedEvents)
    assertEquals(user.tasksAssigned, named.tasksAssigned)
    assertEquals(user.email, named.email)
    assertEquals(user.uid, named.uid)
  }

  /** Breaks if a name from the email is blank or has a character the profile screen refuses. */
  @Test
  fun resultOnlyContainsCharactersAllowedByTheProfileScreen() {
    val (name, surname) = nameAndSurnameFromEmail("é.l'a_m-b😀d#a.9@example.com")

    listOf(name, surname).forEach { value ->
      assertTrue(value.isNotBlank())
      assertTrue(value.any(Char::isLetter))
      assertTrue(value.all { it.isLetter() || it == ' ' || it == '-' || it == '\'' || it == '’' })
    }
  }

  private companion object {
    const val UID = "name-from-email-uid"
  }
}
