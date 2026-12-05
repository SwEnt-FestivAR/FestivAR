---
co-authored-by: Claude Fable 5.2 <noreply@anthropic.com>
tags: [festivar, announcements]
area: Announcements
---
# Announcements

An announcement is a short message (title, description, priority) published inside one event and shown to every member of that event. Announcements are stored inside the event document, so every screen of this area reads and writes them through the `EventsRepository` of the [[Data repository]]. What a user can do (see, create, edit, pin) depends on their `Role` in the event; visitors can only read.

Links and deletion exist in the model and in the repository, but no screen lets a user add a link or delete an announcement yet.

## Notes

- [[Announcement feed]]: the list of an event's announcements, pinned ones first, then by day, with priority filter chips and the "Add announcement" button.
- [[Announcement details]]: one announcement in full, with its author, its links, the edit button and the "Pin to top" button.
- [[Create announcement]]: the form that publishes a new announcement in an event.
- [[Edit announcement]]: the form that changes the title, description and priority of an existing announcement.
- [[Announcement form]]: the form state, field rules, layout, back handling and priority labels shared by the create and edit screens.
- [[Announcements model]]: the `Announcement` data class, the `EventsRepository` methods for announcements, their Firestore and local implementations, and the role permissions.

## Related

- [[Events]]: the event owns the list of announcements; the Event details screen opens the feed.
- [[Navigation and app shell]]: `announcementGraph` is registered in `MainActivity`.
- [[Shared components]]: `RefreshableStateList`, `FilterChip`, `StatusPill`, `FestivarTextField`, `FestivarChipSelector`, `FestivarDiscardDialog`.
- [[Profile and users]]: the author name on the details screen comes from `UsersRepository`.
