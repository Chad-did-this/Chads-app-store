# Keyboard and Mouse Laptop Replacement

## Use

Start Mouse opens Bluetooth connection selection; Quick Start connects to the saved computer; Resume uses an existing connection. Select Relative Aim or Trackpad. The red Voice button opens Android's keyboard and dictation, and swiping it down opens saved text. Blue Keys opens shortcut controls. Hold to reposition pauses gyro movement. The computer receives standard Bluetooth HID mouse and keyboard reports.

## Source structure

- Gyro: sensor registration and watchdog, sensor processing, angular-velocity conversion, motion calculations, scrolling and settings.
- Trackpad: touchscreen view, touch input state and event handling, single-finger movement, taps and dragging, multi-finger classification, scrolling, pinch zoom, swipe shortcuts and settings.
- Shared: Android activity and permissions, Bluetooth registration and paired device connection, failed report recovery, report routing, mouse and keyboard report encoders, transmission, navigation, page views, preferences, text storage and diagnostics.
- Checks: pure-Java checks for gyro motion, trackpad gesture classification, mouse and keyboard reports, session state, report timing and transmission.
- Build Configuration: Android manifest and Gradle build files.

The internal Java package is com.chad.laptopreplacement. The Android application ID, signing workflow, preference keys and HID descriptor are retained. An activity alias preserves the previous launcher component for existing shortcuts.

## Timing and recovery

Gyro sensors request a 7 ms sampling period. Gyro report rate defaults to 140 Hz; trackpad defaults to 60 Hz, with independent configurable rates. The mouse report worker schedules from the start of the previous submission without catch-up bursts. Pending movement is split into HID-sized chunks (127 counts per axis) and merges on input only within an 8 ms time slice. The sender may combine adjacent compatible fresh chunks that fit a single report. Each chunk expires after 120 ms from creation. The rate-dependent pending movement budget is floor(80 ms / report interval), bounded to 1–64 chunks, with oldest motion removed first under pressure. The full queue is limited to 64 entries and button transitions are preserved except during existing all-button overflow recovery. Displacement lost to clipping, expiration, congestion, or rejected submissions is counted separately for X, Y, vertical and horizontal scroll. Intentional page/connection resets are not included in those loss totals. Rejected button transitions retry at the normal configured report cadence without exponential backoff. Retries retain button ordering and stop after five attempts or when the next scheduled retry would exceed 80 ms from the first rejected attempt, triggering existing connection recovery. Ordinary movement rejection retains its previous short backoff. These limits govern application scheduling, not Bluetooth call or receiver latency. Reconnection attempts are bounded. Mouse and keyboard HID submissions use the same serialized transport, with independent background workers. Keyboard reports are paced at 14 ms between submissions. Queue operations and ordinary cancellation never hold the keyboard state lock while calling Bluetooth; cancellation invalidates pending reports and schedules a neutral release. Target changes invalidate obsolete batches and release the old target before new reports. Explicit disconnect retains a best-effort neutral release with a bounded 80 ms wait for the keyboard worker; this is not part of the ordinary touch input path. If a neutral release repeatedly fails, further queued keys are discarded until new input or a reset requests another release. Android connection management and HID callbacks may still perform synchronous system calls.

The Bluetooth registration requests outgoing best-effort QoS with 7000 microseconds latency and 2000 microseconds delay variation. If the request is immediately rejected, registration retries with default QoS. Acceptance does not prove that Android or the receiver honors those parameters.

## Trackpad

Android's default buffered touch dispatch is retained; the trackpad does not request unbuffered delivery. One net displacement is processed per delivered touch callback, retaining fractional movement. Two-finger scrolling uses vertical wheel and horizontal AC Pan reports. Pinch sends keyboard zoom shortcuts; three- and four-finger swipes send Windows shortcuts. These emulate mouse and keyboard inputs rather than native Windows Precision Touchpad behavior. Windows may need to forget and re-pair after descriptor changes; the current refactor does not change the descriptor.

## Diagnostics

Open Settings immediately after reproducing a lag to inspect the previous movement session. Metrics include MOVE callback frequency (based on newest event timestamps), historical touch sample count, oldest and newest touch sample delivery ages measured before gesture processing, MOVE processing time, active report submission frequency, consistency within 25% of the configured report interval, long gaps, dropped reports, recovery events, peak pending reports, and oldest/newest report enqueue ages measured at worker selection. Mouse worker lock waiting and target-call duration are separate; target-call duration includes shared Bluetooth lock waiting and Android API call time, which are also measured independently for mouse and keyboard. Do not add overlapping measurements. Enqueue ages are not touchscreen event ages. Timing samples include rejected submissions and exclude in-flight timing samples spanning a statistics reset; the input, output and transport snapshots are not atomic with each other. No samples is distinguished from a measured zero. The 30-second synthetic movement test bypasses touch and gyro inputs and reports three ten-second windows. Leaving the test page stops the test. Phone-side accepted submissions are not Windows receipt timestamps.

## Verification

GitHub Actions runs the Java checks, Android APK compilation, Android lint reporting, signing, signature verification and release publication. Actual Android gesture and page behavior, Bluetooth link performance and Windows reception need physical testing. The structural refactor is intended to preserve existing behavior, not establish the cause of trackpad lag.
