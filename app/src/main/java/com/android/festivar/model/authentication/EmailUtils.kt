// Co-authored-by: Gemini
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.model.authentication

/** The number of parts of a valid email split at its "@": the local part and the domain. */
private const val EMAIL_PARTS_COUNT = 2

/** The number of characters of the local part left unmasked at its start. */
private const val VISIBLE_LOCAL_PART_LENGTH = 2

/**
 * Masks an email ex: skibidi@toilet.com -> sk*****@toilet.com
 *
 * @param email The email to mask
 * @return The masked email
 */
fun maskEmail(email: String): String {
  val parts = email.split("@")
  if (parts.size != EMAIL_PARTS_COUNT) return email
  val local = parts[0]
  val domain = parts[1]
  val maskedLocal =
      if (local.length <= VISIBLE_LOCAL_PART_LENGTH) {
        local
      } else {
        local.take(VISIBLE_LOCAL_PART_LENGTH) + "*".repeat(local.length - VISIBLE_LOCAL_PART_LENGTH)
      }
  return "$maskedLocal@$domain"
}
