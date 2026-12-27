# Home Screen Organizer 3.0

Native Pixel Launcher is retained. Enable the organizer accessibility service, enter one command per line, and select **Build this layout**. It scans and begins automatically without another confirmation.

    Chrome, page 1
    YouTube, page 2
    Maps, page 3, row 2, column 1

Every command rebuilds the whole movable workspace onto replacement pages, tracking each shortcut and whole folder through automatic page-index changes. Every original widget page remains in place; pages preceding the last widget page keep their index. Non-widget pages in that prefix retain one unchanged shortcut as an anchor. The launcher itself removes empty pages. Explicitly requested pages contain only the requested shortcuts and fixed widgets. Unassigned icons or folders move to trailing replacement pages in their original page order and row/column. A requested app in a folder/dock/drawer may be extracted before rebuilding. Failed individual pickups can be deferred.

Enter `get_layout` or tap Scan only to obtain the phone's actual inventory without moving anything. A fresh JSON inventory is saved to the app-specific external files directory as `layout.json`; it includes page/row/column positions, folder contents, dock entries, installed app labels and scan status. No server or AI API is used.

The organizer stops if it cannot reliably identify a shortcut, scan all folders, verify a move, or preserve protected objects. Android does not expose Pixel Launcher's private layout database to this app. The implementation uses accessibility and verified gestures; ambiguous installed app labels or a page before a widget page whose every shortcut changes position may require manual preparation. Back up your layout separately; an interrupted rebuild can leave a partially reorganized workspace.

Build with Android SDK 35 and Java 17 using `bash build.sh --unsigned`. The GitHub Actions release uses the existing signing key.

After the initial inventory, verified workspace moves update cached page, slot and folder-member locations without rescanning every folder. Extracting an individual member changes its source folder, so the app refreshes inventory after that operation. A final scan verifies the complete result.

Folder and dock shortcuts are first extracted to a new replacement page, away from the top remove target, then moved as ordinary workspace shortcuts. The drag waits for the source panel to close before crossing pages. Drawer pickups use an alternative initial lift after failure.

Cancelled gestures retain the existing plan and automatically retry the same source and destination with capped backoff after confirming the source is still available. The app uses the device long-press setting rather than a fixed 850 ms hold.

A continuous non-zero pickup path holds within touch slop, lifts, and settles without a zero-length initial stroke. A notification shade interruption is detected and dismissed before retrying a saved move; automatic recovery persists when the overlay is recreated.

During drag mode the service fits a live workspace grid from visible shortcut bounds and hovers over the target before release. A rejected drop retries against the saved plan if the source is unchanged.

Pixel Launcher suppresses shortcut accessibility nodes in drag mode on the tested Pixel 8. The fallback grid now uses the measured 85% spring-loaded workspace scale instead of the normal grid.

Measured from nine successful manual gestures on the owner’s Pixel: use a roughly 710 ms pickup dwell, a 90%-width workspace edge, shorter lift and drop pauses. Generated build directories are cleared before compilation to avoid stale classes.

Version 3.0.19 identifies extra standalone workspace copies before a rebuild, keeps one (prefer its commanded cell or page), and removes only the surplus. Labels shared by distinct installed apps are not automatically deleted. Folder/dock contents remain untouched. The removal gesture uses the demonstrated ~880 ms hold, lift away from the source, and the left **Remove** target only if the launcher exposes its exact label and bounds, including a check before release. The app never selects Uninstall. It verifies the source slot is empty and other cells unchanged; if a page collapses, it validates the resulting full scan before continuing. Physical removal still needs a Pixel test.

Version 3.0.20 hides the accessibility overlay while actively scanning or moving by default. Completion and Stop controls remain available; an optional Stop notification is available with Android notification permission. The organizer publishes read-only progress on local Wi-Fi at port 42178, advertised through Android DNS-SD. The separate Home Organizer Status Viewer discovers it and uses the organizer's 12-character pairing code, challenge authentication and AES-GCM encrypted status. The status contains only operation messages and counters, not screenshots or the inventory. No external server or remote controls are used. Wi-Fi status can be disabled in the organizer.

Version 3.0.21 automatically writes a new timestamped TXT run history into public Downloads/Home Screen Organizer Logs before it scans or moves anything. Every represented decision, page/folder observation, command, planned movement, gesture dispatch and Android result, drop verification, duplicate removal, layout snapshot, retry and stop is recorded. Each event is flushed to the file. Android 10+ uses MediaStore Downloads (no broad storage access); older versions require storage permission. It stops safely if it cannot open or write the log. It does not record user touches or capture the screen.

Version 3.0.22 starts immediately after the requested scan; no Rebuild all / Retry move second button. Transient workspace reads wait and retry the exact read, and cancelled gestures retry indefinitely with capped backoff. If actual pages changed, the app refreshes inventory and replans rather than using stale coordinates. A repeated page must be observed after three separate swipes before treating it as the end. Invalid or unsafe commands and logging failures still stop rather than guessing. The user can stop from the main app or optional Stop notification.

Version 3.0.23 introduced per-command defer and skipped reporting. If an external shortcut fails three times it is deferred for the rest of that run; other reachable commands continue. The saved command text is unchanged, and workspace-gesture retries still continue automatically until Stop or a safety blocker.

Version 3.0.24 restores drawer extraction for unique installed apps and retries with an alternate lift before skipping only the failing shortcut. A successful drawer extraction updates the cached destination immediately; a dock/folder extraction rereads only its changed source. A full scan is required only if the observed destination differs unexpectedly, a small folder may collapse, or the source verification fails. The final verification still checks the full layout. Existing workspace moves retain cached page/folder identities.

Version 3.0.25 applies the requested-page-first rule. The first logical pages contain only instructed shortcuts and protected widget cells; unassigned apps and whole folders are relocated to trailing pages, retaining the source page order and grid positions. A blank required intermediate page cannot be represented on Pixel Launcher, so it is rejected rather than silently filled with unrelated apps. The planner simulates moves and automatic empty-page removal before physical rebuilding to validate capacity and final ordering.

Version 3.0.26 stages missing shortcuts on a freshly appended replacement page for their logical requested page. It does not borrow open cells from an existing original page. Further shortcuts for the same group reuse its verified staging page; explicit row/column positions are used when safely below the top remove target, with a central fallback. A staged page that already matches its planned group is reused by the full-rebuild planner, after preflight verification; other staged layouts are migrated normally.

Version 3.0.27 verifies an ordinary drop by matching the displayed page's actual shortcut count and complete slot signature against all possible cached page destinations. Cross-page moves also verify the changed source page or neighbor when an empty source page collapses. A uniquely identified wrong placement is cached as actually observed, and the existing rebuild plan corrects it; ambiguous or mismatched pages trigger a lightweight page-map refresh, reusing folder membership when folder order and grid slots remain unchanged. Full folder inventory is refreshed only when folder identity cannot be reconciled or a source actually changes.

The organizer also reloads its last complete on-device page map when starting a new build, checks visible page positions and dock, and reuses unchanged folder membership rather than rescanning every folder. Scan-only still performs a fresh inventory. Final verification refreshes the workspace-only map and performs targeted correction of any remaining misplaced app, falling back to a full folder inventory only when cached folder identities cannot be reconciled.

Version 3.0.28 separates compact temporary group placement from exact final positions. Replacement pages fill their first available slot, reuse an already-isolated final-page group, and verify membership before rearranging final cells. Drop verification compares the resulting compacted workspace, so equivalent pages after a sole shortcut's source collapses no longer cause a repeat. Incorrect final placements adjust row/column offsets and retry page-edge timing; repeated unresolved placements pause safely rather than moving the same icon indefinitely. Ordinary drops stay below the Remove/Uninstall strip.

Version 3.0.29 discovers the complete page map before reading any folders. Partial saved inventory is reusable: unique folder names follow their real locations across moves, visible item counts invalidate only changed memberships, and unreadable folders are preserved as whole shortcuts without forcing an endless rescan. Workspace shortcuts are staged before missing external shortcuts; only unresolved source locations or visibly changed folder contents are read, then the original exact layout is verified.

Version 3.0.30 calculates one compact final page count, preserves widget-bearing page indices, and packs remaining icons after requested pages without keeping each old page's holes. Pages that must remain because of widgets are filled directly; disposable pages can use replacement groups. If temporary capacity is insufficient, preflight selects direct corrections instead. Page-map recovery retains the original final target rather than generating more replacement pages from temporary ones. The run log includes the final page count and each page's expected icon/widget counts.
