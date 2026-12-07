// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.model.event.announcement

import java.time.ZonedDateTime

/** Maximum number of characters of the title of an [Announcement] that is published or edited. */
const val ANNOUNCEMENT_TITLE_MAX_LENGTH = 80

/** Maximum number of characters of the content of an [Announcement] that is published or edited. */
const val ANNOUNCEMENT_CONTENT_MAX_LENGTH = 500

/**
 * Represents an [Announcement] in the FestivAR application. An [Announcement] is something, in the
 * context of an [com.android.festivar.model.event.Event], that provides information that needs to
 * be shared to the members of the [com.android.festivar.model.event.Event].
 *
 * An [Announcement] is immutable: its fields can never be changed. Every "modification" returns a
 * new [Announcement] instead, so the result must be kept as: `announcement =
 * announcement.{function}`.
 *
 * Every new version goes through the `init` block, so the rules below always hold:
 * - [announcementId] is not blank;
 * - [title] is not blank;
 * - [authorId] is not blank;
 * - none of the [links] are blank or duplicates.
 *
 * The limits [ANNOUNCEMENT_TITLE_MAX_LENGTH] and [ANNOUNCEMENT_CONTENT_MAX_LENGTH] are not rules of
 * the `init` block, so that an announcement stored before them stays readable. They are checked
 * where an announcement is published ([requireTextLimits]) or edited ([editTitle], [editContent]).
 *
 * @property announcementId Unique identifier of the [Announcement].
 * @property title Name/subject visible of the [Announcement].
 * @property authorId Unique identifier of the user author of the [Announcement].
 * @property content Free-text content, content-body of the [Announcement].
 * @property priority How urgent and important the [Announcement] is.
 * @property updatedAt Time of the creation of the [Announcement] or of the last modification.
 * @property links Useful links attached to the [Announcement].
 * @property pinned States if the [Announcement] is pinned or not.
 */
data class Announcement(
    val announcementId: String,
    val title: String,
    val authorId: String,
    val content: String = "",
    val priority: AnnouncementPriority = AnnouncementPriority.INFO,
    val updatedAt: ZonedDateTime,
    val links: List<String> = emptyList(),
    val pinned: Boolean = false,
) {

  init {
    require(announcementId.isNotBlank()) { "The announcementId cannot be empty." }
    require(title.isNotBlank()) { "The title cannot be empty." }
    require(authorId.isNotBlank()) { "The authorId cannot be empty." }
    require(links.none { it.isBlank() }) { "A link cannot be empty." }
    require(links.distinct().size == links.size) { "A link is duplicated." }
  }

  /**
   * Checks the limits of the texts of an announcement about to be published. Not a rule of `init`:
   * an announcement stored before the limits must stay readable.
   *
   * @throws IllegalArgumentException if [title] has more than [ANNOUNCEMENT_TITLE_MAX_LENGTH]
   *   characters or [content] more than [ANNOUNCEMENT_CONTENT_MAX_LENGTH].
   */
  fun requireTextLimits() {
    requireTitleWithinLimit(title)
    requireContentWithinLimit(content)
  }

  private fun requireTitleWithinLimit(text: String) =
      require(text.length <= ANNOUNCEMENT_TITLE_MAX_LENGTH) {
        "The title cannot exceed $ANNOUNCEMENT_TITLE_MAX_LENGTH characters."
      }

  private fun requireContentWithinLimit(text: String) =
      require(text.length <= ANNOUNCEMENT_CONTENT_MAX_LENGTH) {
        "The content cannot exceed $ANNOUNCEMENT_CONTENT_MAX_LENGTH characters."
      }

  /**
   * Utility function that checks that a modification at [at] is not before the last one.
   *
   * @param at The time of the modification
   * @throws IllegalArgumentException if [at] strictly before [updatedAt].
   */
  private fun requireValidEditTime(at: ZonedDateTime) =
      require(!at.isBefore(updatedAt)) { "The modification cannot be before the previous one." }

  /**
   * Returns a new version of `this` but with the [title] changed with the given parameter, so an
   * edited version.
   *
   * @param newTitle The new [title] for the edited [Announcement].
   * @param at The time at which the last modification was done.
   * @return The [Announcement] but with [title] replaced by [newTitle] and updated [updatedAt].
   * @throws IllegalArgumentException If the given [newTitle] is empty or has more than
   *   [ANNOUNCEMENT_TITLE_MAX_LENGTH] characters, or if [at] strictly before [updatedAt].
   */
  fun editTitle(newTitle: String, at: ZonedDateTime): Announcement {
    require(newTitle.isNotBlank()) { "The title cannot be empty." }
    requireTitleWithinLimit(newTitle)
    requireValidEditTime(at)
    return copy(title = newTitle, updatedAt = at)
  }

  /**
   * Returns a new version of `this` but with the [content] changed with the given parameter, so an
   * edited version.
   *
   * @param newContent The new [content] for the edited [Announcement].
   * @param at The time at which the last modification was done.
   * @return The [Announcement] but with [content] replaced by [newContent] and updated [updatedAt].
   * @throws IllegalArgumentException if [newContent] has more than
   *   [ANNOUNCEMENT_CONTENT_MAX_LENGTH] characters or if [at] strictly before [updatedAt].
   */
  fun editContent(newContent: String, at: ZonedDateTime): Announcement {
    requireContentWithinLimit(newContent)
    requireValidEditTime(at)
    return copy(content = newContent, updatedAt = at)
  }

  /**
   * Adds a new link to the [Announcement] by returning a version of `this` with [link] added to the
   * [links] list.
   *
   * @param link The link that is going to be added to `this`, to be added to [links] list.
   * @param at The time at which the last modification was done.
   * @return The [Announcement] but with [link] added to it and updated [updatedAt].
   * @throws IllegalArgumentException if the given [link] is blank or if it is a duplicate or if
   *   [at] strictly before [updatedAt].
   */
  fun addLink(link: String, at: ZonedDateTime): Announcement {
    require(link.isNotBlank()) { "A link cannot be empty." }
    require(!links.contains(link)) { "The link already exists." }
    requireValidEditTime(at)
    return copy(links = links + link, updatedAt = at)
  }

  /**
   * Removes a link from the [links] by returning a version of `this` with [link] removed from the
   * [links] list.
   *
   * @param link The link that is going to be removed from `this`, from [links] list.
   * @param at The time at which the last modification was done.
   * @return The [Announcement] but with [link] removed from it and updated [updatedAt].
   * @throws IllegalArgumentException If [link] is not present in the [Announcement] or if [at]
   *   strictly before [updatedAt].
   */
  fun removeLink(link: String, at: ZonedDateTime): Announcement {
    require(links.any { it == link }) { "This link is not present in this Announcement." }
    requireValidEditTime(at)
    return copy(links = links - link, updatedAt = at)
  }

  /**
   * Returns a new version of `this` but with the [priority] changed with the given parameter, so an
   * edited version.
   *
   * @param newPriority The new [priority] for the edited [Announcement].
   * @param at The time at which the last modification was done.
   * @return The [Announcement] but with [priority] replaced by [newPriority] and updated
   *   [updatedAt].
   * @throws IllegalArgumentException if [at] strictly before [updatedAt].
   */
  fun editPriority(newPriority: AnnouncementPriority, at: ZonedDateTime): Announcement {
    requireValidEditTime(at)
    return copy(priority = newPriority, updatedAt = at)
  }

  /**
   * Returns a new version of `this` but with the [links] changed with the given parameter, so an
   * edited version.
   *
   * @param newLinks The new [links] for the edited [Announcement].
   * @param at The time at which the last modification was done.
   * @return The [Announcement] but with [links] replaced by [newLinks] and updated [updatedAt].
   * @throws IllegalArgumentException If the given links are invalid or that there is duplicates or
   *   if [at] strictly before [updatedAt].
   */
  fun editLinks(newLinks: List<String>, at: ZonedDateTime): Announcement {
    require(newLinks.none { it.isBlank() }) { "A link cannot be empty." }
    require(newLinks.distinct().size == newLinks.size) { "A link is duplicated." }
    requireValidEditTime(at)
    return copy(links = newLinks, updatedAt = at)
  }

  /**
   * Returns a new version of `this` but with the [pinned] updated to the opposite of its previous
   * state. Pinning doesn't change [updatedAt].
   *
   * @return The [Announcement] but with [pinned] inversed.
   */
  fun togglePin(): Announcement {
    return copy(pinned = !pinned)
  }

  /**
   * The announcement as the map stored in the database. [priority] is kept as its name and
   * [updatedAt] as ISO text, the same way an event stores its dates.
   */
  fun toMap(): Map<String, Any> =
      mapOf(
          "announcementId" to announcementId,
          "title" to title,
          "authorId" to authorId,
          "content" to content,
          "priority" to priority.name,
          "updatedAt" to updatedAt.toString(),
          "links" to links,
          "pinned" to pinned,
      )

  companion object {
    /**
     * Rebuilds an announcement from a [map] written by [toMap]. Only an absent or null `content`,
     * `links` or `pinned` takes its default value.
     *
     * @throws IllegalArgumentException if a field is missing, has the wrong type or breaks a rule.
     */
    fun fromMap(map: Map<*, *>): Announcement {
      fun <T> field(name: String, value: T?): T =
          requireNotNull(value) { "Invalid announcement data: '$name' is missing or invalid." }

      fun <T> optionalField(name: String, default: T, read: (Any) -> T?): T =
          map[name]?.let { field(name, read(it)) } ?: default

      fun <T> parsed(name: String, parse: (String) -> T): T =
          field(name, map[name] as? String).let {
            try {
              parse(it)
            } catch (e: RuntimeException) {
              throw IllegalArgumentException("Invalid announcement data: bad $name '$it'.", e)
            }
          }

      val links =
          optionalField("links", emptyList()) { value ->
            (value as? List<*>)?.map { field("links", it as? String) }
          }

      return Announcement(
          announcementId = field("announcementId", map["announcementId"] as? String),
          title = field("title", map["title"] as? String),
          authorId = field("authorId", map["authorId"] as? String),
          content = optionalField("content", "") { it as? String },
          priority = parsed("priority", AnnouncementPriority::valueOf),
          updatedAt = parsed("updatedAt", ZonedDateTime::parse),
          links = links,
          pinned = optionalField("pinned", false) { it as? Boolean },
      )
    }
  }
}

/**
 * The [AnnouncementPriority] enum class represents the priority and the urgency of an
 * [Announcement].
 */
enum class AnnouncementPriority {
  INFO,
  WARNING,
  URGENT,
}
