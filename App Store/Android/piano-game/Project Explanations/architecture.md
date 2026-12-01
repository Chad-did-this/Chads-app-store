# Architecture

The [blueprint](blueprint.md) is the behavior, folder ownership, lifecycle and verification contract.

`index.html` loads `App Startup and Navigation/bootstrap.js`. The bootstrap reads `App Startup and Navigation/bundle.json`, inserts screens, loads styles and then executes scripts in dependency order. Common UI/music/audio helpers load first, followed by shared Play rules, recording helpers, Settings, the view controllers, Home bindings and `App Startup and Navigation/start.js`. Startup restores validated preferences before creating the initial practice state.

Every page has its own folder under `Android App/Source Code/Game Screens and Logic/`: `Home Screen/`, `Play/`, `Settings/`, `Record Songs/`, and `Study Tools/`. Play contains `Choose a Game Mode/`, `Game Modes/Traditional (Sideways Notes)/`, `Game Modes/Modern (Falling Notes)/`, and `Shared Note Checking/`. Record contains `Note Capture/`. `Shared Functions/` contains `Audio and Microphone/`, `Music Notes and Song Files/`, and `Screen Helpers and Styles/`.

The Android module is in `Android App/`. Its build settings explicitly map `Source Code/Game Screens and Logic/` and `Source Code/AndroidManifest.xml` to Android's compiler inputs. Before compiling, it copies Java from `Source Code/Android Phone Features/` and `Checks/Code Checks/Android Phone Features/` into package folders under `build/generated/`. The declared package in each Java file supplies the generated folder path, allowing Android's compiler and class checker to find the classes. `Source Code/App Icon/` is copied into Android's generated resource layout during the build. The maintained source folders retain their descriptive names.

The Android asset server reads the same manifest, decodes browser paths with spaces and parentheses, serves only allowlisted resources and blocks external requests. `Checks/Project Checks/App Packaging Checks/check_apk.py` compares every source byte with the final APK and rejects unregistered leftovers. Register each new runtime file in the manifest and load dependencies before consumers.

Tests mirror the features under `Checks/Code Checks/Game Behavior/App Startup/`, `Checks/Code Checks/Game Behavior/Audio Detection/`, `Checks/Code Checks/Game Behavior/Play Modes/`, `Checks/Code Checks/Game Behavior/Song Recording/`, `Checks/Code Checks/Game Behavior/Saved Settings/`, and `Checks/Code Checks/Game Behavior/Study Tools/`. Android microphone tests are under `Checks/Code Checks/Android Phone Features/`. Browser layout checks are under `Checks/Project Checks/Phone Layout Checks/`.
