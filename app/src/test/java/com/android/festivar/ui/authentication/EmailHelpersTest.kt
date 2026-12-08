// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Gemini
package com.android.festivar.ui.authentication

import com.android.festivar.model.authentication.maskEmail
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EmailHelpersTest {

  /**
   * Breaks if maskEmail does not keep the first two letters and the domain and hide the rest, or
   * changes a text without an at sign.
   */
  @Test
  fun maskEmailWorksCorrectly() {
    assertEquals("sk*****@toilet.com", maskEmail("skibidi@toilet.com"))
    assertEquals("jo**@example.com", maskEmail("john@example.com"))
    assertEquals("ab*@a.co", maskEmail("abc@a.co"))
    assertEquals("ab@example.com", maskEmail("ab@example.com"))
    assertEquals("a@example.com", maskEmail("a@example.com"))
    assertEquals("invalid-email", maskEmail("invalid-email"))
  }

  /** Breaks if isEmailValid returns incorrect results for valid or invalid emails. */
  @Test
  fun isEmailValidWorksCorrectly() {
    assertTrue(isEmailValid("test@example.com"))
    assertTrue(isEmailValid("user.name+tag@sub.domain.co"))
    assertFalse(isEmailValid(""))
    assertFalse(isEmailValid("invalid-email"))
    assertFalse(isEmailValid("test@"))
    assertFalse(isEmailValid("@example.com"))
  }

  /**
   * Breaks if checkPassword or isPasswordValid returns incorrect results for weak or strong
   * passwords.
   */
  @Test
  fun passwordValidationWorksCorrectly() {
    assertNotNull(checkPassword("short"))
    assertNull(checkPassword("validpassword"))
    assertFalse(isPasswordValid("short"))
    assertTrue(isPasswordValid("validpassword"))
  }
}
