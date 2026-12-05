---
co-authored-by: Claude Fable 5.2 <noreply@anthropic.com>
tags: [festivar, tasks]
area: Tasks
---
# Tasks

A task is something to do in an event: it has a title, optional times, place, priority and a number of people needed. Members of the event see its tasks, take them, give them back and mark them done; members with the right role create, edit and delete them and attach a voice note. What each user may do is decided by their role in the event (see [[Events]]), and every screen re-checks that role before it writes.

All five destinations are registered by `NavGraphBuilder.taskGraph` in `app/src/main/java/com/android/festivar/navigation/task/TaskNavGraph.kt`, each behind `RequireSignedIn`. All data is read with one-shot calls: the overview, the details and My tasks reload on every resume, the Create task ViewModel reads the event once when it is created, and the Edit task screen loads the task once when it is composed. There are no real-time listeners in this area.

## Notes

- [[Tasks overview]]: the tasks of one event, filtered by chip and search and grouped by day and part of the day, with the "Add task" button.
- [[Task details]]: one task, with take, give back, mark done, edit and delete, the people on it and its map card.
- [[Task voice note]]: recording, sending, playing and deleting the voice note of a task from its details.
- [[Create task]]: the form that adds a task to an event.
- [[Edit task]]: the same form filled with an existing task.
- [[Task form]]: the fields, validation rules, setters, top bar and discard dialog shared by the create and edit screens.
- [[My tasks]]: every task the signed-in user has taken, across events, with status, priority and event filters.
- [[Tasks model]]: `Task`, `Priority`, `TaskSpot`, `TasksRepository`, its Firestore and in-memory implementations and the provider.

## Related

- [[Events]], [[Data repository]], [[Voice notes and audio]], [[Map and AR]], [[Profile and users]], [[Shared components]], [[Navigation and app shell]]
