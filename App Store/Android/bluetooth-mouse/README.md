# Chad's Bluetooth Mouse
Standalone native Android 9+ Bluetooth Classic HID mouse. No root, internet, server or receiving app. While mouse mode is registered, the app requests the Bluetooth device name Chad's Bluetooth Mouse. Stop restores the previous Bluetooth name if Android permits it. This changes the phone's Bluetooth adapter name, not a separate virtual radio. Previously paired devices may retain their cached name, and an OEM can reject a name change. If the app is force-stopped, name recovery occurs when mouse mode is stopped in a later session. Supported phones only: the manufacturer must enable HID Device profile.

Start mouse mode, grant Nearby devices, turn on Bluetooth, and tap Make discoverable. Pair from the receiving phone/computer's Bluetooth settings and accept the OS pairing prompts. If pairing does not immediately connect the mouse profile, choose Paired devices in this app and select the receiver. Slide one finger to move, tap to left-click, double-tap to double-click, tap then hold or hold then slide to drag, tap with two fingers to right-click, slide two fingers vertically to scroll, or tap with three fingers to middle-click. Dedicated left and right click buttons remain. Mouse reports are sent in order on a paced background worker at up to 120 updates per second by default. Choose 120, 140, 160, 180, 200, 220 or 240 Hz for higher configured rates, or 90, 60, 30 or 20 Hz if the receiver cannot keep up. Actual cursor refresh depends on touch sampling, Android Bluetooth transport and the receiving device. Adjacent motion is combined, pending movement is bounded, and movement older than 120 ms is discarded. Button transitions are preserved and rejected transitions retried with backoff. The app does not receive an end-to-end delivery acknowledgment from the receiving computer. The receiving device controls double-click timing and scroll support. Keep this app visible while using the mouse; Android may unregister HID when backgrounded. Stop ends the HID session. Only pair with devices whose owners consent.

## Source folders
- screen: activity lifecycle, permissions, and screen controls
- touch: trackpad drawing and raw touch delivery
- gestures: taps, multi-finger gestures and dragging
- movement: cursor sensitivity and fractional movement
- buttons: physical and gesture button state
- connection: Bluetooth HID registration, pairing and connection
- device: Bluetooth adapter naming and restoration
- transmission: background report queue and transport
- reports: HID descriptor and report encoding
- Checks/Transmission and Checks/Reports: pure Java regression tests

Gradle entry files and AndroidManifest.xml remain in their conventional build-tool locations.

## Validation
CI compiles, signs and checks the APK. Real device testing is required for HID support, discoverability and pointer behavior on different receivers. Test with two Android phones, then a PC if available. If registration times out, the sending phone may lack HID Device support. If it pairs but no cursor appears, the receiver may not support Classic Bluetooth HID mice. No custom receiver is provided.

## Build and installation
The Bluetooth Mouse APK workflow runs on changes to this project on main. It compiles the app, checks the HID report encoding, signs the release APK using the existing store signing configuration, verifies the signature, and publishes the APK for the App Store catalog. Installation requires a published release; a source commit alone is not an installable app.
