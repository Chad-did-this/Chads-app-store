# Mini Keyboard 3.0
A separate native Android app and minimal input method, package com.sets.minikeyboard3. Mini Keyboard 2.0 is unchanged.

## Setup
Grant display-over-apps permission, start the floating sword, and optionally enable/select the Mini Keyboard 3.0 input method. An ongoing notification can stop the overlay. Android's keyboard picker switches keyboards; the sword's single tap does nothing.

## Gestures
Double tap opens/closes the action bar. Single and triple tap are reserved/no action. Hold and release opens Modes; moving beyond touch slop drags the sword immediately. The side determines the orientation of the hand, which travels from the sword to the opposite edge and closes. The original hand is mirrored without rotating during its reach. Flames are animated native paths, not a ring or HTML.

## Panels
Settings, Search (installed launcher apps ONLY), Tools (clipboard and barcode only). Barcode opens the existing Checkout Barcode app if installed or supports locally stored Code 39. Clipboard uses explicit system paste/copy (no background collection). Modes has no approved custom modes yet; Android keyboard picker is available. Wispr automatic alignment and direct automation are not implemented. Device/OEM overlay retention is not guaranteed. Animation is a native procedural approximation of the approved concept; visual/device testing is still needed.

## Build
JDK 17, Gradle 8.9, Android SDK 35. Run `gradle :app:assembleRelease`. The App Store workflow signs using the existing store signer and publishes the APK and checksum using the versioned mini-keyboard-3-v3.0.x release tag.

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

## 3.0.8 feature fixes
Search accepts every nonblank partial app-name query. Results match anywhere in the name (case-insensitive), sorted by the first match position and then alphabetically for ties. Only Clipboard and Barcode are listed in Tools; unapproved tool implementations were removed. A movement beyond the drag threshold now starts dragging without waiting for the long press. Window-position updates are coalesced to display frames and the current sword image stays still while actively dragging; the idle animation resumes on release. Holding motionless still opens Modes. No art assets changed. Physical-device performance still needs verification.

## 3.0.9 search result limit
The search shows at most the first four ranked installed app matches in one row. Typing more characters narrows the results; clearing the field still hides all results. No other features or artwork changed.

## 3.0.10 approved obsidian frame (A)
The approved Option A concept provides the actual corner and rail texture, extracted as a transparent WebP frame and drawn with fixed-proportion corners and scalable rails. All lower panels have a dark opaque inset; the search field and close button have a clean rounded purple outline with no flame or smoke. Existing panel dimensions, hand, sword, toolbar, search ranking and four-result limit, drag behavior, and approved tools remain unchanged. The old search flame drawable is removed. Device appearance still needs verification.
