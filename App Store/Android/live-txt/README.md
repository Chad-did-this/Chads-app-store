# Live TXT

A read-only, offline Android reader for watching another app save changes to a text file.

1. Tap **Open TXT file** and pick the original document in Android Files, not a copy.
2. Leave Live TXT visible, full screen or in split screen. Small local documents usually
   refresh about a second after the editor saves. The reader cannot see unsaved keystrokes.
3. Saved edits already in view stay in place. For an offscreen edit the reader scrolls
   just far enough to reveal it. The highlight clears after two seconds.
   If you're swiping, the reader waits until you lift your finger.
   No Follow button, refresh, or file reselection is needed for normal saves.
4. The default view preserves spacing, line breaks, and wide headings at the same text
   size. Swipe sideways for the rest of a line. Turn **Wrap** on to use Android's regular
   reading font and flow long lines onto the next row. Turn it off for ASCII artwork.
   **A− / A+** work in either view. None of these controls changes the file.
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
