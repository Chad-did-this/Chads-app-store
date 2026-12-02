# Piano Transcriber
Independent offline Android prototype. Package ID com.chad.pianotranscriber. Existing Piano Game is separate.

Record microphone audio, stop to analyze with Spotify Basic Pitch (ONNX Runtime), replay original audio with synchronized falling notes, select a simplified arrangement and save WAV or game TXT. Hand assignment uses pitch range rather than actual physical hand. TXT tempo metadata defaults to 120, not estimated BPM. White-key conversion maps accidentals down. No internet permission. Build fetches pinned Basic Pitch v0.4.0 and Apache 2.0 license; APK bundles both.

Build using JDK 17, Gradle 8.9, Android SDK 35. The GitHub Actions workflow checks the decoder, builds, signs and publishes the APK using the existing store signing process. Native inference and real-device microphone accuracy must be tested; the decoder smoke test is not an accuracy benchmark. Mixed music may contain other instruments and incorrect detections. The preview plays recorded audio, not a synthesized arrangement.

Source: audio (capture), recognition (model and note decoding), songs (conversion and export), preview (falling notes), MainActivity (interface).

## Recorder quality update
Standard microphone with automatic gain control when supported is the default; raw and camcorder sources are selectable. Capture prefers 48 kHz mono PCM and preserves the original WAV. A separate peak-limited gain-adjusted WAV is used for playback, with a 22.05 kHz derivative for inference. The live dBFS meter shows actual captured levels; playback is available before analysis. Both original and adjusted WAV can be exported. Gain cannot recover a muted microphone or remove noise. Device testing remains required.

## Fast-note decoding
Attack-focused decoding is default. Short supported events down to about 35 ms are allowed; onset peaks and rising note activation can split repeated strikes separated by about 40 ms. Two weak frames end a note. Broad detection remains selectable for soft sustained sounds. The attack-focused mode rejects weak steady activations and isolated transients; it is not instrument separation or a piano classifier. Reanalyze the same recording to compare modes. Synthetic decoder tests cover C/D alternation at 48 ms intervals, reattacks on a ringing pitch, and weak noise; actual audio performance depends on model output and needs device testing.

## Preview readability
Automatic time zoom adapts to shorter detected durations; manual zoom offers 0.35–3 seconds. The keyboard uses the detected pitch span plus a small margin, rather than whole extra octaves. Expand hides setup controls; 0.75x and 0.5x audio playback keep the note timeline synchronized. Visual zoom never changes exported notes or timing.
