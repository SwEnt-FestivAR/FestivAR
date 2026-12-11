<!-- Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com> -->
# FestivAR

<p align="center">
  <a href="https://github.com/SwEnt-FestivAR/FestivAR/graphs/contributors"><img src="https://img.shields.io/github/contributors/SwEnt-FestivAR/FestivAR" alt="Contributors"></a>
  <a href="https://github.com/SwEnt-FestivAR/FestivAR/branches"><img src="https://img.shields.io/github/branches/SwEnt-FestivAR/FestivAR" alt="Branches"></a>
  <a href="https://github.com/SwEnt-FestivAR/FestivAR/commits"><img src="https://img.shields.io/github/last-commit/SwEnt-FestivAR/FestivAR" alt="Last Commit"></a>
  <a href="https://github.com/SwEnt-FestivAR/FestivAR/graphs/commit-activity"><img src="https://img.shields.io/github/commit-activity/w/SwEnt-FestivAR/FestivAR" alt="Weekly Commits"></a>
  <a href="https://github.com/SwEnt-FestivAR/FestivAR/graphs/commit-activity"><img src="https://img.shields.io/github/commit-activity/m/SwEnt-FestivAR/FestivAR" alt="Monthly Commits"></a>
</p>

<p align="center">
  <a href="https://github.com/SwEnt-FestivAR/FestivAR/issues"><img src="https://img.shields.io/github/issues/SwEnt-FestivAR/FestivAR?color=red" alt="Issues"></a>
  <a href="https://github.com/SwEnt-FestivAR/FestivAR/issues?q=is%3Aissue+is%3Aclosed"><img src="https://img.shields.io/github/issues-closed/SwEnt-FestivAR/FestivAR?color=brightgreen" alt="Closed Issues"></a>
  <a href="https://github.com/SwEnt-FestivAR/FestivAR/pulls"><img src="https://img.shields.io/github/issues-pr/SwEnt-FestivAR/FestivAR?color=yellow" alt="Pull Requests"></a>
  <a href="https://github.com/SwEnt-FestivAR/FestivAR/pulls?q=is%3Apr+is%3Aclosed"><img src="https://img.shields.io/github/issues-pr-closed/SwEnt-FestivAR/FestivAR?color=brightgreen" alt="Closed Pull Requests"></a>
</p>


## Pitch
FestivAR is an Android app to prepare and run an event with a team of volunteers.

An organizer creates an event and shares its six character code. Volunteers join with the code, and each member has one role in the event. With the right role, members create tasks, take them and mark them done, publish announcements, talk in chats with text, images and voice notes, and attach a voice note to a task. A member deletes one of their own messages by holding it, and moves through a voice note while it plays. A member who may not delete an event can leave it. The forms search a place by name, and a member who may edit a task can also pin it on a map. The map of an event shows the event and the pins of its tasks. Staff and the roles above them open an AR view: it finds the ground through the camera, and a tap on it anchors the layout of the event. Its structures (stages, tents, tables, bars, barriers) stand as boxes at their place, each with its name. With the right role, a member adds or deletes a structure from the AR view. The structures of an event are stored by area, each area with its own layout and anchor, and the AR view shows one area at a time. A pill at the top of the AR view names the area shown and opens the list of areas: a member chooses one there, and with the right role creates, renames or deletes one.

Not in the app yet: placing the structures on the map, picking the place of an event on the map, and anchoring the AR layout with the GPS instead of a tap.

The app is in English and in French, with a light and a dark theme.


---

<p align="center">
  <a href="https://swent-festivar.github.io/Dashboard/" title="Open the FestivAR Dashboard">
    <img src="https://capsule-render.vercel.app/api?type=rect&color=gradient&customColorList=12,20,24&height=110&text=%F0%9F%93%8A%20FestivAR%20Dashboard&fontSize=38&fontColor=ffffff&fontAlignY=42&desc=Live%20project%20metrics%20%E2%80%A2%20Click%20to%20explore%20%E2%86%92&descSize=15&descAlignY=72&animation=fadeIn" alt="FestivAR Dashboard: click to open" width="100%"/>
  </a>
</p>

---

## Split-app model
The app has no server of its own. It uses three Firebase services and two map services.

- **Firebase Authentication**: the accounts.
- **Cloud Firestore**: the users, events, tasks, announcements, chats, and the AR areas and structures. The phone keeps a copy of what it read, for the offline mode.
- **Firebase Storage**: the voice notes and the images (event image, profile picture, chat images).
- **Google Maps SDK**: the map tiles.
- **OpenStreetMap Nominatim**: the search of a place by name, in the location field of the forms.

A screen reads its data when it opens or comes back to the front, and the screens of the chats, of the announcements and the list of events read it again when the connection comes back. Only the AR view follows its data live: a structure or an area added by another member shows there at once. Elsewhere, a change made by another member shows the next time the screen reads.

---

## Multi-user support
A user signs in with a Google account, with an email and a password, or as a guest. A guest can join events but cannot create one, and can turn the guest account into a full one from the profile.

Every member of an event has one role there: visitor, staff, team lead, staff manager, admin or owner. Each role has the rights of the roles below it. A visitor reads the announcements, staff see and take tasks and open the chats and the AR view, a team lead creates tasks and announcements, a staff manager edits the event and changes roles, an admin removes members, and the owner can delete the event. The same user can be owner of one event and visitor of another.

The roles are checked in the app. The Firestore rules do not check them yet (#949).

---

## Sensor use
- **Camera**: the AR view, through ARCore. The app asks for the camera only when AR is opened, and it installs on a phone without ARCore, minus the AR.
- **Microphone**: recording a voice note, on a task or in a chat.
- **Compass**: the AR view reads the rotation vector sensor of the phone to turn the layout towards north, and warns when the compass is unsure.

The app asks for no location permission today, so it does not read the GPS: a place is found by its name or pinned by hand on the map. ARCore uses the motion sensors of the phone for its own tracking.

---

## Offline mode
The app works without a connection on what it loaded before. Firestore keeps what the app read on the phone (up to 250 MB), also after a restart, and offline a screen reads that copy at once. Data never loaded shows a message instead of an endless loading.

Offline, these changes are kept on the phone: creating an event, editing an event, a task, a chat or the profile, creating, taking, giving back and marking done a task, kicking a member or changing a role, and sending a text message. They are sent in order as soon as the connection is back, also after a restart. An action is done again on the latest data of the server, only if it is still possible. An edit is sent only if nobody changed the same item meanwhile.

The actions that need the server are greyed out offline and cannot be tapped: signing in or up, resetting a password, joining an event, the AR view, deleting an event, a task, a chat or a voice note, creating, editing and pinning an announcement, creating a chat, and anything that uploads a file (event image, profile picture, chat image, voice note). A short line under some of them says why.

Not in the app yet: a banner on the screens saying the phone is offline, and telling the user when a change kept offline could not be sent.

---

## Architecture
The app follows MVVM, in one Gradle module (`app`), under `com.android.festivar`.

- **`ui/`**: the screens and their ViewModels, one folder per feature (`event`, `task`, `announcement`, `chat`, `voicenote`, `ar`, `profile`, `authentication`), plus the shared `components` and the `theme`. A screen takes a state and callbacks. Its ViewModel holds the state as a `StateFlow` and is the only one to talk to the model.
- **`navigation/`**: the routes (`AppScreens`), a navigation graph per feature, and the navigators, which decide where each callback of a screen leads.
- **`model/`**: the data classes and the repositories. A ViewModel depends on a repository interface and never imports Firebase.

Key components of the model:

- **Repositories**: `EventsRepository`, `TasksRepository`, `UsersRepository`, `ChatRepository`, `SiteAreasRepository` and `PlacedObjectsRepository` each have a Firestore implementation and an in-memory one. A `...Provider` object gives the one in use, and the tests replace it there.
- **`DataRepository`**: the operations that touch several of them at once, for instance joining an event, which changes the event and the user. It computes every new version first, then writes them, and undoes the writes already done when one fails.
- **Offline** (`model/offline`, `model/connectivity`, `model/firestore`): `ConnectivityRepository` says whether the phone is online, the same answer for every screen. Offline, the reads go to the Firestore cache. A change made offline is kept in `PendingChangesStore`, a file on the phone, and `PendingChangesSync` sends the kept changes in order when the connection is back, each through the replayer of its collection.
- **Files**: `ImageStorage` and the audio storage send the images and the voice notes to Firebase Storage. `AndroidVoiceRecorder` and `AndroidVoicePlayer` record and play the voice notes.
- **Places**: `LocationRepository` searches a place by name, with OpenStreetMap Nominatim.
- **AR** (`model/ar`, `model/map`): where each structure stands around the anchor and which way the layout faces are computed in the model, from the compass heading. `ui/ar/ArCamera.kt` is the only file that talks to ARCore.

The [architecture diagram](https://github.com/SwEnt-FestivAR/FestivAR/wiki/Architecture-Diagram) is in the wiki. The rules an agent or a newcomer must follow are in [AGENTS.md](AGENTS.md), and the notes on each feature are in [festivar-obsidian](festivar-obsidian).

---

## Figma link

- [M1 version](https://www.figma.com/design/FR2FGrLHh8KjltNRZPUfCq/FestivAR?version-id=2410647110045029222&node-id=0-1&p=f&viewport=901%2C205%2C0.05&t=StTiqlcjbYU5XPci-0): the "Userflow" section of the Screens page is the current app. Its prototype starts at Splash.
- [M2 version](https://www.figma.com/design/FR2FGrLHh8KjltNRZPUfCq/FestivAR?version-id=2421086117746163275&node-id=0-1&p=f&viewport=576%2C45%2C0.04&t=cSqpt8L7O71D6z51-0): the "Userflow" section of the Screens page is the current app. Its prototype starts at Splash.
- [M3 version](https://www.figma.com/design/FR2FGrLHh8KjltNRZPUfCq/FestivAR?version-id=2431511506060735933&node-id=0-1&p=f): the "Userflow" section of the Screens page is the current app. Its prototype starts at Splash. The "All screen states" sections show every state in light and dark mode.
- [Whole file](https://www.figma.com/design/FR2FGrLHh8KjltNRZPUfCq/FestivAR?node-id=0-1&t=S9wukb6rD7mKojF4-1)

---

## Prerequisites & Installation

To get a fresh clone of FestivAR up and running, ensure you have installed:

1. **Android Studio** (latest stable version) with:
   - **JDK 21** (Temurin or Android Studio bundled JDK).
   - **Android SDK** (API level 34).
   - An **Android Virtual Device (AVD)** system image (API 34 Google APIs x86_64).
2. **Node.js & Firebase CLI** (required for running Firebase emulators during instrumented tests):
   ```bash
   npm install -g firebase-tools
   ```

### Setup Steps from a Fresh Clone

1. Clone the repository and navigate to the project directory:
   ```bash
   git clone https://github.com/SwEnt-FestivAR/FestivAR.git
   cd FestivAR
   ```
2. Configure your Google Maps API key in `local.properties` as detailed in the [Maps API key](#maps-api-key) section below.
3. Open the project in Android Studio, let Gradle sync complete, and launch an emulator (API 34).
4. Run the app in Android Studio or build it via Gradle:
   ```bash
   ./gradlew assembleDebug
   ```

---

## Building, Testing & Quality Checks

The project uses Gradle for building, formatting, linting, and testing (matching the CI configuration in [.github/workflows/ci.yml](.github/workflows/ci.yml)):

- **Code Formatting Check**:
  ```bash
  ./gradlew ktfmtCheck
  ```
- **Unit Checks & Lint (All unit tests and static analysis)**:
  ```bash
  ./gradlew check
  ```
- **Instrumented Tests with Firebase Emulators**:
  1. Verify the emulator ports configured in [firebase.json](firebase.json) (Auth: `9099`, Firestore: `8080`, Storage: `9199`).
  2. Start the Firebase emulators:
     ```bash
     firebase emulators:start --only auth,firestore,storage
     ```
  3. Run the connected instrumented tests on your running emulator:
     ```bash
     ./gradlew connectedDebugAndroidTest
     ```
- **Generate Coverage Report**:
  ```bash
  ./gradlew jacocoTestReport
  ```

---

## Maps API key
The map needs a Google Maps key to show its tiles. The app builds, runs and passes its tests without one: a placeholder is used and the map stays grey.

- Add the line `MAPS_API_KEY=<key>` to `local.properties` at the root of the project. That file is never committed; ask the team for the key.
- Each git worktree has its own `local.properties`, so each one needs the line.
- CI needs nothing from you: the APK workflow reads the key from the `MAPS_API_KEY` Actions secret.

---

## Contribution Guidelines

### Code Review
Code reviews should follow these [guidelines](https://github.com/swent-epfl/public/blob/main/project/README.md#reviewing-code).
Don't forget to delete branches after merging in main.

---

### New branches should be named following these guidelines:
- New feature: feature/feature-name (ex: feature/map-screen)
- Bugfix: bugfix/short-desc (ex: bugfix/voice-notes-delete-with-tasks)
- Improvements: improvement/short-desc (ex: improvement/refactor)
- Refactors: refactor/short-desc (ex: refactor/organize-files) (only for pure refactorings that have no impact on code, != from improvements)
- Trying things: experiment/desc (ex: experiment/ar-view)
- Tests creation: test/what-is-tested (ex: test/map-gps-loc)


---

### Issues
When creating an issue, make sure to clearly describe the issue and specify the correct labels/types/priority...

---

### Pull requests
Follow the usual commit conventions, as seen in [class](https://drive.google.com/file/d/1JjXkOzGVbd-3MIclaial4zcmi67X0BMc/view).
Add labels as done with issues.

---

<a href="https://github.com/SwEnt-FestivAR/FestivAR/graphs/contributors">
  <img src="https://contrib.rocks/image?repo=SwEnt-FestivAR/FestivAR" alt="Contributors">
</a>
