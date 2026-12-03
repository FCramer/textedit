# Text Editor

A desktop-style text and code editor for Android, built for tablets with a hardware keyboard.
It has tabs, syntax highlighting and familiar keyboard shortcuts, and it uses Material 3 Expressive.

## Features

- **Tabs.** Open and switch between several files. Open tabs and unsaved changes are kept even if Android kills the app.
- **Opens files from other apps.** Text, JSON, JavaScript, XML, shell and Python files can be opened from a file manager or with "Open with".
- **Syntax highlighting** for:
  - Python
  - JavaScript/TypeScript
  - JSON
  - HTML
  - XML
  - CSS/SCSS/Less
  - Markdown, including highlighted fenced code blocks
  - Bash
  - Java
  - C/C++/Objective-C
  - LaTeX

  The language comes from the file extension, or from the shebang line (`#!/usr/bin/env python3`).
- **Editing:** auto-indent, closing brackets and quotes are added automatically, indent/outdent of whole lines, and moving lines up or down.
- **Find and replace.** The find panel floats over the editor.
- **Go to line, zoom and printing.**
- **Settings:**
  - light, dark or system theme, with optional dynamic color
  - line numbers
  - current-line highlight
  - line wrapping
  - spell check
  - spaces or tabs and tab width
  - editor font: the bundled Adwaita Mono, a system font, or your own imported font

## Keyboard shortcuts

| Shortcut | Action |
| --- | --- |
| Ctrl+N / Ctrl+T | New tab |
| Ctrl+O | Open file |
| Ctrl+S / Ctrl+Shift+S | Save / Save as |
| Ctrl+W | Close tab |
| Ctrl+Tab / Ctrl+Shift+Tab, Ctrl+PgDn / Ctrl+PgUp | Next / previous tab |
| Alt+1 … Alt+9 | Jump to tab |
| Ctrl+F / Ctrl+H | Find / Find and replace |
| Ctrl+G / Ctrl+Shift+G, F3 / Shift+F3 | Find next / previous |
| Esc | Close the find panel or settings |
| Ctrl+I / Ctrl+L | Go to line |
| Tab / Shift+Tab | Indent / outdent |
| Ctrl+] / Ctrl+[ | Indent / outdent lines |
| Alt+↑ / Alt+↓ | Move lines up / down |
| Alt+W | Toggle line wrapping |
| Ctrl++ / Ctrl+- / Ctrl+0 | Zoom in / out / reset |
| Ctrl+P | Print |
| Ctrl+, | Settings |

Shortcuts that use symbols (`+`, `-`, `[`, `]`, `,`) follow the character your keyboard layout produces, so they also work on non-US layouts.

## Building

Requirements: JDK 21 and the Android SDK, with compile SDK 37. The app runs on Android 12 (API 31) or later.

```sh
./gradlew assembleDebug        # build a debug APK into app/build/outputs/apk/debug/
./gradlew installDebug         # install it on a connected device
./gradlew testDebugUnitTest    # run the unit tests
```

The debug build installs as `com.textedit.app.debug`, so it can be installed next to a release build.

## Project layout

```
app/src/main/java/com/textedit/app/
├── MainActivity.kt, Workspace.kt   # activity, tabs, file I/O, session restore, shortcuts
├── Printing.kt
├── data/                           # settings (DataStore) and fonts
├── editor/                         # CodeEditText (the editing view), auto-closing
│   └── syntax/                     # languages, highlighting rules, color palette
└── ui/                             # Compose UI: app shell, tab strip, find panel, settings
```

## Credits

The bundled [Adwaita Mono](https://gitlab.gnome.org/GNOME/adwaita-fonts) font is licensed under the SIL Open Font License; see `app/src/main/assets/licenses/AdwaitaMono-OFL.txt`.
