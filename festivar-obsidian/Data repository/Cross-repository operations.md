---
co-authored-by: Claude Fable 5.2 <noreply@anthropic.com>
tags: [festivar, data-repository]
area: Data repository
---
# Cross-repository operations

<!-- Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com> -->

The `DataRepository` interface implements twelve public `suspend` methods that change several repositories in one call, so that events, tasks, users and chats stay consistent with each other (for example, a member of an event always lists that event in `User.joinedEvents`). They are default methods of the interface, shared by `DataRepositoryFirebase` and `DataRepositoryLocal`. Each one reads first, computes every new value, then writes step by step and undoes the completed writes if a later one fails.

## The two phases

Every operation follows the same structure:

1. **Read and compute.** It reads the current objects from the repositories and builds every new version with the model's own functions (`event.addTask`, `user.addJoinedEvent`, `task.addAssignee`, ...). A rule broken at this point (an unknown id, a full or completed task, a user who is already a member) throws before anything is written.
2. **Write with an undo list.** It creates `val undoProcess = ArrayDeque<suspend () -> Unit>()`. After each successful write it adds, at the front, a lambda that restores the previous state. If a write throws an `Exception`, the `catch` block calls `rollback(undoProcess, e)` and then rethrows `e`.

### `rollback`

`rollback(undoProcess, cause)` is a private method of the interface.

- It runs inside `withContext(NonCancellable)`, so the undos run even if the calling coroutine was cancelled.
- It runs every undo, in list order (last write first), and collects the failures with `runCatching`; one failed undo does not stop the others.
- If every undo succeeded, it returns and the operation rethrows the original exception.
- If at least one undo failed, it throws `DataInconsistencyException("Operation failed and could not be fully undone", cause)`, with each undo failure added as a suppressed exception. In that case the original exception is not rethrown directly; it is the `cause`.

`DataInconsistencyException` extends `IllegalStateException`. No file in `app/src/main` outside this package refers to it by name.

### Limits stated in the code

- The undo is not a transaction. It writes back the versions read in phase 1, so a change made by someone else between the read and the undo can be overwritten.
- If an undo fails, the stored data stays inconsistent.
- Only `Exception` is caught. A cancellation that arrives during a write is a `CancellationException`, which is an `Exception`, so it also triggers the rollback before being rethrown.

## Operations

"Callers" lists the calls found in `app/src/main/.../ui`.

| Method | Reads | Writes, in order | Callers |
|---|---|---|---|
| `addTask(task)` | the event `task.eventId`; the owner and the assignees (deduplicated) | `tasksRepository.addTask`; `eventsRepository.editEvent` with `event.addTask(task)`; each user with `addAssignedTask(task.taskId)` | `CreateTaskViewModel` |
| `deleteTask(taskId)` | the task; its event; the assignees other than the owner; the owner | `tasksRepository.deleteTask`; `editEvent` with `event.removeTask(taskId)`; each assignee with `removeAssignedTask`; the owner | `TaskDetailsViewModel`, `TaskOverviewViewModel` |
| `createEvent(event)` | the users in `event.members` | `eventsRepository.addEvent`; if `chatRepository` is not null, `addChat(Chat(chatId, eventId))` for each id in `event.chatIds`; each member with `addJoinedEvent(event.eventId)` | `CreateEventViewModel` |
| `deleteEvent(eventId)` | the event; `tasksRepository.getAllTasks(eventId)`; the members | `eventsRepository.deleteEvent`; `tasksRepository.deleteTask` for each task (not the `deleteTask` of this interface); if `chatRepository` is not null, `chatRepository.getChat` then `chatRepository.deleteChat` for each id in `event.chatIds`; each member updated | `EventDetailsViewModel` |
| `createChat(chat)` | the event `chat.eventId` | `chatRepository.addChat`; `editEvent` with `event.addChatId(chat.chatId)` | `CreateChatViewModel` |
| `deleteChat(chatId)` | the chat; its event | `chatRepository.deleteChat`; `editEvent` with `event.removeChatId(chatId)` | no caller in `app/src/main` |
| `joinEvent(eventId, userId)` | the event; the user | `editEvent` with `event.addMember(newUser)`; `editUser` with `user.addJoinedEvent(eventId)` | `JoinEventViewModel` (2 call sites) |
| `quitEvent(eventId, userId)` | the event; the user; all tasks of the event | `editEvent`; `editTask` for each task that changed; `editUser` (the last two through `editTasksAndUser`) | `EventDetailsViewModel.leaveEvent` (a member leaving), and `kickMember` |
| `kickMember(eventId, actorId, userId)` | the event | calls `quitEvent(eventId, userId)` after the permission check | `EventDetailsViewModel` |
| `changeRole(eventId, actorId, userId, newRole)` | the event; if `newRole` loses the task permissions, the user and all tasks of the event | `editEvent` with `event.setRole(...)`; if `newRole` loses the task permissions, also `editTask` for each task that changed and `editUser` (through `editTasksAndUser`) | `EventDetailsViewModel` |
| `joinTask(taskId, userId)` | the task; the user; the task's event | `editEvent`; `editTask`; `editUser` (through `changeAssignment`) | `TaskDetailsViewModel` |
| `quitTask(taskId, userId)` | the task; the user; the task's event | `editEvent`; `editTask`; `editUser` (through `changeAssignment`) | `TaskDetailsViewModel` |

Three private helpers do the repeated writes:

- `editUsers(users, newUsers, undoProcess)` writes each new user and registers its undo.
- `editTasksAndUser(tasks, newTasks, user, newUser, undoProcess)` writes each task that differs from its current version, then the user (always, even when unchanged), and registers each undo. It has no `try` of its own: the caller writes the event first and runs `rollback`. Used by `quitEvent` and `changeRole`.
- `changeAssignment(event, newEvent, task, newTask, user, newUser)` writes event, task and user for `joinTask` and `quitTask` with its own undo list.

## Details and rules per operation

### `addTask`
- Does not check that the owner and the assignees are members of the event; the KDoc makes the caller responsible.
- Throws `NoSuchElementException` if the event, the owner or an assignee does not exist, and `IllegalArgumentException` if the task already exists, is already in the event, or is already in a user's `tasksAssigned`.

### `deleteTask`
- The owner is handled separately from the other assignees: if the owner no longer lists the task in `tasksAssigned` (for example after `quitTask` or `quitEvent`), the owner is left unchanged. The owner is still written back with `editUser`, even when unchanged.
- An assignee who is not the owner and does not list the task makes `removeAssignedTask` throw `IllegalArgumentException`.

### `createEvent`
- Starts with `require(event.tasks.isEmpty())`: an event is created without tasks, and tasks are added afterwards with `addTask`.
- The chats created for `event.chatIds` contain only `chatId` and `eventId`; the other `Chat` fields keep their defaults.

### `deleteEvent`
- For each member it removes every task of the event that the member lists in `tasksAssigned`, then removes the event from `joinedEvents`.
- Only members are updated. A user who is assigned to one of the tasks without being a member keeps the deleted task in `tasksAssigned` (stated in the KDoc).
- A chat id of the event that has no stored chat is skipped: `NoSuchElementException` from `getChat` is caught, with the comment that events stored before `chatIds` existed may have no linked chat. The same `try` also contains the `deleteChat` call, so a `NoSuchElementException` thrown there is skipped in the same way.

### `createChat` and `deleteChat`
- Both throw `IllegalStateException("Chat repository is not configured.")` when `chatRepository` is null.
- `createChat` requires every id in `chat.members` to be a member of the event, otherwise `IllegalArgumentException("Every chat member must belong to its event.")`. `event.addChatId` also throws `IllegalArgumentException` when the chat id is blank or already linked to the event.
- `deleteChat` throws `IllegalArgumentException` when the event does not list the chat id (`event.removeChatId`); its KDoc does not mention this case.

### `joinEvent`
- The member added to the event is the new version of the user, the one that already lists the event.
- Throws `IllegalArgumentException` if the user is already a member.

### `quitEvent`
- Removes the user from the assignees of every task of the event that lists them.
- The stored event's `tasks` are replaced by the tasks read from `tasksRepository` (`event.copy(tasks = newTasks)`), then the member is removed with `removeMember(userId)`.
- The user stays the owner of the tasks they created (`Task.ownerId` is not changed), but those tasks are removed from the user's `tasksAssigned` if listed.
- Throws `IllegalArgumentException` if the user is not a member of the event or is its owner (from the model functions).

### `kickMember`
- Reads the event and checks `event.canKick(actorId, userId)` before any write; otherwise `IllegalArgumentException("This member cannot kick this user.")`. The KDoc says the actor's role must have the permission to kick and be strictly above the role of the kicked member, and that the Firestore rules check it again on the server. They do not yet: `firestore.rules` lets any signed-in user write any document, so `Event.canKick` is only checked in the app (#949).
- Then it calls `quitEvent`, which reads the event a second time.

### `changeRole`
- Reads the event and calls `event.setRole(actorId, userId, newRole)` before any write. `setRole` requires `canSetRole`, otherwise `IllegalArgumentException("This member cannot give this role to this user.")`. Like `canKick`, this is only checked in the app (#949).
- If `newRole` has both `CAN_SEE_TASK` and `CAN_TAKE_TASK` (a promotion, or a change between staff roles), only the event is written, with the new role. No task or user is read or written.
- If `newRole` lacks one of them (today only `VISITOR`; both are checked in case the roles change), it then reads the user and `tasksRepository.getAllTasks(eventId)`, and:
  - removes the user from the assignees of every task that lists them, in `tasksRepository` and in the event (`event.copy(tasks = newTasks)`, as in `quitEvent`);
  - removes from the user's `tasksAssigned` only the tasks they were assigned to. A task they own without being assigned stays listed, but My Tasks does not show it, since it only shows the tasks the user is assigned to;
  - never changes `Task.ownerId`.
- Writes the event, then the tasks and the user through `editTasksAndUser`. A failed write undoes the earlier ones, including the role change, with `rollback`.
- Unlike `quitEvent`, the member stays in the event and keeps the event in `joinedEvents`.

### `joinTask` and `quitTask`
- `joinTask` calls `task.addAssignee(user)`. It throws `IllegalStateException` if the task is completed or full and `IllegalArgumentException` if the user is already assigned. If the user already lists the task (for example its owner), `tasksAssigned` is left unchanged. It does not check that the user is a member of the event.
- `quitTask` removes the user from the assignees and the task from `tasksAssigned`, even if the user is the task's owner. It throws `IllegalArgumentException` if the user is not assigned or does not list the task.
- Both replace the task inside `event.tasks` with the new version (`event.tasks.map { if (it.taskId == taskId) newTask else it }`), so the `Event` in memory and `EventsRepositoryLocal` hold the new version of the task. In Firestore there is no copy to update: the event document stores only the ids of its tasks (`"tasks" to event.tasks.map { it.taskId }` in `EventRepositoryFirebase`), and each task is read again from `tasks`.

## Files

- `app/src/main/java/com/android/festivar/model/datarepository/DataRepository.kt`

## Related

- [[Data repository]]
- [[Events]]
- [[Tasks]]
- [[Chat]]
- [[Profile and users]]
