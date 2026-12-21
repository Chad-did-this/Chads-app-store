# Mini Keyboard 2.0

Separate app: `com.sets.minikeyboard2`, store version 2.0.1 (version code 1), Android 8+. It can coexist with the published original `com.sets.minikeyboard`.

The original artwork, drag gestures, visibility logic, Gboard switching, overlay permission, opacity/size/location settings and recovery controls are retained. The new app adds localized sword motion and a tap-triggered crimson slash. The tap plays for 240 ms before switching to Gboard; turning animations off switches immediately. Tap the preview in Settings to inspect the slash without switching input methods.

Rendering uses the existing native shader on Android 13+ and an animated mesh fallback. The original artwork remains unchanged; the sword area sways and bobs while the outside prism edges stay fixed. Original PixelFX Spirit Flame and Sword Slash effects were recolored and rendered to transparent sprite atlases for efficient offline drawing. Flame and slash sprites render in a native Android view; there is no WebView, network requirement, or added permission.

- `ArtSources/render-effects.mjs`: regenerates the two sprite atlases from the original MIT-licensed PixelFX 0.3.1 source.
- `ArtSources/PixelFX-LICENSE.txt` and `PixelFX-NOTICE.md`: original credits and license from the saved source archive.
- `Checks/LogicTests.java`: original gesture and overlay visibility tests, copied with independent namespace.
- `Checks/SwordMotionTests.java`: sword movement, mask, frame indexing and timing checks.

The separate Android project and dedicated GitHub Actions workflow publish a new APK using the store signing workflow. The original application, original listing and original releases are not replaced. Select Mini Keyboard 2.0 in Android keyboard settings and grant its own display-over-apps permission; Android can select only one current keyboard at a time.
