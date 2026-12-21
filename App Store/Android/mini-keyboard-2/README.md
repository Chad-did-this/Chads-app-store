# Mini Keyboard 2.0

Independent app package: `com.sets.minikeyboard2`, release 2.0.2, Android 8+. The original `com.sets.minikeyboard` package and releases remain unchanged.

This release restores the original crimson sword image, original flame shader and ember animation, original tap-to-Gboard behavior, drag-to-dismiss, and appearance settings. It removes the experimental sword warping, slash animation and PixelFX sprite overlays from 2.0.1. There is no added permission or delay before keyboard switching.

The existing package and signing workflow are retained so users of 2.0.1 can update this app without replacing the original Mini Keyboard. A separate floating manager is a future feature; this release still follows the selected-input-method lifecycle.

Run the gesture and visibility logic checks from `Checks/LogicTests.java` or the dedicated GitHub Actions workflow.
