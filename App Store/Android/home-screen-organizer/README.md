# Home Screen Organizer
Local Accessibility-based organizer for an existing Android home launcher. It is not a replacement launcher. No internet permission, no remote AI calls. Android 8+.
1. Install, enable the Home Screen Organizer Accessibility service in Android Settings (on sideloaded apps Android may require allowing restricted settings from app info).
2. Place requested apps on existing home pages beforehand. Unlock layout editing; set the actual row/column/page counts, then tune first/last icon-center percentages to the launcher grid. Keep dock/widgets outside the configured grid.
3. Enter lines such as `Page 1: Phone, Messages, -, Camera` and `Page 2: YouTube, ChatGPT`. The comma-separated cells are row-major. Dash skips a cell. Exact visible labels, case insensitive.
4. Save & scan, navigate manually to the first page, then press Scan in the overlay. Review the proposed moves before Apply. Stop is always present. Use empty spare cells for swaps.
5. The app reads accessible labels and verifies each destination after a native drag. It will stop on mismatches rather than continue blindly. This does not delete apps, add new drawer-only shortcuts or create pages. Do not assume a stopped operation has undone prior moves. Disable Accessibility if no longer needed.
Compatibility is launcher dependent. The Ulefone Armor 33 launcher was offline at development time, so movement and edge paging have not yet been physically tested on that device. The local logic checks cover parsing, safe moves and conflicts, not UI compatibility.
For a local APK, set ANDROID_HOME to Android SDK platform/build-tools 35, JDK 17, run build.sh. CI uses the repository signing key.
