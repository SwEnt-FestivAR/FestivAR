---
co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
co-authored-by: Claude Fable 5.2 <noreply@anthropic.com>
tags: [festivar, chat]
area: Chat
---
# Chat

Every event has a general chat, created with the event, and any number of named team chats created by members whose role allows it. Event members who may see chats open the list from the event details or from the My chats tab of the bottom bar, read a conversation, and send text messages and images. Chats are stored as one Firestore document each in the `chats` collection, and the conversation is refreshed by polling, not by a listener.

## Notes

- [[My chats]]: the events of the user that have a chat they can see, each with the last message, opened from the My chats tab.
- [[Chats overview]]: the list of an event's chats ("Everyone" and "Your chats"), with the last message of each and the "New chat" button.
- [[Create chat]]: the form to name a chat and choose its members among the event's members.
- [[Chat details]]: the name and members of one chat, with the menu to edit or delete it.
- [[Edit chat]]: the form to rename a chat and change its members.
- [[Chat conversation]]: the message list of one chat, grouped by day, with the input bar to send text.
- [[Chat image attachments]]: picking, uploading, sending and displaying an image in a conversation.
- [[Chat model]]: `Chat`, `ChatMessage`, `MessageContent`, `ChatRepository` and its implementations, and the `ImageStorage` used for images.

## Permissions

| Action | Who |
|---|---|
| See the "Chats" row and the overview | Event members with `Permission.CAN_SEE_CHAT`: `STAFF`, `TEAM_LEAD`, `STAFF_MANAGER`, `ADMIN`, `OWNER`. |
| See the general chat in the overview | Everyone who can see the overview. |
| See a team chat in the overview | Its members only. |
| Create a chat | Event members with `Permission.CAN_CREATE_CHAT`: `STAFF_MANAGER`, `ADMIN`, `OWNER`. |
| Send in a chat | Anyone when the chat has no stored members (the general chat); otherwise its members. |

## Routes

| Destination | Route | Opened from |
|---|---|---|
| My chats | `MyChats` | The My chats tab of the bottom bar. |
| Chats overview | `ChatsOverview/{eventId}` | The "Chats" row of the event details, or a row of My chats. |
| Create chat | `CreateChat/{eventId}` | "New chat" in the overview. |
| Chat conversation | `Chat/{eventId}/{chatId}` | A row of the overview. |
| Chat details | `ChatDetails/{eventId}/{chatId}` | The chat conversation. |
| Edit chat | `EditChat/{chatId}` | "Edit chat" in the chat details. |

All of them are declared in `chatGraph` (`app/src/main/java/com/android/festivar/navigation/chat/ChatNavGraph.kt`), called from `MainActivity`, and wrapped in `RequireSignedIn`.

## Not in the code

- Voice messages are modelled (`MessageContent.Voice`) but no chat screen records, sends or plays one. See [[Voice notes and audio]].
- There is no screen to delete a message, although `ChatRepository` has the method.
- There are no unread counts and no notifications.

## Related

- [[Events]]
- [[Voice notes and audio]]
- [[Profile and users]]
- [[Data repository]]
- [[Shared components]]
- [[Navigation and app shell]]
