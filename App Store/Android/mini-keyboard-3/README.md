# Mini Keyboard 3.0
A separate native Android app and minimal input method, package com.sets.minikeyboard3. Mini Keyboard 2.0 is unchanged.

## Setup
Grant display-over-apps permission, start the floating sword, and optionally enable/select the Mini Keyboard 3.0 input method. An ongoing notification can stop the overlay. Android's keyboard picker switches keyboards; the sword's single tap does nothing.

## Gestures
Double tap opens/closes the action bar. Single and triple tap are reserved/no action. Hold and release opens Modes; hold and drag moves the sword. The side determines the orientation of the hand, which travels from the sword to the opposite edge and closes. The original hand is mirrored without rotating during its reach. Flames are animated native paths, not a ring or HTML.

## Panels
Settings, Search (installed launcher apps ONLY), Tools (clipboard, barcode, notes, calculator, timer and screenshot). Barcode opens the existing Checkout Barcode app if installed or supports locally stored Code 39. Clipboard uses explicit system paste/copy (no background collection). Screenshot is a system shortcut explanation, not a capture implementation. Modes has no approved custom modes yet; Android keyboard picker is available. Wispr automatic alignment and direct automation are not implemented. Device/OEM overlay retention is not guaranteed. Animation is a native procedural approximation of the approved concept; visual/device testing is still needed.

## Build
JDK 17, Gradle 8.9, Android SDK 35. Run `gradle :app:assembleRelease`. The App Store workflow signs using the existing store signer and publishes the APK and checksum as mini-keyboard-3-v3.0.2.

## 3.0.2 artwork
The artwork comes directly from the approved six-panel Demonic Rift grip storyboard. The first four unlabelled parts are cropped and converted to alpha-matted WebP: idle, summon, open reach, closed grip. The idle blade and flame are also extracted separately. Two rift segments from the approved grip supply the panel edges. Native text and buttons sit above the art so text remains readable and never mirrors. The mesh interpolates the reach length, and the closed hand is the approved original rather than an approximation. Background art was removed to preserve transparency. Device verification remains necessary.

## 3.0.3 flame motion
Preserves the approved 3.0.2 grip, blade, reach and action-bar sprites. Two tapered shadow-fire textures extracted from those assets are animated independently as moving wisps over the palm, around the hand, along the blade and down the rift fringes. Panels use a continuous rounded path with a deformed glowing filament and orbiting translucent wisps, not four stretched texture strips. Animation is disabled by the existing motion preference. The artwork remains intact.

## 3.0.4 sword restoration
Restores the original 3.0.2 sword sprite rendering and subtle smoke mesh parameters. Removes the extra sword flame passes in both idle and open states. Bar wisps are clipped before the sword. Hand and panel flame motion from 3.0.3 remains intact.

## 3.0.6 crystal frame and search
The panels use a native faceted amethyst frame with corner stones, decorative side crystals and top/bottom crests. The installed-app search field has a flame-shaped background and ascending, fading smoke wisps. Toolbar wisps now rise from fixed origins instead of streaming sideways. All existing hand, sword and reach artwork, gestures and search logic remain unchanged. The motion preference disables animated wisps. Device visual testing is still required.

## 3.0.7 search behavior
Opening Search displays only the search field, without loading or showing installed applications. A nonblank query looks up launchable installed apps and shows only case-insensitive name matches. Clearing the query hides the results again; a nonempty query with no matches displays a no-results message. Tapping a match launches the app. No artwork, gestures, or animations were changed.
