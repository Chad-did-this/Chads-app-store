# Gyro Mouse

Home has one action: Start Mouse. The connection screen offers paired devices or discoverability, then automatically opens the mouse screen after connection.

## Gyro modes

- Relative Aim: phone rotation produces relative mouse movement. Hold to reposition disables aiming until released, like lifting a physical mouse.
- Continuous Turn: phone rotation sets a virtual stick angle relative to the neutral position. Holding an angle continuously sends mouse movement. Returning near neutral stops movement. Set neutral position or hold to reposition to recalibrate. Gyroscope integration can drift over time.

Settings contains mode selection, sensitivity, sensor source, axis controls, report rate (up to 240 Hz), diagnostics, and a direct cursor test.

Project folders: Source Code, Build Configuration, Checks, Documentation.

Build: `gradle -p "Build Configuration" :app:assembleRelease`
