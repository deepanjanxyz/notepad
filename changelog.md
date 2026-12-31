# Changelog

## v1.3.0-beta02 (versionCode 59)

**Code:** [fix/303-formatted-text-typing](https://github.com/deepanjanxyz/notepad/tree/fix/303-formatted-text-typing)
**Companion app:** [Elite Memo Pro API](https://github.com/deepanjanxyz/EliteMemoProAPI/releases/latest)

### Editor
- **Fast typing in formatted notes**: a bold, italic or underlined note no longer skips characters when typing quickly, and holding backspace deletes the whole run instead of one character. The formatting is applied in a stable output transformation, and the editor state is read late so typing does not recompose the screen.
- **Keyboard shortcuts**: Ctrl+B/I/U for bold, italic and underline, Ctrl+K for a link, Ctrl+Shift+X for strikethrough, Ctrl+Shift+K to remove a link, Ctrl+Shift+7/8/9 for numbered list, bulleted list and checklist, Ctrl+F for find, Ctrl+S to save, Ctrl+Enter to save and close, Ctrl+N for a new text note, Ctrl+D for a new drawing note, and Esc to close the find bar.
- **Shortcuts act on the body only while the body is focused**, so formatting keys no longer change the note while the title or find field is focused.
- **Ctrl+N starts a fresh note**: it no longer reopens the note that was just saved.
- **Home screen shortcuts**: Ctrl+N new text note, Ctrl+L new checklist, Ctrl+D new drawing note, Ctrl+Shift+V voice note, Ctrl+F search, Ctrl+A select all, Ctrl+G list/grid view, Ctrl+M drawer, Ctrl+, settings, Ctrl+Shift+P pin, Ctrl+Shift+A archive, Delete to trash, and Esc to clear the search or selection.

### Audio notes
- **Audio lines survive edits**: switching formats, saving and retrying a create no longer drops or duplicates the audio lines of a note, and a stale retry is rejected instead of overwriting newer text.
- **Audio in backups**: restoring a backup writes each recording under a fresh name and rewrites the note references to match, and a failed audio restore reports the reason instead of silently continuing.
- **Audio trimmer**: the trimmed WAV is built and swapped in atomically, so a failed trim leaves the original recording intact.

### Companion and web
- **Install permission screen on Android 7.0–7.1**: the app falls back to the app details screen instead of firing an unsupported settings action.
- **Web UI viewport**: the interactive-widget viewport hint is applied only on Chrome and Edge, fixing the WebKit layout.

### Under the hood
- Fixed the remaining Android lint warnings (repeated JSON key literals, KTX URI calls, inlined API guard, empty super call).

## v1.3.0-beta01 (versionCode 58)

**Code:** [feature/ktor-server-redesign](https://github.com/deepanjanxyz/notepad/tree/feature/ktor-server-redesign)
**Companion app:** [Elite Memo Pro API](https://github.com/deepanjanxyz/EliteMemoProAPI/releases/latest)

### Voice notes & inline audio
- **Real-time waveform & seeking**: live waveform visualization while recording, inline draggable voice note blocks, and interactive touch seeking.
- **Audio trimming**: trim voice notes in place with range selection, live preview playback, and instant waveform refresh.
- **Complete localization**: translated the audio three-dot options menu, undo bar, and trim dialog across English, Bengali, Spanish, and Hindi.

### Browser workspace & live sync
- **Live two-way sync**: observes note updates for real-time syncing between the phone and the browser workspace, with live server status refresh on resume.
- **WAV & rich-text parity**: full WAV audio playback support and native rich-text style formatting parity (`---RICH_STYLES_V1---`) across phone and web.
- **Compact desktop layout & certificate status**: redesigned browser workspace with live HTTPS/certificate status and improved keyboard zoom scaling.

### Companion settings & beta experience
- **Animated web server controls**: pulsing live green dot, rounded-border perimeter snake animation while running, keyboard-safe padding, and saved-password reuse.
- **Beta & New badges**: added clear Beta and New badges under the companion settings entry and inside the web server card.
- **Experimental warning dialog**: prompts users before opening the beta companion screen, with a persistent **Don't show again** checkbox.

### Updater & stability
- **Stricter updates**: enforces strict `SHA256SUMS` and `versionCode` checks in the updater, and surfaces non-zero web server errors clearly.

## v1.3.0-alpha04 (versionCode 57)

**Code:** [feature/elite-memo-api](https://github.com/deepanjanxyz/notepad/tree/feature/elite-memo-api)

### Browser notes & drawing workspace
- **Modern card grid**: responsive full-screen notes layout with an accessible floating create button and long-press actions for pin, archive, color, and Trash (with confirmation).
- **Note colors**: persists chosen note colors cleanly across reloads.
- **Drawing overlay**: adds pen, marker, eraser, brush sizing, color picker, undo, redo, and clear confirmation.
- **HTTPS connection status**: displays live HTTPS server status and clarifies Android certificate trust confirmation.
- **Safer Trash handling**: keys the Trash lock and pending save draining by note ID and blocks Trash if pending edits cannot be saved or queued.

## v1.3.0-alpha03 (versionCode 56)

**Code:** [feature/elite-memo-api](https://github.com/deepanjanxyz/notepad/tree/feature/elite-memo-api)
**Companion app:** [Elite Memo Pro API 1.3.0-alpha01](https://github.com/deepanjanxyz/EliteMemoProAPI/releases/latest)

### Voice notes, in the editor
- **Record without leaving the note**: start, pause, resume and stop from the editor, with the audio strip sitting above the text.
- **Deleting the recording is saved**: the note no longer comes back with the audio attached after a reload.
- **Broken references are caught**: a note that points at a recording which is no longer on disk says so instead of offering a Play button that does nothing.
- **Formatting survives an audio note**: notes written before the recording reference was split off keep their spans, and the card preview no longer reads the header as text.
- **Playback follows the recording**: replacing a recording resets the player, so Play starts the new one rather than resuming the old.

### Under the hood
- **The bridge moved into its own module**, so the IPC contract and the companion client stop living inside the notes app's UI code.

## v1.3.0-alpha02 (versionCode 55)

**Code:** [feature/elite-memo-api](https://github.com/deepanjanxyz/notepad/tree/feature/elite-memo-api)
**Companion app:** [Elite Memo Pro API 1.3.0-alpha01](https://github.com/deepanjanxyz/EliteMemoProAPI/releases/latest)

### Voice notes, in the editor
- **Record without leaving the note**: start, pause, resume and stop from the editor, with the audio strip sitting above the text.
- **Deleting the recording is saved**: the note no longer comes back with the audio attached after a reload.
- **Broken references are caught**: a note that points at a recording which is no longer on disk says so instead of offering a Play button that does nothing.
- **Formatting survives an audio note**: notes written before the recording reference was split off keep their spans, and the card preview no longer reads the header as text.
- **Playback follows the recording**: replacing a recording resets the player, so Play starts the new one rather than resuming the old.

### Under the hood
- **The bridge moved into its own module**, so the IPC contract and the companion client stop living inside the notes app's UI code.

## v1.3.0-alpha01 (versionCode 54) — first alpha

**Code:** [fix/261-desktop-ui-and-permissions](https://github.com/deepanjanxyz/notepad/tree/fix/261-desktop-ui-and-permissions)
**Companion app:** [Elite Memo Pro API](https://github.com/deepanjanxyz/EliteMemoProAPI/releases/latest) — required for the browser view, installs and voice notes

### The browser workspace now opens and lists your notes
- **The engine ships with the build**: `wasm-pack` runs from Gradle (`buildWasmWorkspace`), so `assembleDebug` and `assembleRelease` carry the WebAssembly package. A release built without it fails instead of shipping a page that never starts.
- **Notes appear**: the list, colours, tags and drawings load from the phone. The page said "Connecting…" for ever before, because the module it imports was never in the APK.
- **Typing survives a load**: opening a note no longer clears text entered while the note was still coming in.
- **Drawings survive a load**: strokes drawn while a note loads are kept, and starting a new drawing cannot be overwritten by the previous note's response.
- **No duplicate notes from the browser**: a new note binds the id the server gives it, so the next save updates that note instead of inserting a second copy.
- **A save that lands late is still shown**: if you close the note before the reply arrives, the list refreshes instead of waiting for the next poll.
- **Closing the tab asks first** when there are unsaved edits.
- **Failures are named**: if the engine is missing, the page says so instead of blaming the companion.

### Update centre, rebuilt
- **One card per channel** — stable, beta and alpha — with the release tag, date, size and the ABI picked for this device.
- **Real download progress**: bytes read, speed, and the stage, from downloading through verifying to the installer opening.
- **Install permission handled in place**: a card opens the unknown-sources setting, and the companion's permission answer is shown as a prompt rather than an error.
- **A second tap cannot start a second download** of the same file while one is running.

### Companion side (Elite Memo Pro API)
- **Foreground service** keeps a download and the browser session alive when the screen goes off.
- **Install progress streamed** to the app, with a clear notice when the install permission is missing.
- **Microphone prompt** opens from the companion's own screen, and a request that already holds the grant records instead of returning empty-handed.
- **New icon**, store listing and screenshots.

### Under the hood
- **Secure password field**: the update centre uses `OutlinedSecureTextField`; the deprecated `VisualTransformation` path is gone.
- **Every Gradle job installs Rust and wasm-pack** before it assembles, so CI, the PR check, screenshots and the manual release all build the workspace.

## v1.2.0.PoC (versionCode 53) — proof of concept

**Code:** [feature/elite-memo-api](https://github.com/deepanjanxyz/notepad/tree/feature/elite-memo-api)
**Companion app:** [latest Elite Memo Pro API release](https://github.com/deepanjanxyz/EliteMemoProAPI/releases/latest)

### Windows and browser support
- **Notes in a browser on the same Wi-Fi**: the companion serves the page over HTTPS; the phone shows the address and the certificate fingerprint to compare.
- **Read and write**: create, edit, colour, tag and trash notes from the browser, saved straight into the app's own database.
- **Drawings** made in the browser open in the app's drawing screen and the other way round, in the same `[DRAWING_V1]` format.
- **Compiled workspace**: the browser logic is a Rust module built to WebAssembly, shipped inside the app.

### Voice notes
- **Recording screen** with a live amplitude waveform, elapsed timer, pause, resume and stop.
- **Microphone stays in the companion**: Elite Memo Pro declares no microphone permission and never asks for one.
- **Audio strip inside the note**, above the text, with playback and a five-second undo on delete.

### Permissions and updates
- **Companion holds the permissions**: internet, camera, microphone, wake lock, install packages and the battery-optimisation exemption.
- **Foreground service** while recording, so Android does not cut the microphone off.
- **Signed updates**: each release carries both APKs, an `update.json` with SHA-256 hashes, and a version-code check that refuses a downgrade.

## v1.2.0 (versionCode 36)

### Label colours and descriptions
- **Give a label a colour**: pick one from the presets, the saturation/brightness pad, the hue bar or a `#RRGGBB` code, and the chip carries that tint across the home screen, the archive, the editor and the filter row.
- **An optional description per label**: long-press a label chip to read it, so a label like "Work" can explain itself without a note of its own.
- **One place to manage them**: the label dialog now lists every label with its colour, and lets you add, edit or delete in the same sheet.

### Fixes
- **No more duplicate notes**: the editor now remembers which note it is editing across a split-screen resize or a restart, so it updates that note instead of saving a new untitled copy on every pause.
- **Custom sort order survives a sort change**: switching sort mode no longer drops a drag-and-drop order that was waiting to be written.

### Localisation
- **Store listing and strings brought up to date** for Assamese, Bengali, Gujarati, Hindi, Kannada, Malayalam, Marathi, Odia, Punjabi, Spanish, Tamil, Telugu and Urdu.

### Under the hood
- Removed two Gradle modules that contained no code, and refreshed the dependency and action versions.

## v1.1.1 (versionCode 35)

### Encrypted backups
- **Password-protected snapshot**: export a backup that is encrypted on the device and can only be restored with the same password. Nothing leaves the phone, and the existing JSON backup still works alongside it.
- **A blank password now asks for one** instead of letting the export go through and fail later.
- **The size-limit message is translated**, so it no longer appears in English on a Bengali, Hindi or Spanish app.

### Localisation
- **The note card follows the app language**: its date and its "Untitled Note" title now use the language picked in Settings, including for notes written before the language was changed.

### Under the hood
- **Kotlin 2.5.0**, with the compiler warnings it surfaced resolved in the code rather than suppressed.
- **Smaller pieces**: the two encrypted backup dialogs and the editor's state moved out of their oversized functions, four redundant `LongMethod` suppressions were removed, and stale detekt baseline rows were cleaned up.

## v1.1.0 (versionCode 34)

### Rich-Text Formatting & In-Note Links
- **Inline and block styles**: Format notes with **Bold**, *Italic*, Underline, Strikethrough, **Heading 1 (H1)**, **Heading 2 (H2)**, and **Clear formatting** from the editor formatting bar.
- **List & checklist support**: Apply inline formatting and links inside individual checklist, bulleted, and numbered list items without converting the list back to plain text.
- **In-note hyperlinks**: Insert, edit, open, and remove `https://`, `http://`, `mailto:`, and `tel:` links via the link dialog and cursor-aware active link pill, with safe URL validation.
- **Consistent rendering & export**: Styled text and links render cleanly in the editor, home/archive cards, PDF exports, and clickable PDF annotations, while raw style markers are stripped from cards, shortcuts, search, and exports without database schema changes.
- **Search & Markdown interoperability**: Search matches link URLs as well as note text, and Markdown export/import converts non-code-block links cleanly using standard `[label](url)` syntax.

### Bulk Note Actions & Selection UI
- **Bulk recolour & re-label**: Change the colour or manage labels (with tri-state checkboxes and inline new-label creation) across multiple selected notes from both the Home and Archive screens.
- **Streamlined Home selection bar**: Kept **Select all** and **Pin** directly on the selection bar while organizing **Archive**, **Change color**, **Labels**, **Export as Markdown**, and **Delete** into the overflow (`⋮`) menu.
- **Redesigned Markdown export sheet**: Updated the multi-note Markdown export bottom sheet with clearer layout and typography for exporting separate files (`.zip`) or one combined `.md` document.
- **Localized "New" badges**: Added compact **New** indicators (localized in English, Bengali, Hindi, and Spanish) beside newly added options.

### Touch Gestures, Custom Order & Animations
- **Drag-and-drop note reordering**: Long-press and drag notes on the home screen to arrange them freely within their section (**Pinned** or **Others**) with smooth finger tracking and slot transitions. Automatically switches to and persists a **Custom** sort option across restarts.
- **Long-press swipe-to-archive**: Long-press and swipe left to reveal a smooth finger-tracked green archive indicator, moving the note to Archive on release with Undo support.
- **Drop-into-bin delete animation**: Replaced the abrupt home-screen delete behavior with an animation that drops deleted note cards into a trash bin icon before starting the Undo countdown snackbar.

### Languages
- **Spanish support**: Added a complete Spanish (`values-es`) translation covering every interface string, selectable from **Settings → App language** and marked with a **New** badge.
