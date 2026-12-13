# USB Terminal

General-purpose offline Android USB serial terminal for single-port CDC ACM devices. No network permission, accounts, analytics, or runtime third-party libraries.

Connect a data-capable USB cable, tap Refresh, choose a supported device and baud rate, then Connect. Android asks for permission. Send plain text with selectable line endings. Copy or export logs locally using Android's document picker.

Supports Android 8 and later. Native USB CDC ACM only; vendor-specific CP210x, CH34x and FTDI adapters and composite multi-port CDC devices are not supported in v1. Actual device compatibility must be tested.

Build with JDK 17, Android SDK 35 and Gradle 8.9 using `gradle :app:assembleDebug` from this project directory. Build dependencies may need internet on first setup; the installed app does not use the internet.

No automatic commands or device-specific presets. Disconnecting or closing the activity stops the USB session.
