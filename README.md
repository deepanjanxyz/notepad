![Elite Memo Pro](fastlane/metadata/android/en-US/images/featureGraphic.png)

# Elite Memo Pro

**A local-first Android notes app — text, checklists and freehand drawing — built with Kotlin and Jetpack Compose.**

[![CI](https://github.com/deepanjanxyz/notepad/actions/workflows/ci.yml/badge.svg)](https://github.com/deepanjanxyz/notepad/actions/workflows/ci.yml)
[![Universal PR Check](https://github.com/deepanjanxyz/notepad/actions/workflows/universal-pr-check.yml/badge.svg)](https://github.com/deepanjanxyz/notepad/actions/workflows/universal-pr-check.yml)
[![Latest release](https://img.shields.io/github/v/release/deepanjanxyz/notepad)](https://github.com/deepanjanxyz/notepad/releases/latest)
[![License: MIT](https://img.shields.io/badge/License-MIT-blue.svg)](LICENSE)

## Overview

Elite Memo Pro brings text notes, lists and freehand drawings together in one app. Write notes with titles, checklists and bulleted or numbered lists, sketch on a canvas with pen, marker, highlighter, selection and eraser tools, and keep everything organised with labels, colours, pins, search, reminders, and a built-in archive and trash.

The app is **local-first**: notes, labels and settings live in an on-device Room database and DataStore. There is no account, no server, and no `INTERNET` permission.

## Features

**Notes**
- Text notes with a title and body.
- Inline checklists with per-item completion state.
- Bulleted and numbered lists, with no checkboxes: numbered items renumber as they are added or removed.
- A format menu that switches the body between plain text, checklist, bullets and numbers.
- A Checklist card in the create sheet opens the editor ready for tickable items.
- Per-note colour and pinning.

**Drawing**
- Freehand drawing notes with pen, marker, highlighter, selection and eraser tools.
- Eraser in segment (touch-only) or whole-stroke mode.
- Undo and redo for drawing edits.
- Canvas backgrounds: blank, ruled, grid or dotted.
- A colour palette sheet for stroke colours.
- Selection actions: select all strokes, then duplicate, delete or recolour them.
- The colour and size chosen for each tool are remembered between visits.

**Organise**
- Labels: add, rename, delete and apply.
- Search across titles, body text and tags, with colourful match highlighting; filter by label or colour.
- Sort by last modified, date created, title or colour; grid and list layouts on the home screen.
- Archive to set notes aside, and Trash with restore or permanent delete (plus empty-trash); trashed notes are cleared automatically after 30 days.

**Reminders & security**
- A per-note reminder that posts a notification opening the note.
- Light, dark or system appearance.
- Optional app lock using biometrics or the device credential.
- A manual, password-protected encrypted backup: every export creates a new file, and the same password restores it on another device.

**Extras**
- Home-screen widget: pin checklist notes and tick items off without opening the app.
- Note shortcut widget: keep one note on the home screen; a single cell shows its title, and a larger one shows the note's text or a thumbnail of its drawing.
- Share a note as plain text.
- Back up and restore all notes to a JSON file in Downloads, with optional automatic backups.
- Counts for active notes, pinned notes and words in Settings.
- Edge-to-edge Material 3 interface.

## Screenshots

<p align="center">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/01_home_notes_grid.png" width="180" alt="Home (grid)"/>
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/14_note_simple_text.png" width="180" alt="Note editor"/>
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/04_note_drawing_layout.png" width="180" alt="Drawing note"/>
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/10_settings.png" width="180" alt="Settings"/>
</p>

<details>
<summary>View all screenshots</summary>

| Screen | Preview |
|---|---|
| Home (grid) | ![](fastlane/metadata/android/en-US/images/phoneScreenshots/01_home_notes_grid.png) |
| Home (list) | ![](fastlane/metadata/android/en-US/images/phoneScreenshots/02_home_notes_grid_alt.png) |
| Search results | ![](fastlane/metadata/android/en-US/images/phoneScreenshots/03_note_checklist_grocery.png) |
| Navigation drawer | ![](fastlane/metadata/android/en-US/images/phoneScreenshots/06_navigation_drawer.png) |
| Note editor | ![](fastlane/metadata/android/en-US/images/phoneScreenshots/14_note_simple_text.png) |
| Labels sheet | ![](fastlane/metadata/android/en-US/images/phoneScreenshots/07_edit_labels.png) |
| Colour picker | ![](fastlane/metadata/android/en-US/images/phoneScreenshots/12_note_action_menu.png) |
| Checklist editor | ![](fastlane/metadata/android/en-US/images/phoneScreenshots/03_note_checklist_grocery.png) |
| Drawing note | ![](fastlane/metadata/android/en-US/images/phoneScreenshots/04_note_drawing_layout.png) |
| Archive | ![](fastlane/metadata/android/en-US/images/phoneScreenshots/08_archive_screen.png) |
| Trash | ![](fastlane/metadata/android/en-US/images/phoneScreenshots/09_trash_recycler.png) |
| Settings | ![](fastlane/metadata/android/en-US/images/phoneScreenshots/10_settings.png) |
| Reminder dialog | ![](fastlane/metadata/android/en-US/images/phoneScreenshots/13_note_editing_keyboard.png) |
| Reminder applied | ![](fastlane/metadata/android/en-US/images/phoneScreenshots/15_home_widgets.png) |

</details>

## Install

<p align="center">
  <a href="https://f-droid.org/packages/com.deepanjanxyz.notepad/"><img src="docs/badges/fdroid.png" alt="Get it on F-Droid" height="56"></a>
  <a href="https://apt.izzysoft.de/packages/com.deepanjanxyz.notepad/"><img src="docs/badges/izzyondroid.png" alt="Get it on IzzyOnDroid" height="56"></a>
</p>

<p align="center">Or download the signed APK from the <a href="https://github.com/deepanjanxyz/notepad/releases/latest">latest release</a>. Runs on Android 7.0 and newer.</p>

## Roadmap

Planned work, roughly in order. Priorities can shift, and issues or pull requests on any of these are welcome.

- [x] **Bulleted and numbered lists** — shipped in 1.0.28: lists without checkboxes, a format menu, and a Checklist card in the create sheet.
- [x] **Rich-text formatting** *(high priority)* — bold, italic, underline, headings and links inside a note.
- [ ] **Calendar view** — see which days have notes and open a day's notes from a calendar, keeping the created date and the reminder date separate.
- [x] **Bulk archive, trash and pin** — select several notes and archive, delete or pin them together.
- [x] **Bulk note actions** — re-label, recolour or export several notes together.
- [x] **Stroke thickness control** — a slider and preset sizes for the active tool, in the colour sheet.
- [ ] **Drawing improvements** — custom colours, canvas zoom and pan, and stylus-pressure pen width where the device supports it.
- [x] **Encrypted backup** — a manual, password-protected backup file beside the JSON one, restorable on another device, with no cloud or server. Every export creates a new file and never replaces an earlier one.
- [ ] **Reading & editor customization** — font size, line spacing and a distraction-free reading view.
- [x] **Markdown export/import** — export and import notes as Markdown and share several notes at once, staying compatible with the current format.

## License

Released under the **MIT License**. See [LICENSE](LICENSE).

---

<p align="center"><sub>Built with Kotlin and Jetpack Compose. Contributions are welcome — see <a href="CONTRIBUTING.md">CONTRIBUTING.md</a> and the <a href="CODE_OF_CONDUCT.md">Code of Conduct</a>.</sub></p>
