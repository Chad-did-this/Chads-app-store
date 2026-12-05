# Keyboard and Mouse Laptop Replacement

Start Mouse connects to a selected paired computer or opens discoverability. Quick Start reconnects to the saved computer; Resume reuses a live connection. Select Relative Aim or Trackpad after connecting. Red Voice opens Android's own keyboard and dictation; swipe down on it to open saved messages. Tap a message to type it via Bluetooth HID. Blue Keys opens presets and custom modifier combinations. Natural scroll follows finger movement. Hold to reposition is available in relative aim.

The combined HID descriptor may require removing the old pairing and pairing again. Text typing uses a US keyboard layout and supports ASCII plus normalized curly punctuation. Gestures are simulated mouse and keyboard inputs, not a native Windows Precision Touchpad device. Sensor sampling is requested at 7 ms and the default output limit is 140 reports/s; Bluetooth and Windows may deliver unevenly. Hardware validation is required.

## Source organization

`Source Code/Gyro` owns sensor processing, gyro controls and gyro settings. `Source Code/Trackpad` owns touch movement, gestures and the trackpad view. `Source Code/Shared` owns app navigation, connection, buttons, reports, keyboard, shared pages and settings. Java package names remain stable so the Android application identity and existing settings are unchanged. `Checks/Gyro` and `Checks/Shared` contain the existing automated checks.
