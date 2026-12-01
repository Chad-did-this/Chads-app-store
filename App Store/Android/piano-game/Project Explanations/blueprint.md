# Piano Game blueprint

This document defines the current behavior and code ownership. Change this contract and its relevant checks together when a feature changes.

Source formatting uses descriptive local names, four-space indentation, expanded statements and control blocks, and five blank lines between named functions or methods. Keep screen markup, styles and controller code in their existing feature folders. Keep the `m` (MIDI pitch) and `at` (scheduled beat) model fields stable across generation, judging and TXT conversion. The complete source is included beside each APK as `piano-game-source.zip`.

Name maintained folders with full words that describe their contents. Use parenthetical explanations when a mode name needs context, as in `Traditional (Sideways Notes)` and `Modern (Falling Notes)`. Android's conventional resource layout is generated under the build directory from the clearly named source folders.

## Pages and ownership

All web paths below are under `Actual Android App/Source Code/Game Screens and Logic/`.

| Area | Files and responsibility |
| --- | --- |
| Home | `Home Screen/screen.html`, `Home Screen/styles.css`, `Home Screen/controller.js`. Owns each main-menu button exactly once. |
| Play picker | `Play/Choose a Game Mode/`. Shows the selected track, hands and timing behavior before either view starts. |
| Traditional | `Play/Game Modes/Traditional (Sideways Notes)/`. `session.js` owns the timeline and score; `view.js` draws staff rows; `microphone.js` owns input lifecycle; `controller.js` owns actions and animation scheduling. |
| Modern | `Play/Game Modes/Modern (Falling Notes)/`. `session.js` owns the timeline and score; `view.js` owns piano and bar rendering; `controller.js` owns actions, microphone lifecycle and animation scheduling. |
| Shared play rules | `Play/Shared Note Checking/track.js`. MIDI matching, ordered-note checks, recent note retention, bounded history and retry recovery. |
| Settings | `Settings/controller.js`, `Settings/preferences.js`, `Settings/screen.html`, `Settings/styles.css`. One set of controls and one validated preference store. |
| Record | `Record Songs/controller.js`, `Record Songs/screen.html`, `Record Songs/styles.css`, `Record Songs/Note Capture/note-recorder.js`. Capture, preview, TXT import/export and saved-song actions. |
| Music | `Shared Functions/Music Notes and Song Files/`. Pitch labels, clefs, ranges and the flat/sectioned TXT parser and chart selection. |
| Audio | `Shared Functions/Audio and Microphone/`. Native PCM reader, pitch estimation and onset/held-note tracking shared by Play and Record. |
| Study | `Study Tools/Flashcards/`, `Study Tools/Note Guide/`, `Study Tools/Shared Study Drawing/`. Card and notation tools with their own views and saved guide filters. |
| App shell | `App Startup and Navigation/`. Manifest, bootstrap, screen navigation and initialization. It contains no second copy of feature logic. |

Native Android paths are under `Actual Android App/Source Code/Android Phone Features/`.

| Area | Responsibility |
| --- | --- |
| `MainActivity.java` | Window, keep-screen-on, permission bridge and lifecycle. |
| `Microphone Input/` | AudioRecord, raw-source capability checks, fallback sources/rates and PCM frames. |
| `Song File Picker/` | Android system document picker, bounded TXT reads/writes and replies scoped to their load/save request. |
| `Load App Screens/` | Offline asset allowlist built from the same manifest used by the page, including decoding spaces and parentheses in folder names. |

## Page flow

```mermaid
flowchart TD
    H[Home] --> S[Settings]
    H --> P[Play picker]
    H --> R[Record]
    H --> G[Study]
    P --> T[Traditional]
    P --> M[Modern]
    T --> C[Shared track checks]
    M --> C
    T --> H
    M --> H
    R --> H
    S --> H
    G --> H
```

## Practice contract

| Choice | Motion and missed notes | Input required |
| --- | --- | --- |
| Wait for correct note | Stops at the next note position. Does not rewind or count timed misses. The timed retry checkbox is inactive. | Play every note due at that position; simultaneous notes may be entered in either order. |
| Timed, retry off | Keeps scrolling. Counts a miss after the late deadline and continues. Endless practice keeps generating notes. | Correctly timed notes score; errors never switch this choice into Wait or Retry. |
| Timed, retry on | A miss or skipped note starts one short retry. Rewinds to up to two preceding note positions, with a short approach before the first one. | During recovery, each replayed position waits for its correct note. Scrolling resumes after the originally missed position is completed. Silence cannot repeatedly trigger new rewinds. |

Simultaneous keys at one timestamp count as one note position for retry distance. Both Hands random practice alternates single notes between hands. Microphone input estimates one pitch at a time; this release does not claim chord transcription.

Retry retains original note objects and pitches. It removes correct credits from the replayed segment before those notes can earn credit again. Wrong/missed totals remain. The microphone remains open, its held-note identity is preserved, and only a genuine later onset can play a repeated key. Two earlier note positions remain available across long rests; retention is based on notes rather than seven seconds of history.

## Track and settings contract

| Setting | Endless random practice | Loaded TXT |
| --- | --- | --- |
| Right / Left / Both | Selects hands used for generation. | Selects the named hand section, or filters hand-marked rows in an earlier flat TXT. |
| Tempo | Changes practice pace. | Changes pace while preserving written relative timing. |
| Timing mode and retry | Follow the practice contract above. | Follow the same practice contract. |
| Names, input, sensitivity, middle-C label | Apply to either view and both hands. | Apply to either view and the selected arrangement. Display naming does not transpose written pitches. |
| Density, range, sharps/flats | Change generated notes. | Inactive because the file supplies the notes and rhythm. Settings explains why. |
| Starting C | Changes beginner random ranges and flashcards. | Does not transpose a written song. |

Fresh practice defaults to Both Hands. All user-selected practice controls and guide filters are saved in `piano-settings-v1` and restored after restart. Invalid stored values are ignored. Other factory values retain their existing selections, including 75 BPM and Maximum sensitivity. Track selection is explicit: choosing Loaded song without an available arrangement opens Record with an explanation; it never silently launches random notes. No default song is bundled or automatically loaded. A previously user-loaded song can be restored.

## Data and microphone flow

The selected random generator or TXT arrangement creates scheduled MIDI events. The session advances its track clock. Native PCM is decoded and analyzed, then the shared onset tracker records a new note and its first detection time. The shared track checker compares the exact MIDI pitch and compensated onset with eligible scheduled events. Both views use the same onset rules, 75 ms microphone compensation, two-frame confirmation and bounded 180 ms near-early retry. A held key does not continuously emit new presses.

The observed clock never moves backwards when callbacks carry older timestamps, including during tempo changes and retry. Rewinding changes the scheduled beat without rewinding that observed clock, so a later frame cannot count elapsed time twice.

Pitch estimation preserves the established middle-range filter and adds an extended search for the ends of the 88-key piano. Short high-pitch periods use interpolated difference minima. Generated-audio checks cover MIDI 21–108 at 16000, 22050, 32000, 44100 and 48000 Hz; physical-device accuracy is not established by those checks.

Record uses that same detector to store MIDI pitch, estimated start and estimated sound duration. It does not store raw microphone audio. Every hand section in one TXT remains intact when the song is saved or restored, regardless of which hand is currently selected.

Only a finite pitch inside the 88-key piano range with sufficient finite confidence counts as clear input. Repeated rejected frames reset an unconfirmed note candidate and cannot extend a recording's last clear sound. A last-clear timestamp of zero remains valid. Song titles are limited to 120 Unicode code points without splitting UTF-16 surrogate pairs during import or export.

Right or Left in Settings assigns every newly recorded note to that hand. Both Hands estimates assignment from register. The active recording supplies its own preview title and tempo. Failed local writes leave the current song usable and request a TXT copy; failed settings writes are visible on the Settings page. Invalid stored control objects cannot interrupt startup.

## Lifecycle invariants

1. Only the active Play or Record controller schedules its animation loop.
2. Returning Home cancels the active loop and releases its microphone session.
3. Startup generation tokens reject late permission/start results after cancellation.
4. Backgrounding stops capture. Entering study cannot leave Modern running invisibly.
5. Scoring is gated by the selected timing mode and active recovery state, never by a second hidden mode control.
6. Feedback, instruction and status slots reserve space so messages cannot move the staff or keyboard.
7. The asset manifest is the only runtime resource list. Source and APK checks reject missing, extra or stale feature files.
8. Opening Settings cancels active or pending Play and Record input and animation.
9. A completed song cannot receive another score, including input on its completion frame.
10. File replies apply only to the current load/save request while Record is open. Leaving the page invalidates its reply; cancellation and failure release busy controls without replacing the existing song.

## Verification and remaining work

| Concern | Evidence |
| --- | --- |
| Retry distance and loop prevention | `Checks/Code Checks/Game Behavior/Play Modes/recovery.test.cjs`: variable tempo, sparse notes, prolonged silence, wrong input, score rollback, touch and native audio recovery. |
| Timing, stream bounds and both views | `Checks/Code Checks/Game Behavior/Play Modes/`: hit-window, bar-contact, held-key, endless generation and out-of-order clock checks. |
| Persistent choices and page lifecycle | `Checks/Code Checks/Game Behavior/Saved Settings/persistence.test.cjs`: fresh Both Hands, restart, malformed storage, control availability, source guards and repeated page changes. |
| Microphone pitch/onset behavior | `Checks/Code Checks/Game Behavior/Audio Detection/`: quantized synthetic PCM, overtones, noise, releases, repeat attacks, early/late boundaries and all fallback sample rates. |
| Song format and selected sections | `Checks/Code Checks/Game Behavior/Song Recording/`: flat and sectioned TXT, independent arrangements, saving/restoring all sections and file actions. |
| UI movement and real controls | `Checks/Project Checks/Phone Layout Checks/check_layout.py`: phone/tablet viewports, live controls, long silent retry, correct recovery, exact piano lanes and frame cleanup. |
| Android artifact | Native unit tests, lint, build, permanent-key signing and exact-source APK verification in the publishing workflow. |
| Readable folder paths | `Checks/Code Checks/Android Phone Features/Load App Screens/BundledAssetsTest.java`: spaces, parentheses, invalid paths and the local file allowlist. |
| Delayed files and storage failure | `Checks/Code Checks/Game Behavior/Song Recording/file-actions.test.cjs` and `Saved Settings/persistence.test.cjs`: matching replies, page changes, cancellation, malformed results, failed writes and invalid stored objects. |

Completed: note-based retry, automatic-loop prevention, shared mode semantics, Both Hands default, saved settings, page/feature folders and a single code blueprint.

Next validation: a physical phone/keyboard test for pickup distance, real microphone latency and the user's specific stuck sequence. Synthetic audio and browser checks cannot establish a real-device accuracy percentage or prove that every possible bug is gone.

See the [code review](<Code Review.md>) for the reproduced defects corrected after the folder rename.
