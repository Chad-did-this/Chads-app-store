# Piano Game blueprint

This document defines the current behavior and code ownership. Change this contract and its relevant checks together when a feature changes.

Source formatting uses descriptive local names, four-space indentation, expanded statements and control blocks, and five blank lines between named functions or methods. Keep screen markup, styles and controller code in their existing feature folders. Keep the `m` (MIDI pitch) and `at` (scheduled beat) model fields stable across generation, judging and TXT conversion. The complete source is included beside each APK as `piano-game-source.zip`.

## Pages and ownership

All web paths below are under `app/src/main/assets/`.

| Area | Files and responsibility |
| --- | --- |
| Home | `home/screen.html`, `home/styles.css`, `home/controller.js`. Owns each main-menu button exactly once. |
| Play picker | `play/picker/`. Shows the selected track, hands and timing behavior before either view starts. |
| Traditional | `play/modes/traditional/`. `session.js` owns the timeline and score; `view.js` draws staff rows; `microphone.js` owns input lifecycle; `controller.js` owns actions and animation scheduling. |
| Modern | `play/modes/modern/`. `session.js` owns the timeline and score; `view.js` owns piano and bar rendering; `controller.js` owns actions, microphone lifecycle and animation scheduling. |
| Shared play rules | `play/shared/track.js`. MIDI matching, ordered-note checks, recent note retention, bounded history and retry recovery. |
| Settings | `settings/controller.js`, `settings/preferences.js`, `settings/screen.html`, `settings/styles.css`. One set of controls and one validated preference store. |
| Record | `record/controller.js`, `record/screen.html`, `record/styles.css`, `record/capture/note-recorder.js`. Capture, preview, TXT import/export and saved-song actions. |
| Music | `shared/music/`. Pitch labels, clefs, ranges and the flat/sectioned TXT parser and chart selection. |
| Audio | `shared/audio/`. Native PCM reader, pitch estimation and onset/held-note tracking shared by Play and Record. |
| Study | `study/flashcards/`, `study/note-guide/`, `study/shared/`. Card and notation tools with their own views and saved guide filters. |
| App shell | `app/`. Manifest, bootstrap, screen navigation and initialization. It contains no second copy of feature logic. |

Native Android paths are under `app/src/main/java/com/pianogame/app/`.

| Area | Responsibility |
| --- | --- |
| `MainActivity.java` | Window, keep-screen-on, permission bridge and lifecycle. |
| `audio/` | AudioRecord, raw-source capability checks, fallback sources/rates and PCM frames. |
| `recording/files/` | Android system document picker and bounded TXT reads/writes. |
| `web/` | Offline asset allowlist built from the same manifest used by the page. |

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

Record uses that same detector to store MIDI pitch, estimated start and estimated sound duration. It does not store raw microphone audio. Every hand section in one TXT remains intact when the song is saved or restored, regardless of which hand is currently selected.

## Lifecycle invariants

1. Only the active Play or Record controller schedules its animation loop.
2. Returning Home cancels the active loop and releases its microphone session.
3. Startup generation tokens reject late permission/start results after cancellation.
4. Backgrounding stops capture. Entering study cannot leave Modern running invisibly.
5. Scoring is gated by the selected timing mode and active recovery state, never by a second hidden mode control.
6. Feedback, instruction and status slots reserve space so messages cannot move the staff or keyboard.
7. The asset manifest is the only runtime resource list. Source and APK checks reject missing, extra or stale feature files.

## Verification and remaining work

| Concern | Evidence |
| --- | --- |
| Retry distance and loop prevention | `tests/play/recovery.test.cjs`: variable tempo, sparse notes, prolonged silence, wrong input, score rollback, touch and native audio recovery. |
| Timing, stream bounds and both views | `tests/play/`: previous hit-window, bar-contact, held-key and endless generation checks. |
| Persistent choices and page lifecycle | `tests/settings/persistence.test.cjs`: fresh Both Hands, restart, malformed storage, control availability, source guards and repeated page changes. |
| Microphone pitch/onset behavior | `tests/audio/`: quantized synthetic PCM, overtones, noise, releases, repeat attacks, early/late boundaries and all fallback sample rates. |
| Song format and selected sections | `tests/record/`: flat and sectioned TXT, independent arrangements, saving/restoring all sections and file actions. |
| UI movement and real controls | `tools/qa/check_layout.py`: phone/tablet viewports, live controls, long silent retry, correct recovery, exact piano lanes and frame cleanup. |
| Android artifact | Native unit tests, lint, build, permanent-key signing and exact-source APK verification in the publishing workflow. |

Completed: note-based retry, automatic-loop prevention, shared mode semantics, Both Hands default, saved settings, page/feature folders and a single code blueprint.

Next validation: a physical phone/keyboard test for pickup distance, real microphone latency and the user's specific stuck sequence. Synthetic audio and browser checks cannot establish a real-device accuracy percentage or prove that every possible bug is gone.
