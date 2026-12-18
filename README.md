# Writhe

A minimal Markdown writing app for Android, in the spirit of iA Writer and Ulysses.

<p>
  <img src="docs/editor-light.png" width="260" alt="Editor, light theme, Mono font">
  <img src="docs/editor-dark.png" width="260" alt="Editor, dark theme, Duo font">
  <img src="docs/editor-focus.png" width="260" alt="Focus mode">
</p>

- Open any folder on your phone (for example a Syncthing folder) and browse its subfolders.
- Write in a plain, distraction-free editor that styles Markdown as you type: `*italic*`
  shows in italics and `**bold**` in bold, with the syntax faded but still visible.
  Headings, strikethrough, code, quotes, lists, checklists and links are styled too.
- Files stay plain `.md` text and are saved automatically as you type.
- Create, rename, move and delete notes and folders.
- Search file names or file contents across the whole library.
- Sort by name or last modified; hide non-text files and dot-files (`.stfolder`, `.stversions`).
- Word and character count, reading time (tap the count under the title to switch).
- Focus mode fades everything but the paragraph you're writing.
- A formatting bar above the keyboard: heading, bold, italic, strikethrough, code, link,
  bullets, checklist, quote, undo and redo. Lists and quotes continue when you press Enter.
- Light and dark themes; iA Writer Mono, Duo and Quattro fonts (or system serif); text size
  and line spacing settings.
- Picks up changes Syncthing makes while the app is in the background.

## Install

Every push to `main` builds an APK with GitHub Actions and publishes it as the
[latest release](../../releases/latest). On your phone, open that page while signed in to
GitHub, download `writhe.apk`, and allow your browser to install apps when Android asks.

Builds from other branches are attached to their workflow run under **Actions** as the
`writhe-apk` artifact (a zip containing the APK).

All builds are signed with the same development key (`keystore/writhe-dev.jks`), so each new
APK installs over the previous one and keeps your settings.

## Build locally

Needs JDK 17+ and the Android SDK (Android Studio installs both).

```bash
./gradlew assembleRelease      # app/build/outputs/apk/release/app-release.apk
./gradlew testReleaseUnitTest  # parser tests, and editor tests (Robolectric)
```

## Code layout

| Path | What it does |
| --- | --- |
| `markdown/MarkdownParser.kt` | Finds the ranges to style; plain Kotlin, unit-tested |
| `ui/editor/MarkdownEditText.kt` | The editor view; re-styles only the spans that changed after each edit |
| `ui/editor/Formatting.kt` | Toolbar actions and list continuation |
| `ui/editor/UndoHistory.kt` | Undo/redo |
| `data/DocStore.kt` | Folder and file access through the Storage Access Framework |
| `ui/AppViewModel.kt` | Navigation, autosave, search |

## Before publishing to the Play Store

- Create a private upload key and stop using the committed development key.
- Choose the final application id (currently `app.writhe`); it can't change after publishing.
- Raise `targetSdk` to whatever Google Play requires at the time.

## Licences

The iA Writer fonts are © Information Architects Inc., based on IBM Plex, and licensed under
the SIL Open Font License 1.1 (see `app/src/main/assets/FONT_LICENSE.md`).
