# Live TXT

A read-only, offline Android reader for watching another app save changes to a text file.

1. Tap **Open TXT file** and pick the original document in Android Files, not a copy.
2. Leave Live TXT visible, full screen or in split screen. Small local documents usually
   refresh about a second after the editor saves. The reader cannot see unsaved keystrokes.
3. **Follow edits** brings changes into view. Drag the page to stop following. A **Go to latest
   edit** button appears when the next change comes in. Use it once or turn Follow back on.
4. **A− / A+** adjust the text. **Fit** fits ordinary wide lines to the screen. Monospaced
   diagrams and ASCII banners also scale down together in normal mode.
5. The folder button switches files. Live TXT also appears as a viewer for text/plain files.

The reader reopens the selected content URI, not a cached copy. Repeated samples reduce
flicker during saves. When hidden it stops polling. It remembers a picker-granted URI and
reading position, not the document contents. No internet or broad storage permissions.
UTF-8 or BOM-marked UTF-16; up to 4 MiB. Large files refresh less often. Cloud providers
may sync late. If a move, rename or replacement invalidates the URI, use the folder button
to grant access again. Opening from another app may only grant temporary access.

## Build

Set ANDROID_HOME to the SDK with platform 35 and build tools 35.0.0. With JDK 17,
Bash and zip installed, run `bash build.sh` to run the file tests and create
`build/live-txt-debug.apk`. Use `bash build.sh --unsigned` for the store signing pipeline.
The Android smoke test uses only a disposable API 35 emulator with synthetic text.
