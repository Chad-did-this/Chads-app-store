# Live TXT

A read-only, offline Android reader for watching another app save changes to a text file.

1. Tap **Open TXT file** and pick the original document in Android Files, not a copy.
2. Leave Live TXT visible, full screen or in split screen. Small local documents usually
   refresh about a second after the editor saves. The reader cannot see unsaved keystrokes.
3. Saved edits already in view stay in place. For an offscreen edit the reader scrolls
   just far enough to reveal it. The highlight clears after two seconds.
   If you're swiping, the reader waits until you lift your finger.
   No Follow button, refresh, or file reselection is needed for normal saves.
4. Swipe sideways for wide lines. A− and A+ scale one fixed page without reflow.
   The page starts at least as wide as the viewport and grows to its widest line
   while the file is open. Emptying the file doesn't collapse the page.
   To keep the edges of text boxes aligned, the reader draws border characters on
   the same grid as the text. A short rule next to wider walls can extend to meet
   them for display. Selecting and copying uses the original text. No file is edited.
5. The folder button switches files. Live TXT also appears as a viewer for text/plain files.

The reader listens for changes and also reopens the file on a timer for editors that
don't notify Android. Repeated samples reduce flicker during saves. When hidden it stops
polling and checks immediately upon return. It remembers a picker-granted URI and
reading position, not the document contents. No internet or broad storage permissions.
UTF-8 or BOM-marked UTF-16; up to 4 MiB. Large files refresh less often. Cloud providers
may sync late. If a move, rename or replacement invalidates the URI, use the folder button
to grant access again. Opening from another app may only grant temporary access.

## Build

Set ANDROID_HOME to the SDK with platform 35 and build tools 35.0.0. With JDK 17,
Bash and zip installed, run `bash build.sh` to run the file tests and create
`build/live-txt-debug.apk`. Use `bash build.sh --unsigned` for the store signing pipeline.
The Android smoke test uses only a disposable API 35 emulator with synthetic text.
