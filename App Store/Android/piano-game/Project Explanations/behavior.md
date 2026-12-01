# Piano Game behavior

See the [blueprint](blueprint.md) for the authoritative mode/settings matrix, source folders and checks.

Home opens Play, Record / songs, Settings, Flashcards or Note guide. Play offers Traditional scrolling staff notes and Modern falling notes. The views share the selected track, hands, tempo, timing mode, retry, note names, input and sensitivity. Main-menu actions are bound once by the Home controller. Both Hands is the fresh default, and selected settings survive app restart.

Wait mode holds each due note until it is played correctly. Timed mode with retry off keeps scrolling and counts misses. Timed mode with retry on starts one short recovery after a miss or skip: up to two earlier note positions, then the missed position. Recovery waits for correct notes and resumes scrolling after the missed position is complete. A quiet microphone cannot start a repeated rewind cycle during recovery. Retry is inactive in Wait mode.

Both Hands endless practice alternates single notes between rows. Density, range and sharps/flats affect random generation. A loaded TXT supplies its pitches and rhythm, so those generation controls are inactive for songs. A sectioned TXT selects the complete Right Hand, Left Hand or Both Hands arrangement from the shared hand control. No arrangement is silently merged with another. A missing song or selected hand section produces a message instead of silently launching random notes.

Middle C is MIDI 60. Its default display label is C3; choosing C4 changes labels without changing sound or staff position. Right-hand beginner practice starts on MIDI 60 and left-hand beginner practice on MIDI 48. Starting-C controls change random beginner ranges and flashcards, not written song pitches.

Native AudioRecord supplies monophonic PCM. Source and sample-rate fallbacks remain available. The shared pitch pipeline confirms new onsets across two frames, preserves first-detection timing, applies 75 ms compensation and permits a bounded 180 ms near-early retry. Sustained harmonics do not automatically become new keys; genuine repeat attacks can. Maximum sensitivity is the existing factory selection. Room noise, microphone overload and real keyboard acoustics still affect recognition; automated checks do not measure physical-device accuracy.

Older callback timestamps cannot move either practice clock backwards or make the next frame count time twice. Sounds outside the 88-key piano range and invalid confidence values do not count as clear notes; repeated rejected frames clear unconfirmed candidates.

Record / songs captures recognized single notes and estimates start and sound duration. Right or Left in Settings assigns all recorded notes to that hand, including keys in the other hand's usual register. Both Hands estimates assignment from register. The preview shows the current recording's title and tempo. It keeps the latest song locally when stopped or backgrounded if storage is available; a failed write leaves the song usable in memory and asks for a TXT copy. Android's document picker imports and exports UTF-8 TXT without broad storage permission. Cancellation and invalid files preserve the current song. Delayed replies from abandoned or earlier requests cannot replace newer work. Saving a sectioned song preserves all sections even while only one hand is selected. Recording is monophonic, and durations can include piano decay. No starter song is preloaded.

Earlier flat files remain supported:

```text
PIANO_SONG 1
title=Example
bpm=75
middleC=C3
# start_seconds,note,duration_seconds,hand
0.000,C3,0.400,right
0.800,D2,0.400,left
```

One file can contain independent hand arrangements:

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

Times and durations are seconds; each section starts from its own zero. Note names support sharps/flats or numeric MIDI values. Missing middleC uses standard C4 naming. Song tempo maps seconds into beats; the shared practice tempo changes playback pace. A three-beat approach precedes the song. Imports are limited to 1 MB, 10,000 events and one hour, with durations from 0.001 to 60 seconds. Exported millisecond start times and durations stay within the one-hour limit. Invalid, duplicated, empty or incorrectly hand-marked sections are rejected. The file may describe simultaneous notes, but the microphone still estimates one pitch at a time.

The hand column is optional. A Right Hand or Left Hand section supplies the omitted hand; a Both Hands section or flat file estimates it from register. An explicitly contradictory hand remains invalid. Distinct millisecond onsets are accepted despite floating-point rounding, while onsets that would export to the same key and millisecond are rejected.

Song titles keep up to 120 Unicode code points, preserving complete surrogate pairs when the TXT is saved and reloaded.

Modern bars continue through the timing line behind a stationary black-and-white keyboard. Correct and missed colors apply to bars, not unrelated reference keys. Black keys show paired sharp/flat labels when names are enabled. Random bars remain hittable through their visible line contact; song grading checks onset timing rather than accepting a late strike anywhere during a long sustain. Both views finish a song after its selected notes and final duration are resolved, and endless mode continues generating bounded note queues.

Returning Home or entering Settings cancels active animation and input. Backgrounding cancels pending startup and stops recording. Feedback, instructions and microphone text reserve layout space. The visible Android window keeps the screen awake. Flashcards and the note guide need no microphone permission.
