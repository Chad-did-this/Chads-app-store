# Piano Game

Endless piano sight-reading practice with Android's native AudioRecord microphone input. The WebView displays bundled offline assets; it does not request browser microphone permission.

Play opens a choice between Traditional scrolling-staff practice and Modern endless falling notes. Both play screens show their score, notes, feedback and microphone status, with Back to Home as their only navigation button. Touch piano keys appear when touch input is selected. All controls are on the Settings page, available from Home, with one set of controls for tempo, hands, density, difficulty, timed/wait mode, note names, input and sensitivity. These values apply to both modes; there are no mode-specific tabs, duplicate controls or separate preferences. Middle-C naming and each hand’s starting C also apply to both modes. Note-guide filters are on the same page. Back to Home and backgrounding stop practice and release the microphone. Microphone failures return home with a retry message; touch input can be selected in Settings. Both hands alternates single notes; microphone input remains monophonic.

Modern bars continue through the red line, behind the keyboard and off the bottom of the board. Pending, green and missed bars follow the same motion; the opaque piano covers the portions that have passed underneath it. A shared layout calculation drives drawing, full-bar line-contact scoring and miss deadlines; the existing early tolerance is retained, the late deadline covers the full bar and line strokes, and microphone input retains its 75 ms compensation. Passing bars do not intercept touch-key input. A matching bar currently touching the line is selected before an approaching copy of the same pitch. Browser checks rasterize the keyboard with and without the moving bars to verify that notes cannot cover piano keys or their gaps.

Modern timing and stream generation live in game-modes/modern/session.js; its screen and microphone lifecycle live in game-modes/modern/game.js; game-modes/mode-picker.js handles the mode picker. Both modes use the tracker and grading pipeline in shared/audio/piano-input.js. Modern styles are scoped to its screens, and the Traditional layout and study screens are preserved. The Android asset allowlist includes all new modules, and leaving the app stops Modern and releases its microphone session.

The Android activity keeps the phone screen awake while its window is visible, handles permission requests and stops recording when the app enters the background. Android allows normal screen timeout after leaving the app. NativeMic owns the recording session, audio-source and sample-rate fallbacks, and PCM frames. The assets folder separates the page, styles, pitch detection, microphone bridge, game logic, and note-study screens.

The Flashcards screen immediately shows C D E F G in separate Right hand and Left hand sections, with all names visible. Right-hand beginner practice starts at C3; the left-hand row starts one octave lower at C2. Each starting-C control in Settings changes only that hand and its beginner practice range. Every piano key contains its own staff note, including ledger lines and accidentals, and can be tapped or keyboard-activated to enlarge the note. Tap a letter or piano key to enlarge its staff note and piano key. The note guide pauses active practice and preserves the current notes and score. Study screens need no microphone permission. Note-name labels start enabled in scrolling practice.

Record single notes without the sustain pedal. Android microphone privacy and other recording apps can block capture; failures return to the Play screen with a retry message. The on-screen test keys work without microphone permission.

Run `node --test tests/*/*.test.cjs` for pitch, microphone bridge, and scoring checks. Run `gradle :app:testReleaseUnitTest :app:lintRelease :app:assembleRelease` for Android checks. Store releases use the existing permanent signing key and monotonic version codes.


Pitch and octave naming are separate. By default, middle C (MIDI 60) is labeled C3; Settings can switch to C4 naming without transposing notes or moving their staff positions. Beginner right-hand notes use MIDI 60/62/64/65/67, and left-hand notes use MIDI 48/50/52/53/55. Staff placement always uses the actual MIDI pitch. The previous lower-C mapping must not be restored just to change octave labels.

Microphone sensitivity defaults to Maximum, with Low, Normal, High and Maximum available in the shared Settings page. High uses an RMS reference of 0.00006 and Maximum uses 0.00002. The detector measures raw RMS before filtering and normalization. Below the selected reference it accepts only strongly periodic signals, down to a hard floor of one quarter of the reference or 0.00001, whichever is larger. A two-pole low-pass filter reduces high-frequency hiss before downsampling. The most recent audio window is capped at 96 ms at every supported recording rate, avoiding the previous 256 ms window at 16 kHz. YIN uses normalized differences for periodicity and raw differences for period interpolation; both modes require confident pitch and two-frame confirmation. The level meter reflects the chosen sensitivity. These changes accept weaker recorded signals; they do not alter hardware microphone gain or establish a tested physical pickup distance, keyboard volume or real-device accuracy rate.

Native capture checks the device's unprocessed-audio capability before choosing UNPROCESSED. VOICE_RECOGNITION is preferred when raw input is unsupported or fails, with MIC and DEFAULT as later fallbacks. Each recording session requests that noise suppression, automatic gain control and echo cancellation be disabled where the device allows it. Missing effects or refused controls do not prevent recording; effect handles are released with their recorder. Device-specific processing and the actual phone-to-keyboard signal still require a physical test.

The practice screen anchors the score and staff above a reserved footer. Feedback, note hints and microphone messages have fixed-height slots, and the meter uses a reserved row. Changes in message length cannot resize the footer. Unchanged text is not rewritten on every animation frame. Run `python3 tools/qa/check_layout.py` with Chrome installed to check rendered positions, document height and scroll position across six viewport sizes, changing messages, counters and note-name visibility.

Practice offers Right hand, Left hand and Both hands in Settings. Both hands shows two matching cards, with treble above bass and aligned hit lines. Notes alternate between the rows on the shared timeline; microphone recognition remains single-note input. Browser layout checks cover all three hand modes.

The shared tempo slider in Settings changes practice speed from 30 to 180 BPM in steps of 5. Choose the speed before starting practice. It applies to both hands together.

Timed practice accepts notes up to 80% of one note interval early or late, capped at 600 ms in either direction. The green hit area uses the same window as scoring, including the existing 75 ms microphone delay compensation. A note remains visible throughout its eligible late window. When neighboring windows overlap, only the closest eligible note with the exact played MIDI pitch is scored. An incorrect or extra press counts as an input error without marking any pending note wrong; each pending note stays playable until its own late deadline. A held microphone note must decay below 60% of its tracked peak before a fresh volume rise can register another press of the same pitch. Distinct pitches and quiet repeated notes remain supported.

Microphone grading keeps each confirmed onset pending for at most 180 ms if it is slightly early, retries only while that same pitch remains clearly audible, and consumes it on the first successful match. Expired or replaced input produces one error and cannot score a later note. Both modes preserve the first candidate's detection time during confirmation and defer microphone misses by 50 ms for that confirmation; this does not extend the touch-key window. A held key cannot auto-play later copies. Timing constants and the tracker are shared, and stale native PCM sequences are ignored.

Audio regression tests use continuous quantized PCM with attacks, releases, overlapping tails, overtones and seeded hiss. They cover short quiet notes through the native bridge and both complete game loops at all five sample rates, repeated attacks, stronger second harmonics, noisy decays without phantom keys, early retry expiry and late-edge confirmation. These are synthetic recordings, separate from a physical phone/keyboard test.

Sustained-note tracking keeps its note identity through uncertain pitch frames. Harmonic changes without a fresh attack do not create new input events. A fresh attack can come from renewed level growth after a trough or a rise in the detected pitch component, measured with windowed Goertzel analysis; per-pitch component history supplements the overall RMS envelope for quieter transitions. Actual silence releases the identity. Tests cover held tones with independently decaying partials at all five recording rates, true quieter note changes, and full game loops where a held C must not auto-play an overtone target. Synthetic audio tests do not establish physical device accuracy.

Modern uses a stationary black-and-white reference keyboard. Incoming notes and score results do not light its keys. Result colors remain on falling bars and feedback; black keys and accidental bars show paired sharp/flat labels, such as C♯ and D♭, when note names are enabled.


## Recording and song TXT

Home has Record / songs alongside Play. Record captures confirmed single-note onsets from the existing native microphone and estimates note duration from subsequent pitch frames. It stores note events, not raw audio. Recording starts its timeline at the first recognized note, compensates onsets using the existing 75 ms delay, and estimates release from the last clear sound. Piano decay and sustain can extend that estimate. This is monophonic transcription; chords, simultaneous hand recordings, vocals and mixed-instrument songs require a separate polyphonic transcription model. No physical-device accuracy percentage is established by synthetic tests.

Stop recording keeps the latest song in app-local storage. Save song TXT uses Android's system document picker; Load song TXT reads a selected file without broad storage permission. Picker cancellation and invalid files preserve the existing song. File content is displayed as text. A saved song remains available after restarting the app; a TXT export provides an independent copy. Starting another recording replaces the latest app-local song only once it contains notes and is stopped.

The TXT format is UTF-8 text:

```text
PIANO_SONG 1
title=Example
bpm=75
middleC=C3
# start_seconds,note,duration_seconds,hand
0.000,C3,0.400,right
0.800,D3,0.400,right
1.600,C2,0.600,left
```

Times and durations are seconds. Note names may use sharps or flats; numeric MIDI values are also accepted. middleC=C3 maps C3 to MIDI 60; middleC=C4 maps C4 to MIDI 60. Missing middleC defaults to standard C4 naming. The header is independent of display naming in Settings. Song tempo determines the conversion from seconds to musical beats; the shared practice tempo controls playback speed. A three-beat lead-in precedes the first song note. Practice hand selects the matching named section in a sectioned TXT, or filters hand-marked notes in an earlier flat TXT. Both views use the same selected arrangement. Song bars show the stored duration; grading checks the note's onset with the normal early/late tolerance rather than accepting a late strike anywhere in a long sustain. Once every selected note is resolved and its last duration passes, the song finishes without generating random notes.

Imports are limited to 1 MB, 10,000 events and one hour, with durations up to 60 seconds. The file may represent chords, but microphone input remains monophonic. Touch input can enter simultaneous notes as individual presses. The note-density, range and accidental controls govern random generation; an imported song preserves its written pitches and rhythm.

## Shared track checking and retry

Both modes use shared/music/track.js to compare the heard MIDI key and first detection time with eligible scheduled notes. Each final recognized input keeps an in-memory history of its timestamp, track position, nearby unresolved notes and matching result. History is bounded to 500 entries and begins again with a new practice session. A sustained note emits one onset until a genuine repeat or pitch change is detected. Existing two-frame confirmation, a maximum 180 ms near-early retry and microphone timing compensation remain in use.

The shared Rewind missed or skipped notes control defaults on. In timed practice, correct input colors its note green and the track continues. Passing a note's late deadline without a matching event counts a miss and replays from five seconds before that note, clamped to the start. Playing a later eligible pitch while an earlier note is unresolved counts the earlier note as skipped and triggers the same replay. Notes scheduled at the same time have no forced order. Replaying retains the original sequence, clears replayed result colors and removes their previous correct credits so replay cannot inflate the correct count. Mistake totals remain. The microphone stays open through a replay; a held note cannot automatically satisfy a replayed note. Turn retry off for uninterrupted practice with mistake counts. Wait mode retains its intentional stop-at-the-line behavior.


## One TXT with hand sections

A song can use `PIANO_SONG 2` with `[Right Hand]`, `[Left Hand]` and `[Both Hands]` sections inside the same file. Global title, tempo and middle-C naming stay above the sections. Every section has its own timeline starting at zero. Each section is an independent arrangement; choosing Both loads only the authored Both Hands section and never combines the other two sections. A missing hand section produces an explanatory message rather than silently choosing a different arrangement. Empty, unknown, duplicate, mixed flat/sectioned or incorrectly hand-marked sections are rejected. Duplicate timestamps in different arrangements are valid.

The song preview, both game sessions and hand availability checks all resolve the shared hand selection through SongText.notesFor(). Saving to TXT and app-local persistence preserve every section regardless of the hand currently selected. Earlier PIANO_SONG 1 files and new microphone recordings retain their flat note-list format and remain compatible. The 1 MB and 10,000-note limits apply to the whole sectioned file. Loading is manual; no bundled or default songs are added.

```text
PIANO_SONG 2
title=Example
bpm=75
middleC=C3

[Right Hand]
0.000,C3,0.400,right
0.800,D3,0.400,right

[Left Hand]
0.000,C2,0.400,left
0.800,D2,0.400,left

[Both Hands]
0.000,C3,0.400,right
0.800,D2,0.400,left
```
