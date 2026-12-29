# Home Screen Organizer V3 3.0.1

Independent Android package `com.sett.homeorganizerv3`. V2 remains installed and unchanged. Set up V3 accessibility after stopping and disabling the accessibility service of the older organizer. V3 never starts a build on installation or import.

- Batches: select packages, edit/reorder groups, preview and save versioned plans, Start/Stop.
- Import: select a versioned V2 or V3 plan TXT via Android's file picker. It validates page/batch membership and installed packages before asking to replace V3 batches. No private V2 data is read.
- Inventory: current mapped pages, cells, folder contents, widget footprints and logs in Downloads/Home Screen Organizer V3.
- Gesture engine: V2 1.0.12 source copied, with original 1.0.11 verified movement and removal timing (880/400/950/250 ms), same grid (4 x 6) and positive empty-cell checks. Only the obsolete manual-test PASS requirement and user-facing lab interface have been removed. No gesture mechanics were changed. The 1.0.12 Home recovery logic is included, but real-device interruption and V3 behavior require physical verification.
- No uninstalling apps; duplicate removal requires a verified survivor. The Stop notification remains required.

The Java namespace remains the same to preserve the copied engine, but Android application ID, data and accessibility service components are independent. Build via the dedicated V3 workflow, with the existing store signing process.
