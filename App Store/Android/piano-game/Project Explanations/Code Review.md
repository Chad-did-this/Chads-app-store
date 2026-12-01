# Code review — December 1, 2026

Reviewed the released 1.0.36 source: screen navigation, shared settings, both practice timelines, note matching and retry, microphone capture and pitch/onset analysis, recording, TXT import/export, learning pages, folder references and Android build preparation.

The review reproduced and corrected these problems:

| Problem | Correction and regression check |
| --- | --- |
| Opening Settings during Traditional microphone startup could launch practice after the user had left. Entering Settings also failed to release an existing session. | Settings cancels Play and Record sessions, pending startup and animation callbacks. Checked in `Saved Settings/persistence.test.cjs`. |
| A disabled Density setting still changed loaded-song timing windows, positions and note flags. | Loaded tracks use a consistent timing scale in both views. Traditional flags use written note duration. Random-note density keeps its original effect. Checked in `Saved Settings/shared.test.cjs`. |
| The pitch search excluded the lowest piano keys and misidentified some high keys as lower notes. | Preserve the existing quiet-note analysis for the middle range and use an extended search for MIDI 21–29 and 97–108. Short-period minima are interpolated before selecting a high pitch. Checked with all 88 quantized single-note tones at five sample rates and low/high attack-and-release streams. |
| Interleaving another pitch could bypass the duplicate-key check in a TXT. | Compare each onset with the previous onset of that same MIDI key within its section. Checked in `Song Recording/songs.test.cjs`. |
| A note appended past the recording limit, or separate millisecond rounding of start and duration, could create a TXT that could not reload. | Stop before accepting an out-of-limit note, bound the final duration, and format timestamps so their sum remains within one hour. Enforce the documented one-millisecond minimum duration. Checked in `Song Recording/songs.test.cjs`. |
| Input on the frame when a song completed could add a wrong-note score or overwrite completion feedback. | Recheck completion after advancing the timeline, and ignore input on a completed Modern session. Checked in `Play Modes/track.test.cjs`. |

JavaScript test paths above are under `Checks/Code Checks/Game Behavior/`. Existing regression checks also cover two-note retry, silence during recovery, score rollback, settings persistence, held harmonics, quieter subsequent notes, repeated attacks, sectioned songs and page cleanup.

The first pass used 558 browser layout assertions across six viewports and three hand selections. The second pass below expands this to 570. Packaging checks verify all 52 registered runtime resources against the APK. The release workflow also runs Android unit tests, lint, compilation, signing and checksum verification.

Audio checks use generated waveforms and PCM quantization. They do not establish pickup distance, a real-device accuracy percentage or performance on a particular phone. The detector still estimates one pitch at a time; simultaneous chord transcription is not implemented. Traditional notation uses basic noteheads and flags rather than complete sheet-music engraving. A physical phone and keyboard test remains necessary.

The high-pitch minimum refinement follows the interpolation approach in step 5 of [the original YIN paper](https://www.ee.columbia.edu/~dpwe/e6820/papers/deChevK02-yin.pdf). The quiet-note profile and onset tracker retain their existing behavior.

## Second pass — baseline 1.0.37

This pass exercised damaged saved data, failed writes, delayed file replies, browser cancellation, hand selection across registers and millisecond TXT round trips.

| Reproduced problem | Correction |
| --- | --- |
| A saved control or tempo containing an object with invalid conversion methods could interrupt startup. | Accept stored strings and numbers before converting them; ignore invalid objects and retain valid defaults. |
| Failed song writes were followed by a success message, and failed settings writes were silent. | Keep current data usable in memory, show a persistent failure message, and request a TXT copy for an unsaved song. The Settings page reports when choices cannot be kept after closing. |
| A delayed import could replace the song after leaving Record or after starting a newer import. | Tag every Android and browser load/save request and reply with its own ID. Apply only the current reply while Record is open. Disable conflicting actions while a file operation is pending, and release controls after cancellation or failure. |
| A new recording displayed the previous song's title/tempo and assigned hands by register even when a single hand was selected. | Display the active recording's metadata. Capture the selected hand at recording start; Right or Left applies to all notes in that recording. Both Hands retains register-based estimation. |
| A three-column note in a Left or Right section could be rejected because its register implied the other hand. | Use the section as the default hand. Continue rejecting an explicitly contradictory hand column. |
| Floating-point subtraction could reject distinct one-millisecond onsets, including notes exported by the app. | Allow numerical tolerance in spacing checks and independently reject onsets that would collapse to the same exported millisecond. A 1,000-note round-trip case covers this. |

New regressions are in `Saved Settings/persistence.test.cjs`, `Song Recording/songs.test.cjs`, `Song Recording/sections.test.cjs` and `Song Recording/file-actions.test.cjs`, under `Checks/Code Checks/Game Behavior/`. All 144 behavior tests and 570 browser layout assertions pass for this source.

The Android bridge accepts `load(requestId)` and `save(text, requestId)` and echoes the ID in every success, cancellation and error reply. The worker captures the request ID and text before another operation can change the pending fields. Leaving Record invalidates its pending reply; an Android save already in progress may still finish writing the file that the user selected.

## Third pass — baseline 1.0.38

This pass checked out-of-order timing callbacks, rejected microphone input, recording stop boundaries and generated TXT save/reload cases. Seven targeted regression cases failed against the baseline and passed after these corrections:

| Reproduced problem | Correction |
| --- | --- |
| Both practice clocks clamped negative elapsed time but stored the older callback timestamp. The next frame could count the same interval again, including after tempo changes or retry. | Keep the observed clock monotonic in both views. Retry changes the track beat without moving the last observed timestamp backwards. |
| A frequency outside the piano range bypassed the normal rejected-frame reset, preserving an old unconfirmed candidate. The same sound was also marked as clear input and could extend a recorded note. | Share a finite, piano-range MIDI conversion between confirmation and clear-input checks. Invalid confidence and out-of-range frequencies follow the existing rejected-frame reset rules and cannot extend the last clear recording time. |
| Stopping a recording treated a valid last-clear timestamp of zero as missing and extended the note to the stop time. | Preserve zero as a valid timestamp and finish at the last clear sample, with the existing one-millisecond minimum duration. |
| A title at the length boundary could be cut between UTF-16 surrogate halves, changing it when the TXT was encoded as UTF-8. | Limit import and export titles to 120 Unicode code points while retaining complete surrogate pairs. |

New checks are in `Play Modes/clock.test.cjs`, `Audio Detection/recognition.test.cjs` and `Song Recording/songs.test.cjs`, under `Checks/Code Checks/Game Behavior/`. All 152 behavior tests and 570 browser layout assertions pass. Source packaging still verifies the same 52 runtime resources.

A further test generates 3,000 valid single-note songs across flat and hand-sectioned files, the 88-key range, fractional timestamps, tempo and middle-C choices. UTF-8 export/reload preserves pitch, hand and metadata, with timestamp rounding within one millisecond. This is evidence for those generated cases, not a claim that every possible TXT or microphone signal is covered.
