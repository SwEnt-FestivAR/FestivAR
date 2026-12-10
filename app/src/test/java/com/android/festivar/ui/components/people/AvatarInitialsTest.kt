// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.components.people

import com.android.festivar.model.user.User
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * The initials are built only from the letters of the name and surname. The usual cases (Sara
 * Keller, a single name, blank names) are checked on the drawn avatar in `AvatarTest`.
 */
class AvatarInitialsTest {

  /** Breaks if a hyphen or an apostrophe before the first letter ends up in the initials. */
  @Test
  fun skipsNonLettersAtTheStart() {
    assertEquals("AL", initials(User("u1", name = "-Ana", surname = "'Lou")))
  }

  /** Breaks if a digit ends up in the initials instead of the first two letters after it. */
  @Test
  fun skipsDigits() {
    assertEquals("EV", initials(User("u1", name = "4ever")))
  }

  /** Breaks if a name without letters is used instead of taking both initials from the surname. */
  @Test
  fun aNameWithoutLettersFallsBackToTheSurname() {
    assertEquals("KE", initials(User("u1", name = "123", surname = "Keller")))
  }

  /** Breaks if a name of only punctuation or an emoji gives initials instead of none. */
  @Test
  fun noLetterAtAllGivesNoInitials() {
    assertNull(initials(User("u1", name = "!!")))
    assertNull(initials(User("u1", name = "😀")))
  }

  /** Breaks if accented letters are dropped from the initials or not uppercased. */
  @Test
  fun keepsAccentedLetters() {
    assertEquals("ÉL", initials(User("u1", name = "élodie")))
  }
}
