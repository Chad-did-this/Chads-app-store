# Mini Keyboard

Version 2.3.0 (version code 5). Android 8 or newer.

Mini Keyboard is an Android input method that displays a floating crimson sword cube instead of a full keyboard. Enable it in Android's keyboard settings, grant display-over-other-apps permission, and select Mini Keyboard.

Tap the visible cube to request a switch to Gboard. Drag the cube to reposition it; drop it directly on the red X to dismiss it. The app settings allow re-enabling the cube, changing size, opacity, animation, and resetting its position. The default setting keeps it floating when a text field loses focus while Mini Keyboard is selected. After choosing Gboard, select Mini Keyboard again to return to the cube.

The app does not request network, accessibility, root, or debugging permissions. Android may hide overlays on protected screens. The artwork is a single animated image; its flames are not independently animated. Gboard must be installed and enabled for the direct switch.

## Source layout

- `app/`: Android project and runtime code.
- `Checks/LogicTests.java`: dependency-free gesture and visibility checks.
- `.github/workflows/mini-keyboard.yml`: repository build, lint, signing, and publication.

GitHub Actions signs the APK using the existing store signing configuration. A locally debug-signed installation may need to be replaced before a differently signed store APK can be installed. Android does not allow an update signed by an unrelated key.

The release APK and checksum are published as GitHub Release assets; the store catalog links to them.
