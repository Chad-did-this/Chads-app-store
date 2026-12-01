# Architecture

The [blueprint](blueprint.md) is the behavior, folder ownership, lifecycle and verification contract.

`index.html` loads `app/bootstrap.js`. The bootstrap reads `app/bundle.json`, inserts screens, loads styles and then executes scripts in dependency order. Common UI/music/audio helpers load first, followed by shared Play rules, recording helpers, Settings, the view controllers, Home bindings and `app/start.js`. Startup restores validated preferences before creating the initial practice state.

Every top-level page has its own folder: `home/`, `play/`, `settings/`, `record/`, and `study/`. Play contains `picker/`, `modes/traditional/`, `modes/modern/`, and `shared/`. Record contains `capture/`. Shared audio and music are used by both pages rather than copied into either controller.

The Android asset server reads the same manifest, serves only allowlisted resources and blocks external requests. `tools/packaging/check_apk.py` compares every source byte with the final APK and rejects unregistered leftovers. Register each new runtime file in the manifest and load dependencies before consumers.

Tests mirror the features under `tests/app/`, `tests/audio/`, `tests/play/`, `tests/record/`, `tests/settings/`, and `tests/study/`. Android microphone tests are under `app/src/test/`. Browser layout checks are under `tools/qa/`.
