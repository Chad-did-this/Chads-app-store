# Keyboard and Mouse Laptop Replacement

Start Mouse connects to a selected paired computer or opens discoverability. Quick Start reconnects to the saved computer; Resume reuses a live connection. Select Relative Aim or Trackpad after connecting. Red Voice opens Android's own keyboard and dictation; swipe down on it to open saved messages. Tap a message to type it via Bluetooth HID. Blue Keys opens presets and custom modifier combinations. Natural scroll follows finger movement. Hold to reposition is available in relative aim.

The combined HID descriptor may require removing the old pairing and pairing again. Text typing uses a US keyboard layout and supports ASCII plus normalized curly punctuation. Gestures are simulated mouse and keyboard inputs, not a native Windows Precision Touchpad device. Sensor sampling is requested at 7 ms and the default output limit is 140 reports/s; Bluetooth and Windows may deliver unevenly. Hardware validation is required.

## Source organization

`Source Code/Gyro` owns sensor processing, gyro controls and gyro settings. `Source Code/Trackpad` owns touch movement, gestures and the trackpad view. `Source Code/Shared` owns app navigation, connection, buttons, reports, keyboard, shared pages and settings. Java package names remain stable so the Android application identity and existing settings are unchanged. `Checks/Gyro` and `Checks/Shared` contain the existing automated checks.

## Timing engine

The mouse report worker schedules from the actual start of the preceding submission rather than adding the entire report interval after the submission returns. Late sends do not trigger catch-up bursts. Existing movement bounds, stale-motion dropping, button ordering and rejection backoff are retained. The default is 140 Hz; user rate settings are preserved. Move continuously for several seconds and then open Settings to view the last session's input frequency, active successful movement submission frequency, percentage of active intervals between 5 and 9 ms, and mean processing, queue age, scheduling lateness and submission durations. These are phone-side measurements, not measured Bluetooth reception or screen latency. Gaps over 100 ms are excluded from active-rate estimates, including possible stalls. Trackpad single-finger historical samples are processed in order, and tiny tap motion is suppressed.

## Dedicated motion processing and Bluetooth timing

Gyroscope callbacks use a separate higher-priority Android HandlerThread with serialized motion state. Bluetooth HID registration requests outgoing best-effort QoS with 7000 microseconds latency and 2000 microseconds delay variation, falling back to default settings if the registration command is rejected immediately. Registration success does not prove QoS is negotiated or honored by Windows or hardware. Settings offers an eight-second synthetic back-and-forth mouse test at the selected report rate (millisecond-rounded generator interval). It bypasses actual sensors, uses the same output path, and displays phone-side diagnostic results; run the computer recorder concurrently. The test stops when leaving the page or backgrounding the app.
