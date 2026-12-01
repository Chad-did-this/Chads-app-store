# Piano Game

Offline Android piano practice with Traditional scrolling notes, Modern falling notes, one shared Settings page, flashcards, a note guide, single-note recording and song TXT import/export. Both modes use the same native microphone and recognition pipeline.

Folders are named for their contents. Start with `Actual Android App/Source Code/`: `Game Screens and Logic` contains the pages and game rules, `Android Phone Features` contains microphone and file-picker code, and `App Icon` contains the icon image. Each screen’s markup, styles and controller live together.

See [Folder Guide.txt](<Folder Guide.txt>), the [blueprint and roadmap](<blueprint.md>), [architecture](<architecture.md>), and [behavior reference](<behavior.md>).

The [code review](<Code Review.md>) records reproduced bugs, their fixes, regression coverage and the remaining device-test limits.

Code uses descriptive local names, four-space indentation, braces around control blocks and five blank lines between named functions or methods. Each statement has its own line. SVG drawing markup is split into short string pieces without changing the generated image. Compact MIDI fields such as `m` (pitch) and `at` (scheduled beat) remain stable in the song and track models.

The optional Prettier rules are in `Code Formatting/.prettierrc.json`. Because the rules are stored separately from the source, explicitly select them when running Prettier, for example: `prettier --config "Code Formatting/.prettierrc.json" --check "Actual Android App/Source Code/Game Screens and Logic/**/*.{js,html,css,json}"`. This is a formatting-only check; Prettier does not enforce the custom five-blank-line convention, so avoid automatically rewriting the source with it.

Store releases include `piano-game-source.zip`, the complete project with its feature folders, documentation, build files and tests. It contains the same source used to build that release's APK.

The Gradle project entry point is in `App Building Configuration/`; the Android app module remains in `Actual Android App/`. From the outer Piano Game directory (one level above this README's folder), run:

```sh
python3 "Checks/Project Checks/App Packaging Checks/check_apk.py" --source
node --test "Checks/Code Checks/Game Behavior"/*/*.test.cjs
python3 "Checks/Project Checks/Phone Layout Checks/check_layout.py"
gradle -p "App Building Configuration" :app:testReleaseUnitTest :app:lintRelease :app:assembleRelease
python3 "Checks/Project Checks/App Packaging Checks/check_apk.py" "Actual Android App/build/outputs/apk/release/app-release-unsigned.apk"
```

The layout check requires Chrome. Store builds use the existing signing key and increasing version codes. Packaging checks verify every registered feature file against its source and reject stale or missing files.
