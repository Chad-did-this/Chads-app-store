# Folder map

Web feature paths below are relative to `app/src/main/assets/`.

| Folder | Responsibility |
| --- | --- |
| `app/` | Startup, screen navigation and the bundle manifest |
| `home/` | Home screen markup and styles |
| `game-modes/` | Play-mode picker and its two mode folders |
| `game-modes/traditional/` | Timing and scoring in `session.js`, staff drawing in `render.js`, microphone lifecycle in `microphone.js`, screen actions in `game.js`, plus the screen and stylesheet |
| `game-modes/modern/` | Falling-note model in `session.js`, controller and drawing in `game.js`, plus the screen and stylesheet |
| `settings/` | The single shared Settings screen, state, controls and styles |
| `shared/audio/` | Pitch detection, native PCM bridge and held-note/onset tracking for both games |
| `shared/music/` | Note names, spelling, practice ranges, clef data and the common track checker with bounded input history |
| `songs/` | Flat and sectioned TXT formats, shared hand-section selection, chart sequencing, note recording, saved-song UI and persistence |
| `shared/ui/` | DOM helpers and common UI styles |
| `study/flashcards/` | Flashcard overview, detail screen, renderers and styles |
| `study/note-guide/` | Note-guide screen, renderer and styles |
| `study/shared/` | Reusable staff, note and keyboard drawings |
| `study/` | Study navigation, history, filters and shared study styles |

Other paths below are relative to the project root.

| Folder or file | Responsibility |
| --- | --- |
| `app/src/main/java/com/pianogame/app/MainActivity.java` | Android window, permissions, WebView and app lifecycle |
| `app/src/main/java/com/pianogame/app/audio/` | AudioRecord capture, source/rate fallbacks and recording sessions |
| `app/src/main/java/com/pianogame/app/songs/` | Bounded Android document import and export through the system file picker |
| `app/src/main/java/com/pianogame/app/web/` | Serves only entry files and resources registered by the bundle manifest |
| `app/src/test/java/com/pianogame/app/audio/` | Native microphone unit tests |
| `tests/app/` | App startup and missing-resource behavior |
| `tests/audio/` | Microphone, pitch, quiet notes and sustained-note regressions |
| `tests/game-modes/` | Traditional and Modern behavior checks |
| `tests/settings/` | Shared preference and control checks |
| `tests/songs/` | Song format, recording, file actions and practice integration |
| `tests/study/` | Flashcards, notation and note-guide checks |
| `tests/helpers/` | Shared browser harness and audio fixtures |
| `tools/packaging/` | Source bundle and APK packaging validation |
| `tools/qa/` | Browser layout and keyboard-layering checks |
| `docs/` | Architecture and behavior reference |

## Startup and dependencies

`index.html` opens `app/bootstrap.js`. The bootstrap reads `app/bundle.json`, inserts the feature screens, waits for their styles and then loads scripts in dependency order. Home becomes visible after initialization. Missing resources produce a startup message.

Scripts retain the existing shared application bindings; their order is explicit in the manifest. Common DOM and music definitions load first, followed by audio, Settings, Traditional, navigation, study screens and Modern. The mode picker is connected before `app/start.js` initializes practice. Song format and the common track checker load before sessions; the song library controller loads before app initialization.

`settings/settings.js` owns hand, tempo and shared preference controls. Modern reads those settings through `practiceOptions()`; sensitivity and note naming also come from shared controls. No mode has a separate settings screen or preference store.

The native asset server reads the same manifest and retains an explicit resource allowlist. Files outside that list and external requests are blocked. Recording remains local to the Android microphone bridge.

## Adding or moving a feature file

Keep the feature’s screen, styles and behavior in its folder. Register runtime files in `app/bundle.json`, placing dependencies before consumers. Run the source bundle check, behavior tests, layout checks and Android build from the README. Packaging validation checks all registered files against the final APK and rejects unregistered leftovers.
