---
co-authored-by: Claude Fable 5.2 <noreply@anthropic.com>
tags: [festivar, events]
area: Events
---

<!-- Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com> -->
# Events

An event (`Event`) is the central object of FestivAR: a festival, concert or any organised meeting with a title, dates, an optional location and image, members with roles, tasks, announcements and chats. This area covers the screens that list, create, join, show and edit events, the role and permission rules that decide what each member can do, and the repository that stores events in the Firestore collection `events`. All five screens are registered in `eventGraph` (`navigation/event/EventNavGraph.kt`) and are wrapped in `RequireSignedIn`. `eventGraph` also registers the AR view destination (`AppScreens.Ar`), opened from the event details screen and wrapped in `RequireSignedIn` too.

## Notes

- [[Events overview]]: the home list of the user's events, split into Ongoing, Upcoming and Past, with the Join and Create buttons.
- [[Create event]]: the form that creates a new event with the signed-in user as owner and first member.
- [[Edit event]]: the form that changes the title, dates, location and notes of an existing event (needs `CAN_EDIT_EVENT`).
- [[Event form and image handling]]: the code shared by the create and edit forms: `EventFields`, `EventFormViewModel`, the validation helpers and `EventImageHandler`.
- [[Join event]]: joining an event with the six character code shown on its details screen.
- [[Event details]]: the page of one event: summary, join code, links to announcements, chats, AR and tasks, the members list with role changes and kicks, deleting the event (owner) and leaving it (every other member, with `DataRepository.quitEvent`).
- [[Event roles]]: the six roles, the permission each one has, the domination rule, and where each permission is checked.
- [[Events model]]: the `Event` data class and its invariants, `EventsRepository`, its Firestore and in-memory implementations, and `EventsRepositoryProvider`.

## Related

- [[Data repository]]: `createEvent`, `joinEvent`, `deleteEvent`, `changeRole` and `kickMember` keep events, tasks and users consistent.
- [[Announcements]], [[Tasks]], [[Chat]], [[Map and AR]]: reached from the event details screen.
- [[Navigation and app shell]], [[Shared components]], [[Profile and users]], [[Authentication]]
