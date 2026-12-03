# Network Intelligence

Standalone Android Wi-Fi diagnostics. Supports Android 8 and newer, targets Android 15, and uses Android/Java APIs without third-party runtime libraries.

## Open and build

Open **Build Configuration** in Android Studio. Install JDK 17, Android SDK Platform 35, and Android Build Tools 34.0.0. Set the SDK location in Android Studio or through `ANDROID_HOME`. The included Gradle wrapper downloads Gradle 8.9 and verifies its distribution checksum.

From the **Network Intelligence** folder:

```sh
python3 "Checks/Project Checks/check-project.py"
python3 "Checks/Code Checks/run-code-checks.py"
sh "Build Configuration/gradlew" --project-dir "Build Configuration" :app:assembleDebug :app:lintDebug --no-daemon
```

On Windows, use `"Build Configuration\gradlew.bat" --project-dir "Build Configuration" :app:assembleDebug :app:lintDebug` for the build command.

APK output: `Build Configuration/Android App/build/outputs/apk/debug/app-debug.apk`.

The app-store workflow at `.github/workflows/network-intelligence.yml` runs the project checks, regression checks, release build, and Android lint before signing and publishing the APK. Run numbers continue to determine the Android version code and `1.0.<run number>` version name. The application ID and permanent signing process are preserved for updates.

## Find the code

Java code starts in **Android App / Code (Java Classes) / com / networkintelligence / app**. The `com/networkintelligence/app` prefix identifies the application to Java and Android tools. The feature folders below it use full names. The table lists their paths relative to that prefix.

| Folder | Contains |
| --- | --- |
| Android App / Application Setup | Android manifest and permissions |
| backgroundtasks | Cancellation and resource cleanup |
| networkconnection | Current Wi-Fi connection, network binding, readable Wi-Fi details |
| devicediscovery | IPv4 boundaries, responding devices, TCP probes |
| internetdiagnostics | Optional public-IP/operator and bounded download tests |
| screens / activity | Activity and lifecycle coordination |
| screens / components | Shared buttons, labels, panels |
| screens / navigation | Page names and actions |
| screens / state | Current results and running-operation state |
| screens / pages | Separate overview, devices, map, security, nearbywifi, and internet folders |
| screens / networkmap | Map drawing with captured display data |
| Android App / Resources | Android theme and application name |
| Build Configuration | Gradle project, wrapper, module configuration, and build outputs |
| Checks / Code Checks | Logic regression checks |
| Checks / Project Checks | Folder, import, manifest, and build-path checks |
| Documentation | Build instructions, feature descriptions, and source organization |

Gradle source sets point to the manifest, Java code, and resources. There are no loose files at the project root, Android App root, or Java application package root. Gradle's standard filenames stay inside **Build Configuration** so tools can find them.

## Use

Connect directly to Wi-Fi and refresh the connection. The Overview page has an **Allow Wi-Fi location details** button for the precise-location permission needed by Android to reveal some Wi-Fi fields. Basic connection diagnostics remain available if permission is denied. Enable Android location services for nearby access point results.

Device discovery is explicit and limited to private IPv4 addresses in the connected subnet, capped at the local /24 portion. It excludes the phone, the actual subnet's network/broadcast addresses, public addresses, VPNs, and mobile-only connections. Prefixes /31 and /32 are not scanned. A wider subnet can have valid host addresses ending in .0 or .255; these are retained when appropriate. At most 255 other addresses and seven TCP ports are checked, with 12 probe workers and 220 ms connect timeouts.

A refused TCP connection counts as a response, with no open port recorded. A timeout does not prove that a device is absent. Device identity, manufacturer, and MAC addresses are not guessed. The map shows shared network membership, not physical links or locations.

Nearby Wi-Fi observations may be cached or throttled by Android. The page updates when Android broadcasts scan completion. It can be opened even while the phone is not connected to a Wi-Fi network.

Internet tests require confirmation in the app. They contact IPinfo and Cloudflare over HTTPS; those providers see the public IP. No device list is sent. Accepted IP lookup responses are limited to 16 KiB, with one additional byte permitted to detect overflow. A successful download estimate requires exactly 1,000,000 bytes. A short or empty download is reported as unavailable. Timing includes connection setup; it is a short estimate rather than a full speed test. Upload speed and packet loss are not measured.

Cancellation closes active sockets and disconnects active HTTPS requests. Leaving the activity, refreshing, or detecting a network change cancels the operation. Completed results are checked against the captured connection before display. Network/read timeouts bound blocking calls; deadlines are checked between reads. Android's DNS and network stack can affect cancellation timing.

Results remain in memory. There is no server listener, router login, packet capture, credential collection, or scan history. Local open ports do not establish internet exposure or overall network security.
