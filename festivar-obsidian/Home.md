---
co-authored-by: Claude Fable 5.2 <noreply@anthropic.com>
tags: [festivar]
---

<!-- Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com> -->
# FestivAR

FestivAR (`com.android.festivar`) is a Kotlin/Android festival and event manager. In the code as
it is, users create and join events, the members of an event get roles, create tasks and take them
themselves, publish announcements and chat, and the location of an event or a task is shown on a
map. No screen places elements on a plan of the event site (`Task.spot` is stored but no screen sets it)
and no screen assigns a task to another user. The
notes describe the production code as it is on `main` (commit `f7b09acd`, 2026-12-04; `git diff f7b09acd` shows what changed since). Tests are not covered.

The app follows MVVM: `model/` holds the data classes and repositories, `ui/` holds the screens and
their ViewModels, `navigation/` holds the nav graphs. A screen note has these sections, where they apply:
Behaviour, Screen, ViewModel, Model, Navigation, Files. Model and component notes have their own.

## Features

- [[Authentication]]: login, sign-up, forgotten password, the sign-in gate.
- [[Events]]: events overview, create, edit, details, join, roles.
- [[Announcements]]: announcement feed, create, edit, details.
- [[Tasks]]: tasks overview, my tasks, create, edit, details.
- [[Chat]]: my chats, chats overview, create chat, chat details, conversation, image attachments.
- [[Map and AR]]: map cards on event and task details, location search, geometry, AR view.
- [[Voice notes and audio]]: recording, playback and storage of the voice note on a task.
- [[Profile and users]]: profile, settings, the stored `User`.

## Shared code

- [[Navigation and app shell]]: app startup, routes, bottom bar, theme.
- [[Shared components]]: the composables in `ui/components`.
- [[Data repository]]: how repositories reach the ViewModels.
