<p align="center">
  <img src="docs/osmi.svg" alt="Osmi" width="82">
</p>
<h1 align="center">Osmi</h1>
<p align="center">Capture a thought. Turn it into a task. Pick when to be reminded.</p>
<!-- osmi-download:start -->
<p align="center"><strong>Beta</strong> · Android 9+ · Kotlin · Jetpack Compose · Offline · Polish UI</p>

<p align="center">
  <a href="https://github.com/Svazsty/osmi/releases/download/v0.1.6-beta/Osmi-0.1.6-beta.apk" title="Download Osmi 0.1.6 beta APK for Android"><img src="docs/download-apk.svg" alt="Download Osmi 0.1.6 beta APK for Android" width="270"></a>
  <br>
  <sub>2.61 MiB · <a href="https://github.com/Svazsty/osmi/releases/tag/v0.1.6-beta">Installation &amp; release notes</a></sub>
</p>
<!-- osmi-download:end -->

<p align="center">
  <img src="docs/screenshots/tasks.png" alt="Tasks sorted by priority, light theme" width="38%">
  &nbsp;&nbsp;
  <img src="docs/screenshots/ideas.png" alt="Expanded idea, dark theme" width="38%">
</p>

<details>
  <summary>Reminder picker and entry menu</summary>
  <p align="center">
    <img src="docs/screenshots/reminder.png" alt="Calendar with separate hour and minute wheels" width="38%">
    &nbsp;&nbsp;
    <img src="docs/screenshots/menu.png" alt="Copy, share and delete actions in the dark theme" width="38%">
  </p>
</details>

Osmi keeps tasks and ideas in two lists. A few words are enough to save an idea. Tap to read a longer note or change its type when you're ready to act.

- **Capture** text from another app, search a list, or pick up an unfinished draft.
- **Organize** by importance or next reminder. Archive ideas and undo accidental changes.
- **Remember** with multiple alerts per entry. Scroll hours and minutes separately or tap a nearby number. Snooze for 15 minutes or finish a task from its notification.
- **Keep control** with light, dark and system themes. Tasks, ideas and reminders stay on your device unless you export or share them.

### Updates

Install **0.1.7 beta** manually if you are upgrading from 0.1.6 or earlier. Starting with 0.1.7 the GitHub build checks for newer stable and beta APKs at most once a day while you use Osmi. You can turn this off or check manually under **Ustawienia → Aktualizacje**. Notes and reminders work offline.

Update checks contact the public GitHub Releases API. GitHub receives the network request, including your IP address. Osmi sends no entries, reminders or device identifiers. An APK downloads only when you tap **Pobierz i zainstaluj**. Osmi checks its size, SHA-256 digest, application ID, version and signing certificate before handing it to the Android installer. Android may ask you to allow installations from Osmi. You can revoke this permission in system settings.

### Run locally

Open in Android Studio with Android SDK 37.0. The project was built with JDK 25 and the included Gradle wrapper. Select `githubDebug` to run on an emulator. To check the project and build an optimized GitHub preview on Windows, run

```powershell
.\gradlew.bat testGithubDebugUnitTest lintGithubDebug assembleGithubPreview
```

The debug-signed preview is written to `app/build/outputs/apk/github/preview/`. Osmi keeps its original application ID (`pl.svasty.luma`) so existing beta installations can update in place with the same signing key. A build from another machine may use a different key. Back up your entries before uninstalling. A manual JSON backup is plain text and contains your entries and reminders.

The separate `playRelease` variant uses Google Play In-App Updates. It excludes the GitHub updater and the permission to request APK installation. Testing Play delivery requires a Play-distributed build.

For device tests, use a dedicated emulator. Install the GitHub debug build and enable notifications and exact alarms for Osmi to include the reminder test, then run `./gradlew connectedGithubDebugAndroidTest`. The suite checks card spacing during expansion and reversal, navigation, backup, undo, reminder actions and update validation. Without exact alarm access, alerts may arrive late. Future times are stored as instants and shown in local time.

---

### AI-Assisted Software Development

**Svazsty** conceived Osmi, defined the core features and visual direction, chose the name, sketched the logo, and tested the betas on his phone. He directs development and decides which changes to approve.

**OpenAI Codex** researched Android design patterns, proposed interface options, turned the sketch into a vector mark, wrote the Kotlin implementation and documentation, and ran automated tests and emulator checks.
