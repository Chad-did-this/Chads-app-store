# Game Pad

Android phone as a Bluetooth Classic HID keyboard and mouse. Pair only with your own or authorized computers. Start Bluetooth, make discoverable, then pair from the PC. If already paired, choose the computer. Close other HID apps first. Android must expose HID Device. A phone previously paired as a mouse may need to be forgotten and paired again.

Play is a landscape HUD: eight-direction WASD stick, relative mouse look, aim (right mouse), shoot (left mouse), and configurable buttons. Hold a bubble to hold its binding; optional toggle releases on the next tap. Scroll bindings send one step per press. Edit layout: drag controls to move; tap to edit size and binding; add or delete bubbles; one layout is saved locally. Settings include sensitivity, dead zone and 60–240 Hz configured report pacing. Keyboard reports support six ordinary keys plus modifiers. Keyboard and mouse boot reports are supported (wheel requires report mode); actual timing depends on Android, Bluetooth and PC. No receiver program or internet access required. Input submission does not wait for Bluetooth sends; stale movement is dropped and delayed button transitions resynchronize to the current held state. Actual hardware testing required.

Source folders: screen, controls, layout, reports, transmission, connection, device. Checks run independently of Android.

Keyboard test: open a text editor on the PC, then Test keyboard keys in Game Pad. The keyboard-only option registers only the keyboard HID collection and suppresses every mouse report. Forget the phone on the computer and pair again after changing HID mode; a cached descriptor from the mouse app can cause incorrect interpretation. Normal mode retains mouse look and both mouse buttons.

## Source organization
- screen/home: home screen and navigation buttons
- screen/play: touch HUD; render: circle drawing
- screen/editor: layout editing dialogs
- screen/settings: report rate, sensitivity and dead zone
- screen/testing: keyboard test
- screen/shared: common UI components
- controls/touch: pointer state; controls: key bindings and movement directions
- layout/model: bubble data; layout: saved layout
- connection/pairing: permissions and pairing; connection: HID device session
- device: Bluetooth name; reports: report bytes and descriptor; transmission: pacing and queues
- Checks/Integration: automated checks

Gradle entry files and AndroidManifest.xml remain in the standard Android build locations.

## Pairing correction
The previous Bluetooth Mouse app used a different report descriptor at the same phone Bluetooth address. A host that retained it can interpret keyboard bytes as mouse movement or scrolling. This revision rejects preexisting, unapproved pairings after a descriptor or mode change; remove the pairing on both sides before restarting Bluetooth and pairing. Keyboard-only uses an unnumbered 8-byte keyboard report in report protocol and report ID 1 in Bluetooth boot protocol. It never emits mouse reports. Composite mode uses IDs 1 and 2. Hardware confirmation remains necessary.
