# Mini Keyboard 2.0

Independent app package: `com.sets.minikeyboard2`, release 2.0.5, Android 8+. The original `com.sets.minikeyboard` app remains unchanged.

## Gboard mode

Original crimson sword artwork, flame shader and ember animation, tap to switch to Gboard, drag to dismiss, and appearance settings. The original Mini Keyboard behavior is unchanged.

## Wispr sword skin

Enable Wispr sword skin and the Mini Keyboard accessibility service, then use Gboard with the separately installed, configured Wispr Flow app. The sword is noninteractive decoration placed beside the native Wispr window; use the real Wispr bubble for recording and finishing. Nothing in the original Wispr APK is changed. Automatic placement reserves a gap around every verified Wispr window. If Android does not expose the window, enable manual positioning and adjust the edge, vertical position, and inset. Manual mode appears when Android reports a keyboard or a verified Wispr window, even if Wispr is not visible.

The service only reads window types, bounds and root package names; it does not press buttons, request gesture injection, read screen text or record audio. Actual Wispr overlay behavior still needs verification on a device.

Run the gesture, visibility and placement checks in `Checks/LogicTests.java` through the dedicated GitHub Actions workflow.
