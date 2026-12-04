# Game Pad

Android phone as a Bluetooth Classic HID keyboard and mouse. Pair only with your own or authorized computers. Start Bluetooth, make discoverable, then pair from the PC. If already paired, choose the computer. Close other HID apps first. The host must support HID report protocol, and Android must expose HID Device. A phone previously paired as a mouse may need to be forgotten and paired again.

Play is a landscape HUD: eight-direction WASD stick, relative mouse look, aim (right mouse), shoot (left mouse), and configurable buttons. Hold a bubble to hold its binding; optional toggle releases on the next tap. Scroll bindings send one step per press. Edit layout: drag controls to move; tap to edit size and binding; add or delete bubbles; one layout is saved locally. Settings include sensitivity, dead zone and 60–240 Hz configured report pacing. Keyboard reports support six ordinary keys plus modifiers. Report-mode hosts only; actual timing depends on Android, Bluetooth and PC. No receiver program or internet access required. Actual hardware testing required.

Source folders: screen, controls, layout, reports, transmission, connection, device. Checks run independently of Android.
