# Files 1.0.1

A minimal, independent launcher for Android's existing Files interface. App ID: com.sett.fileslauncher. On Armor 33, DocumentsUI version 17 (com.google.android.documentsui) exposes com.android.documentsui.files.FilesActivity with enabled=true and exported=true; direct launch was verified before building.

Tap Files in the app drawer. A no-display activity starts the original system file manager in its own task, then finishes immediately. The APK contains no file handling, permissions, network access, ads, services or menus. All storage access remains with the original system app, including USB/OTG storage when Android mounts it. No root, ADB or Termux is necessary to use it after installation.

Uses the existing SDK 35 and signed GitHub release workflow. Build with bash build.sh or install the signed release APK.
