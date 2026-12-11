---
co-authored-by: Claude Fable 5.2 <noreply@anthropic.com>
co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
tags: [festivar, events]
area: Events
---
# Event roles

Every member of an event has exactly one role, and the role decides what the member can do in that event. There are six roles, from visitor to owner. The owner and members with enough rights can change other members' roles and kick members from the members list of [[Event details]]. Roles belong to an event: the same user can be owner of one event and visitor of another.

Roles are checked in the app only: on `main` the Firestore rules let any signed-in user read and write every document, and only `storage.rules` looks at the role, for the voice notes (#949).

## Behaviour

Roles, from lowest to highest (`Role` enum order):

| Role | Label in the app | What it adds |
|---|---|---|
| `VISITOR` | Visitor | `CAN_SEE_ANNOUNCEMENT` only. This is `DEFAULT_ROLE`, given to everyone who joins. |
| `STAFF` | Staff | `CAN_SEE_TASK`, `CAN_TAKE_TASK`, `CAN_MARK_TAKEN_TASK_DONE`, `CAN_SEE_MEMBERS`, `CAN_SEE_CHAT`. |
| `TEAM_LEAD` | Team lead | `CAN_CREATE_TASK`, `CAN_EDIT_OWN_TASK`, `CAN_DELETE_OWN_TASK`, `CAN_EDIT_TASK`, `CAN_DELETE_TASK`, `CAN_ASSIGN_TASK`, `CAN_CREATE_ANNOUNCEMENT`, `CAN_EDIT_OWN_ANNOUNCEMENT`, `CAN_DELETE_OWN_ANNOUNCEMENT`. |
| `STAFF_MANAGER` | Staff manager | `CAN_EDIT_ANNOUNCEMENT`, `CAN_DELETE_ANNOUNCEMENT`, `CAN_EDIT_EVENT`, `CAN_MANAGE_ROLES`, `CAN_CREATE_CHAT`. |
| `ADMIN` | Admin | `CAN_KICK_MEMBER`. |
| `OWNER` | Owner | Every permission, which adds `CAN_DELETE_EVENT` and `CAN_TRANSFER_OWNERSHIP`. |

Each role has all the permissions of the roles below it.

Rules:

- A permission whose name contains `_OWN_` applies only to objects the member owns; the same permission without `_OWN_` applies to every object of the event. A member can act on an object if they have the general permission, or if they own the object and have the `_OWN_` permission.
- There is no permission to see the event itself: every member can.
- Pinning or unpinning an announcement counts as editing it. Closing the event counts as editing it (`CAN_EDIT_EVENT`).
- Domination: role A dominates role B when A has every permission of B and strictly more permissions. With the current sets, each role dominates all the roles below it and no role dominates itself.
- Changing a role (`canManageTo`): the actor needs `CAN_MANAGE_ROLES` and must dominate both the member's current role and the new role. So a staff manager can move members between visitor, staff and team lead; an admin can also give or take staff manager; the owner can also give or take admin. Nobody can change their own role, change the owner's role, or give the owner role.
- Kicking (`canKick`): the actor needs `CAN_KICK_MEMBER` and must dominate the member's role. So an admin can kick everyone below admin and the owner can kick everyone else. Nobody can kick themselves or the owner.
- Assigning a task to another member (`canAssignTask`): the actor needs `CAN_ASSIGN_TASK` and must dominate the assignee's role.
- Marking a task done (`canMarkTaskDone`): the member needs `CAN_MARK_TAKEN_TASK_DONE` and must be one of the task's assignees.
- Transferring ownership (`Event.transferOwnership`): needs `CAN_TRANSFER_OWNERSHIP` (owner only); the new owner must be another member; the previous owner becomes `ADMIN`. No screen in the Events area calls it.
- The event always has exactly one owner, and the owner cannot be removed from the event (`Event.removeMember` refuses it).

Where the Events screens check permissions:

- [[Event details]]: `CAN_EDIT_EVENT` ("Edit event" menu item, and the invitation to set the position of an event without one), `CAN_DELETE_EVENT` (delete), `CAN_SEE_MEMBERS` (members row), `CAN_SEE_TASK` (task count and "See tasks"), `CAN_SEE_CHAT` (chats row), leaving (no permission: every member but the owner, `canLeaveEvent = event.ownerId != currentUserId`, because `Event.removeMember` refuses the owner), `canSetRole` and `canKick` per member. `CAN_MANAGE_ROLES` is computed into `canManageRoles` but the screen relies on the per-member results.
- [[Edit event]]: `CAN_EDIT_EVENT`, at load and again before saving.
- The position screen of an event ([[Event and task maps]]): `CAN_EDIT_EVENT`, at load and again before saving.
- Creating an event does not use roles: it is refused only for anonymous accounts ([[Create event]]).
- The task, announcement and chat permissions are checked by the screens of [[Tasks]], [[Announcements]] and [[Chat]].

## Screen

Roles are displayed by `ui/event/details/RoleDisplay.kt`:

- `Role.labelRes()`: "Owner", "Admin", "Staff manager", "Team lead", "Staff", "Visitor".
- `Role.categoryRes()`: the group headers of the members list: "Owner", "Admins", "Staff managers", "Team leads", "Staff", "Visitors".
- `Role.pillStyle()`: `INK` for the owner, `LIME` for admin and staff manager, `MUTED` for team lead, `OUTLINED` for staff and visitor.
- `RoleBadge(role)`: a `StatusPill` with the label and style. `roleTag(role)`: a `UserTag` with the matching colours for a row of the members list.

The dialogs that change a role or kick a member are described in [[Event details]].

## Model

`model/event/role/Permission.kt`: `enum class Permission` with 23 values: `CAN_SEE_MEMBERS`, `CAN_SEE_TASK`, `CAN_TAKE_TASK`, `CAN_MARK_TAKEN_TASK_DONE`, `CAN_EDIT_OWN_TASK`, `CAN_DELETE_OWN_TASK`, `CAN_EDIT_TASK`, `CAN_DELETE_TASK`, `CAN_CREATE_TASK`, `CAN_ASSIGN_TASK`, `CAN_SEE_ANNOUNCEMENT`, `CAN_EDIT_OWN_ANNOUNCEMENT`, `CAN_DELETE_OWN_ANNOUNCEMENT`, `CAN_EDIT_ANNOUNCEMENT`, `CAN_DELETE_ANNOUNCEMENT`, `CAN_CREATE_ANNOUNCEMENT`, `CAN_SEE_CHAT`, `CAN_CREATE_CHAT`, `CAN_EDIT_EVENT`, `CAN_DELETE_EVENT`, `CAN_MANAGE_ROLES`, `CAN_KICK_MEMBER`, `CAN_TRANSFER_OWNERSHIP`.

`model/event/role/Role.kt`: `enum class Role(val permissions: Set<Permission>)` with:

- `hasPermission(permission)`: the set contains it.
- `dominates(that)`: `permissions.containsAll(that.permissions) && permissions.size > that.permissions.size`.
- `comparable(that)`: one of the two dominates the other.
- `canManageTo(from, to)`: has `CAN_MANAGE_ROLES` and dominates `from` and `to`.
- `canKick(that)`: has `CAN_KICK_MEMBER` and dominates `that`.

`model/event/Event.kt` (role functions on an event):

- `roles: Map<String, Role>` by `User.uid`. Its keys are exactly the members.
- `roleOf(userId)`: the member's role; throws `IllegalArgumentException` for a non-member.
- `canAct(userId, permission)`: `roleOf(userId).hasPermission(permission)`; throws for a non-member.
- `setRole(actorId, userId, newRole)`: requires `canSetRole`, returns a copy with the new role.
- `kickMember(actorId, userId)`: requires `canKick`, then `removeMember(userId)`.
- `transferOwnership(actorId, newOwnerId)`.

`model/event/EventPermissionHandler.kt` (extension functions that only answer a question):

- `Event.canEditTask(userId, task)`, `Event.canDeleteTask(userId, task)`: general or own-task permission; throw if the task belongs to another event.
- `Event.canMarkTaskDone(userId, task)` (also throws if the task belongs to another event), `Event.canAssignTask(actorId, assigneeId)`.
- `Event.canEditAnnouncement(userId, announcement)`, `Event.canDeleteAnnouncement(userId, announcement)`: general or own-announcement permission (the owner of an announcement is its `authorId`); throw if the announcement is not in the event.
- `Event.canSetRole(actorId, userId, newRole)`, `Event.canKick(actorId, userId)`.
- All of them throw `IllegalArgumentException` when a given user is not a member.

Storage: roles are stored in the event document, field `roles`, as a map from user id to the role name (`Role.name`). On read, `EventRepositoryFirebase.repairRoles` (marked TEMPORARY in the code) makes the stored roles match the members: the owner gets `OWNER`, a member without a role or wrongly stored as `OWNER` gets `DEFAULT_ROLE`, and roles of non-members are dropped. See [[Events model]].

## Files

- `app/src/main/java/com/android/festivar/model/event/role/Role.kt`
- `app/src/main/java/com/android/festivar/model/event/role/Permission.kt`
- `app/src/main/java/com/android/festivar/model/event/EventPermissionHandler.kt`
- `app/src/main/java/com/android/festivar/model/event/Event.kt`
- `app/src/main/java/com/android/festivar/ui/event/details/RoleDisplay.kt`

## Related

- [[Events]]
- [[Event details]], [[Edit event]], [[Join event]]
- [[Events model]]
- [[Tasks]], [[Announcements]], [[Chat]], [[Data repository]]
