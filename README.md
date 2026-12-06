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
Our app proposes itself as a centralized event maker and manager, allowing to prepare the spaces.
The main organizers will have the ability to access a map of the location and place elements on it.
This will allow the association's volunteers to know where every table, marquees and every other structure
should be placed. Moreover, it allows to schedule events, to dispatch roles between all the volunteers
and to assign them tasks. A true event manager. As a secondary feature, some parts can be viewable through an AR simulation.


---

<p align="center">
  <a href="https://swent-festivar.github.io/Dashboard/" title="Open the FestivAR Dashboard">
    <img src="https://capsule-render.vercel.app/api?type=rect&color=gradient&customColorList=12,20,24&height=110&text=%F0%9F%93%8A%20FestivAR%20Dashboard&fontSize=38&fontColor=ffffff&fontAlignY=42&desc=Live%20project%20metrics%20%E2%80%A2%20Click%20to%20explore%20%E2%86%92&descSize=15&descAlignY=72&animation=fadeIn" alt="FestivAR Dashboard: click to open" width="100%"/>
  </a>
</p>

---

## Split-app model
We intend to use Firebase cloud service, allowing to handle the management of different accounts containing each user's schedules. The map and information on the event will also be stored with Firebase. This will make each user able to see changes in real time.

---

## Multi-user support
The multi-user support will be supported by Firebase and using google accounts. This will give each user different permissions to modify or just see the event's layout depending on their given role in the association.

---

## Sensor use
The camera will be used for the AR preview and navigation in the event.
The GPS will be used to have better precision in the AR and to access a map of the event.
The gyroscope will be used for the AR.

---

## Offline mode
In offline mode, the app will display cached tasks and schedules for the organizers and let them access the event's map. The AR layout will also be cached.
The app will also be able to load the event from a local file.

---

## Figma link

- [M1 version](https://www.figma.com/design/FR2FGrLHh8KjltNRZPUfCq/FestivAR?version-id=2410647110045029222&node-id=0-1&p=f&viewport=901%2C205%2C0.05&t=StTiqlcjbYU5XPci-0): the "Userflow" section of the Screens page is the current app. Its prototype starts at Splash.
- [M2 version](https://www.figma.com/design/FR2FGrLHh8KjltNRZPUfCq/FestivAR?version-id=2421086117746163275&node-id=0-1&p=f&viewport=576%2C45%2C0.04&t=cSqpt8L7O71D6z51-0): the "Userflow" section of the Screens page is the current app. Its prototype starts at Splash.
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

## Code Review
Code reviews should follow these [guidelines](https://github.com/swent-epfl/public/blob/main/project/README.md#reviewing-code).
Don't forget to delete branches after merging in main.

---

## New branches should be named following these guidelines:
- New feature: feature/feature-name (ex: feature/map-screen)
- Bugfix: bugfix/short-desc (ex: bugfix/voice-notes-delete-with-tasks)
- Improvements: improvement/short-desc (ex: improvement/refactor)
- Refactors: refactor/short-desc (ex: refactor/organize-files) (only for pure refactorings that have no impact on code, != from improvements)
- Trying things: experiment/desc (ex: experiment/ar-view)
- Tests creation: test/what-is-tested (ex: test/map-gps-loc)


---

## Issues
When creating an issue, make sure to clearly describe the issue and specify the correct labels/types/priority...

---

## Pull requests
Follow the usual commit conventions, as seen in [class](https://drive.google.com/file/d/1JjXkOzGVbd-3MIclaial4zcmi67X0BMc/view).
Add labels as done with issues.

---

<a href="https://github.com/SwEnt-FestivAR/FestivAR/graphs/contributors">
  <img src="https://contrib.rocks/image?repo=SwEnt-FestivAR/FestivAR" alt="Contributors">
</a>
