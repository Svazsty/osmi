<p align="center">
  <img src="docs/luma.svg" alt="Luma" width="82">
</p>
<h1 align="center">Luma</h1>
<p align="center">Capture a thought. Turn it into a task. Pick when to be reminded.</p>
<p align="center"><strong>Android 9+</strong> · Kotlin · Jetpack Compose · Offline · Polish UI</p>

<p align="center">
  <img src="docs/screenshots/tasks.png" alt="Tasks sorted by priority, light theme" width="38%">
  &nbsp;&nbsp;
  <img src="docs/screenshots/ideas.png" alt="Expanded idea, dark theme" width="38%">
</p>

Luma keeps tasks and ideas in two lists. A few words are enough to save an idea. Tap to read a longer note or change its type when you're ready to act.

- **Capture** text from another app, search a list, or pick up an unfinished draft.
- **Organize** by importance or next reminder. Archive ideas and undo accidental changes.
- **Remember** with multiple alerts per entry. Scroll hours and minutes separately or tap a nearby number. Snooze for 15 minutes or finish a task from its notification.
- **Keep control** with light, dark and system themes. Data stays on the device unless you export or share it.

### Run locally

Open in Android Studio with Android SDK 37.0. The project was built with JDK 25 and the included Gradle wrapper.

```powershell
.\gradlew.bat testDebugUnitTest lintDebug assemblePreview
```

The optimized, debug-signed preview is written to `app/build/outputs/apk/preview/`. Use the same signing key for updates. Back up your entries before uninstalling. A manual JSON backup is plain text and contains your entries and reminders.

For device tests, use a dedicated emulator. Enable notifications and exact alarms for Luma to include the reminder test, then run `./gradlew connectedDebugAndroidTest`. Without exact alarm access, alerts may arrive late. Future times are stored as instants and shown in local time.

---

### AI-Assisted Software Development

**Svazsty** conceived Luma, defined the core features and visual direction, chose the name, and tested the first beta on a phone. He directs development and decides which changes to approve.

**OpenAI Codex** researched Android design patterns, proposed interface options, wrote the Kotlin implementation and documentation, and ran automated tests and emulator checks.
