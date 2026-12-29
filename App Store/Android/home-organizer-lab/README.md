# Home Screen Organizer V2 1.0.11

A new, independent Android app (com.sett.homeorganizerlab). It does not update or reuse the former organizer's run state. The gesture laboratory remains a separate one-shot test interface. The Batches tab houses the automatic executor. Each manual gesture attempt is separately armed and run once. Confirm pass/fail after seeing the result.

## Gesture lab
1. Enable only the Lab's Accessibility service, stop any active old organizer. Enable the optional Stop notification.
2. Choose a gesture, exact source label or source row/column, target row/column, page offset, and timing. For cross-page tests, scan the page map first and choose an empty cell. For drawer/folder extraction, first inspect the destination workspace, open the desired panel and make the icon visible. The small Run once control is hidden during the test.
3. Review actual landing, mark PASS or FAIL; public text logs in Downloads/Home Screen Organizer V2 contain dispatch, callback, positions, verification and outcome. Not verified is not counted as a successful gesture. Never release a removal gesture unless the explicit left Remove control is visible. This does not uninstall apps.
4. Teach each gesture on the actual Pixel and tune hold/lift/edge/settle independently. No raw screen/touch monitoring occurs.

Tests: inspect visible screen, scan pages, left/right, open drawer, open folder, move app, move widget (with footprint), extract from open folder or drawer, remove shortcut. Accessible items may not expose all geometry; unknown or ambiguous locations need manual confirmation. Android controls the native launcher and may enforce widget placement constraints.

## Batches
Select installed apps by package/label, arrange batches, preview consecutive pages based on grid and scanned widget reservation, and save versioned text plans. One-app batch gives a mostly blank page; truly empty pages collapse on Pixel. Each batch fills capacity in any order; no per-app row or column is selected. Keep unrelated objects behind the batches in the intended eventual organizer.

The Batches tab now includes Start Build and Stop Build. Start requires all nine gesture assessments and notification permission. The executor selects the next necessary item based on the current page map; it verifies landing and source, updates the CSV, retains unchanged folder scans, and rescans on ambiguity or page collapse. Widgets remain reserved; duplicate selected shortcuts are removed only after a canonical front copy is confirmed. No automatic run occurs on installation. Automatic widget verification retries settled accessibility reads rather than issuing another drag. The integrated automatic path requires real-device validation.

Build uses SDK 35, Java 17 and the existing app store signing workflow. Runs locally without network or AI API.

The scanner writes an editable Current Layout.csv in Downloads/Home Screen Organizer V2 with page, A1–F4 cell, item type, label, widget span, folder page/member cell, bounds and status. It opens known folders and reads their visible contents. Unchanged cached folder locations are reused during the same service session. Verified moves update observed source/destination pages; ambiguous page collapse requires a new scan rather than inventing locations.


1.0.3: Scan begins with Home. A previous-page swipe that opens Google Discover is treated as a left boundary only after Home returns to the matching launcher page. The feed is never recorded as a workspace page.

1.0.4: compute folder pickup exit from visible folder bounds; verify that the folder closes before routing. Widget verification closes resize mode once and rereads the same workspace if the target is temporarily inaccessible. Reload the editable CSV on arm, preserving distinct widget footprints and scanned folder members. Invalid or stale maps require a scan before cross-page tests. Affected folder caches are invalidated by page rather than clearing unrelated folders.


1.0.6: Positive empty-cell preflight. Two settled workspace observations before scanning/placement, then a non-moving long press on the intended empty cell. Only the Pixel wallpaper container plus Wallpaper & style, Widgets, and Home settings menu proves an empty cell. Widget resize mode or any other result blocks the cell, which is recorded as Protected when no item is visible. Cached folder records and original drag gestures are preserved. The separate Verify cell occupancy lab test reports confirmed empty or occupied/unconfirmed without moving any shortcut.

1.0.7: Organize all batches before removing any shortcuts. Treat any copy in the correct batch as satisfying placement. Move misplaced items and relocate blocking duplicates without deleting; only after all groups are placed, remove extras across the workspace and scanned folders. Verify the count decreases by exactly one, never remove the last copy, skip blocked removals and continue other eligible cleanup. No change to gesture timing or empty-cell verification.

1.0.8: If the explicit left Remove control is not yet visible after pickup, keep the same contact held and recheck every 350 ms for up to 1400 ms. All original pickup, drag and release geometry and explicit Remove verification remain unchanged.

1.0.9: Android cancelled the extra continued hold on the device. Put the extra 1400 ms settle into the original removal pickup stroke so there is no new wait-stroke dispatch. Keep the original explicit Remove check and do not change normal app moves.

1.0.10: Restore original pickup timing and use the diagonal removal lift measured from the user's saved touch-stroke recording, mirrored toward the screen center near right/bottom edges. Keep the exact explicit Remove verification and original drag/drop gestures for all other operations.

1.0.11: A live test screenshot showed the native Remove drop target centered above the drag workspace when it was the only target. Match the exact Remove label within the top region even when centered. Never accept Uninstall. Keep the recorded diagonal pickup and all gesture timings unchanged.
