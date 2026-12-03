# Network Intelligence

Standalone Android Wi-Fi diagnostics. No server, no root, no packet interception. Scan only a private network you own or are authorized to inspect. Existing behavior is preserved: seven common TCP probes, bounded private IPv4 discovery, cached nearby Wi-Fi, optional HTTPS diagnostics.

## Source folders

All Java source is inside `app/src/main/java/com/networkintelligence/app/`.

- `navigation/` — activity, navigation, and diagnostic orchestration.
- `wifi/connection/` — connection security type and radio details.
- `wifi/ui/` — overview screen.
- `router/gateway/` — configured gateway extraction.
- `devices/discovery/`, `devices/model/`, `devices/ui/` — scanning, endpoint model, and device screen.
- `networkconfiguration/connection/`, `networkconfiguration/subnet/` — Android network snapshot and bounded scan range.
- `internet/diagnostics/`, `internet/ui/` — optional internet tests and screen.
- `nearbywifi/discovery/`, `nearbywifi/ui/` — nearby Wi-Fi observations.
- `services/discovery/` — TCP probes.
- `networkactivity/monitor/` — network-change watcher.
- `security/analysis/`, `security/ui/` — security observations.
- `map/ui/` — logical network map.
- `shared/ui/` — reusable UI controls.
- `history/` — future feature notes; not implemented.

No invented results: names, MAC addresses, IPv6 discovery, historical records, full router inspection, and full speed tests are not implemented. External HTTPS diagnostics contact ipinfo.io and Cloudflare only when requested.

Build: Gradle 8.9, JDK 17, Android SDK 35. Android 8+. CI uses the workflow run number as the Android version code to match the store release number.
