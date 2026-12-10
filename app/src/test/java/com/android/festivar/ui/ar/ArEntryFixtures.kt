// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.ar

import com.android.festivar.model.ar.ArSupport
import com.android.festivar.model.event.Event
import com.android.festivar.model.event.EventsRepository
import com.android.festivar.model.event.EventsRepositoryLocal
import com.android.festivar.model.event.role.Role
import com.android.festivar.model.user.User
import java.time.ZonedDateTime

/** The event whose AR view the tests of the way in open. */
internal const val AR_EVENT = "ar-event"

/** The user who opens it. */
internal const val AR_USER = "ar-user"

private const val AR_OWNER = "ar-owner"

/**
 * The event [AR_EVENT], owned by someone else, where [AR_USER] has [role], or is not a member when
 * [role] is `null`.
 */
internal fun arEvent(role: Role?): Event {
  val start = ZonedDateTime.now().plusDays(1)
  val members = listOfNotNull(User(AR_OWNER), role?.let { User(AR_USER) })
  return Event(
      eventId = AR_EVENT,
      ownerId = AR_OWNER,
      title = "Summer festival",
      members = members,
      roles = mapOf(AR_OWNER to Role.OWNER) + listOfNotNull(role?.let { AR_USER to it }),
      startDate = start,
      endDate = start.plusHours(2),
  )
}

/** The checks before AR for [AR_USER] in [AR_EVENT], read from [events]. */
internal fun arEntry(support: ArSupport, events: EventsRepository): ArEntryViewModel =
    ArEntryViewModel(support, AR_EVENT, AR_USER, events)

/** The checks before AR for [AR_USER] with [role] in [AR_EVENT], a staff member by default. */
internal fun arEntry(support: ArSupport, role: Role? = Role.STAFF): ArEntryViewModel =
    arEntry(support, EventsRepositoryLocal(listOf(arEvent(role))))
