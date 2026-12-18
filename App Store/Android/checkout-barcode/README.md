# Checkout Barcode

A native Android app for storing and presenting your own static, reusable membership or loyalty barcodes.

## Use

1. Open Checkout Barcode the first time.
2. Scan your barcode with the camera, or import a screenshot containing the barcode.
3. Save it as Self-checkout. The first barcode automatically opens on launch.
4. Assign Checkout Barcode to your phone's configurable app-launch button.
5. Press the button (unlock if required). The saved code opens with high brightness and the screen kept awake.
6. Tap Saved to add, view, delete or select a different launch barcode.

Barcode text and format are stored in private local preferences. The app has no internet permission, account, cloud synchronization or analytics. Only the camera needs permission, and the image picker grants access to the image you select.

The app regenerates editable textual static barcodes in their original recognized format. It does not create checkout transactions, change store prices, authenticate payment or refresh server-issued codes. Dynamic, expiring and authenticated payment codes should be opened in the original issuing app. Scanner compatibility depends on its hardware and settings; older laser scanners may not read phone displays.

## Structure

- app: Manifest, app icon and UI, barcode reading/rendering, and local storage
- app/src/test: Barcode encode/decode round-trip checks
- Gradle files: Android build
- GitHub Actions: Tests and signed APK distribution
