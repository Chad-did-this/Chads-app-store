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

JavaScript test paths above are under `Code Checks/Game Behavior/`. Existing regression checks also cover two-note retry, silence during recovery, score rollback, settings persistence, held harmonics, quieter subsequent notes, repeated attacks, sectioned songs and page cleanup.

The browser layout check covers 558 assertions across six viewports and three hand selections. Packaging checks verify all 52 registered runtime resources against the APK. The release workflow also runs Android unit tests, lint, compilation, signing and checksum verification.

Audio checks use generated waveforms and PCM quantization. They do not establish pickup distance, a real-device accuracy percentage or performance on a particular phone. The detector still estimates one pitch at a time; simultaneous chord transcription is not implemented. Traditional notation uses basic noteheads and flags rather than complete sheet-music engraving. A physical phone and keyboard test remains necessary.

The high-pitch minimum refinement follows the interpolation approach in step 5 of [the original YIN paper](https://www.ee.columbia.edu/~dpwe/e6820/papers/deChevK02-yin.pdf). The quiet-note profile and onset tracker retain their existing behavior.
